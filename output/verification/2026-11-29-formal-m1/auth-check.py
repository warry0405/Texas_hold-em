import json, urllib.request, urllib.error, http.cookiejar

BASE = "http://127.0.0.1:8080/api/v1"
jar = http.cookiejar.CookieJar()
opener = urllib.request.build_opener(urllib.request.HTTPCookieProcessor(jar))

def call(method, path, body=None, token=None, headers=None):
    data = None if body is None else json.dumps(body).encode()
    req = urllib.request.Request(BASE + path, data=data, method=method)
    req.add_header("Content-Type", "application/json")
    if token:
        req.add_header("X-CSRF-TOKEN", token)
    for k, v in (headers or {}).items():
        req.add_header(k, v)
    try:
        with opener.open(req, timeout=10) as resp:
            return resp.status, json.loads(resp.read())
    except urllib.error.HTTPError as err:
        return err.code, json.loads(err.read())

st, csrf = call("GET", "/auth/csrf")
print("csrf", st, csrf["code"], csrf["data"]["headerName"], len(csrf["data"]["token"]))
token = csrf["data"]["token"]

st, reg = call("POST", "/auth/register", {"username": "student_a", "password": "DemoPass17", "nickname": "玩家甲", "avatarId": "avatar-01"}, token)
print("register", st, reg["code"], reg.get("data"))

st, dup = call("POST", "/auth/register", {"username": "STUDENT_A", "password": "DemoPass17", "nickname": "重复", "avatarId": "avatar-02"}, token)
print("dup", st, dup["code"])

st, nobad = call("POST", "/auth/register", {"username": "ab", "password": "short", "nickname": "", "avatarId": "avatar-99"}, token)
print("bad body", st, nobad["code"], nobad["message"])

st, noCSRF = call("POST", "/auth/login", {"username": "student_a", "password": "DemoPass17"})
print("no csrf", st, noCSRF["code"])

st, login = call("POST", "/auth/login", {"username": "student_a", "password": "DemoPass17"}, token)
print("login", st, login["code"], login.get("data"))
token = call("GET", "/auth/csrf")[1]["data"]["token"]

st, me = call("GET", "/me")
print("me", st, me["code"], json.dumps(me["data"], ensure_ascii=False))

st, bad = call("POST", "/auth/login", {"username": "student_a", "password": "WrongPass17"}, token)
print("wrong pw", st, bad["code"])

st, patch = call("PATCH", "/me", {"nickname": "玩家甲改", "avatarId": "avatar-05"}, token)
print("patch", st, patch["code"], patch.get("data"))

st, me2 = call("GET", "/me")
print("me2", st, json.dumps(me2["data"], ensure_ascii=False))

st, out = call("POST", "/auth/logout", {}, token)
print("logout", st, out["code"], out.get("data"))

st, after = call("GET", "/me")
print("me after logout", st, after["code"])
