"""Exercise the real local Java demo; validate every received HTTP/WS JSON contract.

Uses documentation Python packages jsonschema>=4.18 and websockets>=14.
Never writes raw private frames, cookies, session IDs, or deck state.
"""
import argparse
import http.cookiejar
import json
import sys
import time
import urllib.error
import urllib.request
import uuid
from pathlib import Path

from jsonschema import Draft202012Validator, FormatChecker
from referencing import Registry, Resource
from referencing.jsonschema import DRAFT202012
from websockets.sync.client import connect

ROOT = Path(__file__).resolve().parents[1]
BASE = ROOT / "docs/contracts"
REGISTRY = Registry().with_resources([
    (p.as_uri(), Resource.from_contents(json.loads(p.read_text(encoding="utf-8")), default_specification=DRAFT202012))
    for p in BASE.glob("*.json") if p.name in {"models.schema.json", "websocket.schema.json", "demo.schema.json", "demo.openapi.json"}
])
COUNTS = {"http": 0, "ws": 0}
EVENTS = set()
PHASES = set()


def validate(value, file, model):
    validator = Draft202012Validator({"$ref": (BASE / file).as_uri() + "#/$defs/" + model}, registry=REGISTRY, format_checker=FormatChecker())
    errors = list(validator.iter_errors(value))
    assert not errors, f"Contract violation {file}/{model} at {[list(e.absolute_path) for e in errors[:3]]}"


class Client:
    def __init__(self, base, name):
        self.base = base
        self.jar = http.cookiejar.CookieJar()
        self.http = urllib.request.build_opener(urllib.request.ProxyHandler({}), urllib.request.HTTPCookieProcessor(self.jar))
        self.name = name
        self.socket = None

    def request(self, method, path, model, body=None, expected=200, file="models.schema.json"):
        headers = {"Origin": self.base, "Content-Type": "application/json"}
        request = urllib.request.Request(self.base + "/api/demo/v1" + path,
                                        data=None if body is None else json.dumps(body).encode(), headers=headers, method=method)
        try:
            response = self.http.open(request, timeout=5)
        except urllib.error.HTTPError as error:
            response = error
        assert response.status == expected, f"{method} {path}: expected {expected}, received {response.status}"
        value = json.load(response)
        validate(value, file, model)
        COUNTS["http"] += 1
        data = value["data"]
        if isinstance(data, dict) and "phase" in data:
            PHASES.add(data["phase"])
        return data

    def identity(self):
        return self.request("POST", "/session", "DemoSessionResponse", {"nickname": self.name}, file="demo.schema.json")

    def ws(self):
        cookies = "; ".join(c.name + "=" + c.value for c in self.jar)
        self.socket = connect(self.base.replace("http://", "ws://") + "/ws/demo", origin=self.base,
                              additional_headers={"Cookie": cookies}, proxy=None, open_timeout=5)
        self.await_event("CONNECTION_READY")

    def receive(self, timeout=5):
        value = json.loads(self.socket.recv(timeout=timeout))
        validate(value, "websocket.schema.json", "ServerMessage")
        COUNTS["ws"] += 1
        EVENTS.add(value["type"])
        if value["type"] == "ROOM_SNAPSHOT":
            PHASES.add(value["data"]["phase"])
            check_chips(value["data"])
        return value

    def await_event(self, kind, request=None):
        until = time.monotonic() + 6
        while time.monotonic() < until:
            value = self.receive(max(.1, until - time.monotonic()))
            if value["type"] == kind and (request is None or value["requestId"] == request):
                return value
        raise AssertionError("Missing " + kind)

    def snapshot(self, room):
        value = self.request("GET", "/rooms/" + room, "GetRoomSnapshotResponse")
        check_chips(value)
        return value

    def command(self, room, kind, payload, state=None):
        state = state or self.snapshot(room)
        identifier = str(uuid.uuid4())
        value = {"protocolVersion": "1.0", "type": kind, "requestId": identifier,
                 "roomId": room, "expectedVersion": state["stateVersion"], "payload": payload}
        if kind == "GAME_ACTION":
            value.update(handId=state["handId"], turnId=state["turnId"])
        validate(value, "websocket.schema.json", "ClientMessage")
        self.socket.send(json.dumps(value))
        ack = self.await_event("COMMAND_ACK", identifier)
        assert ack["data"]["status"] == "ACCEPTED", ack["data"]["code"]
        return identifier

    def leave(self, room):
        identifier = self.command(room, "LEAVE_ROOM", {})
        terminal = self.await_event("ROOM_LEFT", identifier)
        assert terminal["data"]["releasedSeat"] in range(2)
        assert self.request("GET", "/session", "DemoSessionResponse", file="demo.schema.json")["currentRoomId"] is None

    def close(self):
        if self.socket:
            self.socket.close()


def check_chips(state):
    if state["matchId"] is not None:
        assert sum(s["stack"] for s in state["seats"] if s) + state["potTotal"] + state["cashOutTotal"] == state["matchInitialTotal"]
    if state["phase"] == "IN_HAND":
        for slot in state["seats"]:
            if slot and slot["seat"] != state["selfSeat"]:
                assert slot["holeCards"] is None, "Opponent cards leaked before settlement"


def run(base):
    anonymous = Client(base, "匿名")
    anonymous.request("GET", "/session", "ErrorResponse", expected=401)
    anonymous.request("GET", "/capabilities", "DemoCapabilitiesResponse", file="demo.schema.json")
    clients = [Client(base, "协议验证甲"), Client(base, "协议验证乙"), Client(base, "电脑验证")]
    try:
        a, b, bot = clients
        for client in clients:
            client.identity()
        joined = a.request("POST", "/rooms", "CreateRoomResponse", {"name": "真实双会话验证", "mode": "HUMAN_VS_HUMAN", "tableCapacity": 2}, expected=201)
        room = joined["roomId"]
        b.request("POST", "/rooms/join", "JoinRoomResponse", {"roomCode": joined["roomCode"]})
        a.ws(); b.ws()
        a.command(room, "READY_MATCH", {"ready": True})
        b.command(room, "READY_MATCH", {"ready": True})
        a.command(room, "START_MATCH", {})
        # Two real identities use the same authoritative hand; ALL_IN/CALL forces a real showdown.
        state = a.snapshot(room)
        actor = clients[state["actorSeat"]]
        actor.command(room, "GAME_ACTION", {"actionType": "ALL_IN"})
        state = a.snapshot(room)
        actor = clients[state["actorSeat"]]
        actor.command(room, "GAME_ACTION", {"actionType": "CALL"})
        result = a.snapshot(room)
        assert result["result"]["endReason"] == "SHOWDOWN"
        assert len(result["result"]["board"]) == 5
        a.leave(room)
        b.snapshot(room)  # departing stack must move into cashOutTotal
        b.leave(room)
        joined = bot.request("POST", "/rooms", "CreateRoomResponse", {"name": "电脑真实决策验证", "mode": "HUMAN_VS_BOT", "tableCapacity": 2}, expected=201)
        room = joined["roomId"]
        bot.ws(); bot.command(room, "READY_MATCH", {"ready": True}); bot.command(room, "START_MATCH", {})
        until = time.monotonic() + 30
        result = None
        while time.monotonic() < until:
            state = bot.snapshot(room)
            if state["result"]:
                result = state
                break
            if state["actorSeat"] == state["selfSeat"]:
                legal = state["legalActions"]["types"]
                bot.command(room, "GAME_ACTION", {"actionType": "CHECK" if "CHECK" in legal else "CALL"}, state)
            time.sleep(.15)
        assert result is not None, "Bot hand did not finish"
        assert any(action["source"] == "BOT" for action in result["actions"]), "No real bot action observed"
        bot.leave(room)
        return {"status": "passed", "counts": COUNTS, "events": sorted(EVENTS), "phases": sorted(PHASES),
                "scenarios": ["two independent real sessions", "all-in showdown", "restricted-card projections", "bot decisions and settlement", "terminal leave", "chip conservation"],
                "scope": "live LOCAL_DEMO, capacity 2, no database/performance claim; no private frames saved"}
    finally:
        for client in clients:
            client.close()


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("--base", default="http://127.0.0.1:8080")
    args = parser.parse_args()
    try:
        print(json.dumps(run(args.base.rstrip("/")), ensure_ascii=False, indent=2))
    except Exception as error:
        print(f"Live demo verification failed: {error}", file=sys.stderr)
        raise
