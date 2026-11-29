import asyncio, json, time, uuid, http.client, re, sys

BASE = "127.0.0.1"
PORT = 8081
ORIGIN = "http://127.0.0.1:5173"

def post(path, body, cookie=None):
    conn = http.client.HTTPConnection(BASE, PORT, timeout=10)
    headers = {"Content-Type": "application/json", "Origin": ORIGIN}
    if cookie:
        headers["Cookie"] = cookie
    conn.request("POST", path, json.dumps(body), headers)
    resp = conn.getresponse()
    data = resp.read()
    sc = resp.getheader("Set-Cookie")
    conn.close()
    return resp.status, json.loads(data), sc

def get(path, cookie=None):
    conn = http.client.HTTPConnection(BASE, PORT, timeout=10)
    headers = {}
    if cookie:
        headers["Cookie"] = cookie
    conn.request("GET", path, None, headers)
    resp = conn.getresponse()
    data = resp.read()
    conn.close()
    return resp.status, json.loads(data)

async def main():
    st, body, sc = post("/api/demo/v1/session", {"nickname": "验收员"})
    assert st == 200, (st, body)
    cookie = sc.split(";")[0]
    st, room, _ = post("/api/demo/v1/rooms", {"name": "验收桌", "mode": "HUMAN_VS_BOT", "tableCapacity": 2}, cookie)
    assert st == 201, (st, room)
    room_id = room["data"]["roomId"]
    print("room:", room_id, "code:", room["data"]["roomCode"])

    import websockets
    async with websockets.connect("ws://%s:%d/ws/demo" % (BASE, PORT),
                                  additional_headers={"Cookie": cookie, "Origin": ORIGIN}) as ws:
        seq = 0
        def rid():
            nonlocal seq
            seq += 1
            return str(uuid.uuid4())

        snap = None
        hands = []
        bot_actions = 0
        bot_thinking_wait = []
        sent_for_turn = set()
        started = time.time()
        ready_sent = start_sent = False
        async def send_msg(m):
            await ws.send(json.dumps(m, ensure_ascii=False))

        while time.time() - started < 120:
            raw = await asyncio.wait_for(ws.recv(), timeout=30)
            ev = json.loads(raw)
            t = ev.get("type")
            if t == "CONNECTION_READY":
                continue
            if t == "ROOM_SNAPSHOT":
                snap = ev["data"]
                phase = snap["phase"]
                if not ready_sent and phase == "WAITING_READY":
                    await send_msg({"protocolVersion": "1.0", "type": "READY_MATCH", "requestId": rid(),
                                    "roomId": room_id, "expectedVersion": snap["stateVersion"],
                                    "payload": {"ready": True}})
                    ready_sent = True
                    continue
                if ready_sent and not start_sent and snap.get("canStartMatch"):
                    await send_msg({"protocolVersion": "1.0", "type": "START_MATCH", "requestId": rid(),
                                    "roomId": room_id, "expectedVersion": snap["stateVersion"], "payload": {}})
                    start_sent = True
                    continue
                if phase == "IN_HAND":
                    seats = [s for s in snap["seats"] if s]
                    total = sum(s["stack"] for s in seats) + snap["potTotal"]
                    assert total == 2000, ("chip conservation broken:", total, snap["handNo"])
                    if snap.get("botThinkingSeats"):
                        bot_thinking_wait.append(time.time())
                    actor = snap.get("actorSeat")
                    turn = (snap["handId"], snap["turnId"])
                    if actor == snap["selfSeat"] and turn not in sent_for_turn:
                        sent_for_turn.add(turn)
                        types = snap["legalActions"]["types"]
                        action = "CHECK" if "CHECK" in types else ("CALL" if "CALL" in types else "FOLD")
                        await send_msg({"protocolVersion": "1.0", "type": "GAME_ACTION", "requestId": rid(),
                                        "roomId": room_id, "expectedVersion": snap["stateVersion"],
                                        "handId": snap["handId"], "turnId": snap["turnId"],
                                        "payload": {"actionType": action}})
                elif phase == "HAND_RESULT":
                    if not hands or hands[-1] != snap["handNo"]:
                        hands.append(snap["handNo"])
                        r = snap["result"]
                        print("hand %s: %s pot=%s winners=%s" % (
                            snap["handNo"], r["endReason"], [p["amount"] for p in r["pots"]], r["pots"][0]["winnerSeats"]))
                    if len(hands) >= 3:
                        break
                elif phase == "MATCH_RESULT":
                    print("match result:", json.dumps(snap["matchResult"], ensure_ascii=False))
                    break
            if t in ("COMMAND_ACK",) and ev["data"].get("status") == "REJECTED":
                print("ACK rejected:", ev["data"])
            if t == "ERROR":
                print("ws error:", ev["data"])

        st, s = get("/api/demo/v1/rooms/" + room_id, cookie)
        print("http snapshot after:", st, s["data"]["phase"], "version", s["data"]["stateVersion"])
        print("hands played:", hands, "bot thinking observed:", len(bot_thinking_wait))

asyncio.run(main())
