"""
End-to-end scenarios A-K, account settings and admin moderation against a running Ride Finder backend
(local profile, email provider = log; the moderation checks sign in as the dev-seeded admin).

    python scripts/e2e_scenarios.py [--base http://localhost:8080]

Creates fresh fictional accounts on every run (unique e-mail suffix), reads verification links from the
development outbox (/api/v1/dev/outbox), and exercises the real HTTP API. Exits non-zero on the first failure.
"""
import argparse
import datetime as dt
import json
import sys
import threading
import time
import urllib.error
import urllib.request
import uuid

PASSWORD = "Scenario@123"
POTHERI = {"name": "Potheri Railway Station", "location": {"lat": 12.8216, "lng": 80.0377}}
AIRPORT = {"name": "Chennai International Airport (MAA)", "location": {"lat": 12.9941, "lng": 80.1709}}
ESTANCIA = {"name": "Estancia, Potheri", "location": {"lat": 12.8352, "lng": 80.0505}}
GUINDY = {"name": "Guindy", "location": {"lat": 13.0067, "lng": 80.2206}}
TAMBARAM = {"name": "Tambaram Railway Station", "location": {"lat": 12.9249, "lng": 80.1000}}

results = []


class Api:
    def __init__(self, base):
        self.base = base.rstrip("/") + "/api/v1"

    def upload(self, path, filename, ctype, data, token):
        boundary, body = _multipart("file", filename, ctype, data)
        req = urllib.request.Request(self.base + path, data=body, method="POST")
        req.add_header("Content-Type", f"multipart/form-data; boundary={boundary}")
        req.add_header("Authorization", "Bearer " + token)
        try:
            with urllib.request.urlopen(req, timeout=60) as res:
                return res.status, json.loads(res.read() or b"null"), res.headers
        except urllib.error.HTTPError as e:
            raw = e.read()
            try:
                return e.code, json.loads(raw), e.headers
            except ValueError:
                return e.code, raw[:200], e.headers

    def call(self, method, path, body=None, token=None, headers=None):
        data = None if body is None else json.dumps(body).encode()
        req = urllib.request.Request(self.base + path, data=data, method=method)
        req.add_header("Content-Type", "application/json")
        if token:
            req.add_header("Authorization", "Bearer " + token)
        for k, v in (headers or {}).items():
            req.add_header(k, v)
        try:
            with urllib.request.urlopen(req, timeout=60) as res:
                raw = res.read()
                return res.status, (json.loads(raw) if raw else None), res.headers
        except urllib.error.HTTPError as e:
            raw = e.read()
            try:
                payload = json.loads(raw) if raw else None
            except ValueError:
                payload = raw.decode(errors="replace")
            return e.code, payload, e.headers


def _multipart(field, filename, ctype, data):
    boundary = uuid.uuid4().hex
    body = (f"--{boundary}\r\nContent-Disposition: form-data; name=\"{field}\"; filename=\"{filename}\"\r\n"
            f"Content-Type: {ctype}\r\n\r\n").encode() + data + f"\r\n--{boundary}--\r\n".encode()
    return boundary, body


def check(name, cond, detail=""):
    results.append((name, bool(cond)))
    print(("PASS " if cond else "FAIL ") + name + (f"  -> {detail}" if detail and not cond else ""))
    if not cond:
        summary()
        sys.exit(1)


def summary():
    ok = sum(1 for _, c in results if c)
    print(f"\n{ok}/{len(results)} checks passed")


def register_and_verify(api, tag, name, gender):
    email = f"{tag}.{uuid.uuid4().hex[:8]}@srmist.edu.in"
    s, body, _ = api.call("POST", "/auth/register", {"fullName": name, "email": email, "password": PASSWORD,
                                                       "department": "Computer Science", "yearOfStudy": 2})
    assert s == 201, (s, body)
    s, mails, _ = api.call("GET", "/dev/outbox?email=" + email)
    assert s == 200 and mails, ("outbox", s, mails)
    link = next(line for line in mails[0]["body"].splitlines() if "verify-email?token=" in line)
    token = link.split("token=")[1].strip()
    s, body, _ = api.call("POST", "/auth/verify-email", {"token": token})
    assert s == 200 and body["user"]["emailVerified"], (s, body)
    s, body, _ = api.call("POST", "/auth/login", {"email": email, "password": PASSWORD})
    assert s == 200, (s, body)
    at = body["accessToken"]
    api.call("PATCH", "/users/me", {"gender": gender, "onboarded": True}, at)
    return {"email": email, "token": at, "id": body["user"]["id"], "name": name}


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--base", default="http://localhost:8080")
    api = Api(ap.parse_args().base)

    # Scenario J: non-SRM email cannot register
    s, body, _ = api.call("POST", "/auth/register", {"fullName": "Outsider", "email": f"x{uuid.uuid4().hex[:6]}@gmail.com",
                                                       "password": PASSWORD, "department": "X", "yearOfStudy": 1})
    check("J  non-SRM email rejected", s == 400 and body.get("code") == "EMAIL_DOMAIN_NOT_ALLOWED", (s, body))

    host = register_and_verify(api, "host", "Hari Host", "MALE")
    rider1 = register_and_verify(api, "rider1", "Riya Rider", "FEMALE")
    rider2 = register_and_verify(api, "rider2", "Ravi Rider", "MALE")
    rider3 = register_and_verify(api, "rider3", "Rani Rider", "FEMALE")
    outsider = register_and_verify(api, "outsider", "Oscar Outsider", "MALE")
    check("   registration + email verification + login", True)

    # Unverified users cannot use rides
    email = f"unverified.{uuid.uuid4().hex[:8]}@srmist.edu.in"
    api.call("POST", "/auth/register", {"fullName": "Una Verified", "email": email, "password": PASSWORD,
                                        "department": "Maths", "yearOfStudy": 1})
    s, body, _ = api.call("POST", "/auth/login", {"email": email, "password": PASSWORD})
    s, body, _ = api.call("GET", "/rides", token=body["accessToken"])
    check("   unverified user blocked from rides", s == 403, (s, body))

    # Scenario A: host posts Potheri -> Airport, 2 seats, departure in ~3 days at 18:10 IST
    day = dt.date.today() + dt.timedelta(days=3)
    dep = dt.datetime(day.year, day.month, day.day, 12, 40, tzinfo=dt.timezone.utc)  # 18:10 IST
    s, ride, _ = api.call("POST", "/rides", {"origin": POTHERI, "destination": AIRPORT, "departureTime": dep.isoformat().replace("+00:00", "Z"),
                                             "flexibilityMinutes": 20, "totalSeats": 2, "vehicleType": "CAB",
                                             "estimatedFare": 1200, "notes": "Scenario ride", "womenOnly": False}, host["token"])
    check("A  host publishes Potheri -> Airport", s == 201 and ride["ride"]["status"] == "OPEN", (s, ride))
    ride_id = ride["ride"]["id"]
    print(f"     route {ride['ride']['routeDistanceKm']} km via {ride['ride']['routeSource']}")

    # Scenario B: Estancia -> Guindy, 18:25 IST, finds the overlapping ride
    want = (dep + dt.timedelta(minutes=15)).isoformat().replace("+00:00", "Z")
    s, res, _ = api.call("POST", "/matches/search", {"origin": ESTANCIA, "destination": GUINDY, "departureTime": want,
                                                      "flexibilityMinutes": 30}, rider1["token"])
    match = next((m for m in (res or {}).get("matches", []) if m["ride"]["id"] == ride_id), None)
    check("B  Estancia -> Guindy matches the airport ride", s == 200 and match is not None, (s, res))
    print(f"     score {match['score']} ({match['compatibility']}), shared {match['sharedDistanceKm']} km, "
          f"drop-off gap {match['dropoffGapKm']} km, contribution Rs {match['estimatedContribution']}")

    # Opposite direction does not match
    s, res, _ = api.call("POST", "/matches/search", {"origin": AIRPORT, "destination": POTHERI, "departureTime": want,
                                                      "flexibilityMinutes": 30}, rider1["token"])
    check("   opposite-direction journey not matched", s == 200 and all(m["ride"]["id"] != ride_id for m in res["matches"]), res)

    # Scenario C: rider requests to join
    s, req1, _ = api.call("POST", f"/rides/{ride_id}/requests", {"pickup": ESTANCIA, "dropoff": GUINDY,
                                                                 "message": "Flying? No - heading to Guindy!"}, rider1["token"])
    check("C  rider requests to join", s == 201 and req1["status"] == "PENDING", (s, req1))
    s, dup, _ = api.call("POST", f"/rides/{ride_id}/requests", {"pickup": ESTANCIA, "dropoff": GUINDY}, rider1["token"])
    check("   duplicate request rejected", s == 409 and dup["code"] == "DUPLICATE_REQUEST", (s, dup))

    # Scenario D: host accepts
    s, acc, _ = api.call("POST", f"/requests/{req1['id']}/accept", token=host["token"])
    check("D  host accepts", s == 200 and acc["status"] == "ACCEPTED", (s, acc))
    s, d, _ = api.call("GET", f"/rides/{ride_id}", token=host["token"])
    check("   seat count decremented", d["ride"]["seatsAvailable"] == 1, d["ride"])
    fare_total = sum(line["amount"] for line in d["fare"]["lines"])
    check("   fare split sums to total", fare_total == d["fare"]["totalFare"], d["fare"])

    # Scenario E/F: two riders race for the last seat
    s, r2, _ = api.call("POST", f"/rides/{ride_id}/requests", {"pickup": POTHERI, "dropoff": TAMBARAM}, rider2["token"])
    s3, r3, _ = api.call("POST", f"/rides/{ride_id}/requests", {"pickup": ESTANCIA, "dropoff": AIRPORT}, rider3["token"])
    check("E  two more riders request the last seat", s == 201 and s3 == 201, (s, r2, s3, r3))
    outcomes = {}
    barrier = threading.Barrier(2)

    def accept(rid):
        barrier.wait()
        outcomes[rid] = api.call("POST", f"/requests/{rid}/accept", token=host["token"])[:2]

    threads = [threading.Thread(target=accept, args=(r["id"],)) for r in (r2, r3)]
    [t.start() for t in threads]
    [t.join() for t in threads]
    codes = sorted(o[0] for o in outcomes.values())
    check("F  exactly one concurrent accept wins, the other is refused", codes == [200, 409], outcomes)
    s, d, _ = api.call("GET", f"/rides/{ride_id}", token=host["token"])
    check("   ride is FULL with 0 seats and 2 participants",
          d["ride"]["status"] == "FULL" and d["ride"]["seatsAvailable"] == 0 and len(d["participants"]) == 2, d["ride"])

    # Scenario G: chat available to confirmed participants only
    s, msg, _ = api.call("POST", f"/rides/{ride_id}/messages", {"body": "Hi all, meeting at Estancia gate 6:05?"}, rider1["token"])
    check("G  confirmed rider can post in chat", s == 201, (s, msg))
    s, hist, _ = api.call("GET", f"/rides/{ride_id}/messages", token=host["token"])
    check("   host sees chat history incl. system events",
          s == 200 and any(m["kind"] == "SYSTEM" for m in hist) and any(m["kind"] == "TEXT" for m in hist), hist)

    # Scenario I: unauthorised access to private ride information
    s, body, _ = api.call("GET", f"/rides/{ride_id}/messages", token=outsider["token"])
    check("I  outsider cannot read the ride chat", s == 403, (s, body))
    s, body, _ = api.call("GET", f"/rides/{ride_id}/requests", token=outsider["token"])
    check("   outsider cannot list join requests", s == 403, (s, body))
    s, body, _ = api.call("GET", f"/rides/{ride_id}", token=outsider["token"])
    check("   outsider sees no participants or fare split", s == 200 and body.get("participants") is None and body.get("fare") is None, body)
    s, body, _ = api.call("POST", f"/rides/{ride_id}/cancel", {"reason": "hijack"}, outsider["token"])
    check("   outsider cannot cancel someone else's ride", s == 403, (s, body))
    s, body, _ = api.call("GET", "/rides/" + ride_id)
    check("   anonymous request rejected", s == 401, (s, body))

    # Scenario K: student cannot use admin APIs
    s, body, _ = api.call("GET", "/admin/dashboard", token=rider1["token"])
    check("K  student blocked from admin dashboard", s == 403, (s, body))

    # Reviews before completion are refused
    s, body, _ = api.call("POST", f"/rides/{ride_id}/reviews", {"revieweeId": host["id"], "rating": 5}, rider1["token"])
    check("   review before completion refused", s == 409 and body["code"] == "RIDE_NOT_COMPLETED", (s, body))

    # Scenario H: complete the ride, then review (start is allowed 90 min before departure; move departure close)
    s, body, _ = api.call("PATCH", f"/rides/{ride_id}", {"destination": TAMBARAM}, host["token"])
    check("   route locked once riders joined", s == 409 and body.get("code") == "ROUTE_LOCKED", (s, body))
    s, body, _ = api.call("PATCH", f"/rides/{ride_id}", {"estimatedFare": 1}, outsider["token"])
    check("   outsider cannot edit the ride", s == 403, (s, body))
    soon = (dt.datetime.now(dt.timezone.utc) + dt.timedelta(minutes=30)).replace(microsecond=0)
    s, body, _ = api.call("PATCH", f"/rides/{ride_id}", {"departureTime": soon.isoformat().replace("+00:00", "Z")}, host["token"])
    check("   host reschedules departure (riders notified)", s == 200, (s, body))
    s, body, _ = api.call("POST", f"/rides/{ride_id}/start", token=host["token"])
    check("   host starts ride", s == 200 and body["ride"]["status"] == "IN_PROGRESS", (s, body))
    s, body, _ = api.call("POST", f"/rides/{ride_id}/complete", token=host["token"])
    check("H  host completes ride", s == 200 and body["ride"]["status"] == "COMPLETED", (s, body))
    s, rev, _ = api.call("POST", f"/rides/{ride_id}/reviews", {"revieweeId": host["id"], "rating": 5, "comment": "Great ride"}, rider1["token"])
    check("   participant reviews host", s == 201, (s, rev))
    s, rev, _ = api.call("POST", f"/rides/{ride_id}/reviews", {"revieweeId": host["id"], "rating": 1}, rider1["token"])
    check("   duplicate review refused", s == 409, (s, rev))
    s, rev, _ = api.call("POST", f"/rides/{ride_id}/reviews", {"revieweeId": host["id"], "rating": 4}, outsider["token"])
    check("   unrelated user cannot review", s == 403, (s, rev))
    s, me, _ = api.call("GET", f"/users/{host['id']}", token=rider1["token"])
    check("   host rating updated", me["rating"] == 5.0 and me["ridesCompleted"] == 1, me)

    # Safety: women-only rides are invisible to ineligible users and enforced on join
    dep2 = (dt.datetime.now(dt.timezone.utc) + dt.timedelta(days=2)).replace(microsecond=0)
    s, wride, _ = api.call("POST", "/rides", {"origin": ESTANCIA, "destination": TAMBARAM, "departureTime": dep2.isoformat().replace("+00:00", "Z"),
                                              "flexibilityMinutes": 15, "totalSeats": 2, "vehicleType": "AUTO",
                                              "estimatedFare": 300, "womenOnly": True}, rider1["token"])
    check("   woman hosts a women-only ride", s == 201, (s, wride))
    s, body, _ = api.call("GET", f"/rides/{wride['ride']['id']}", token=rider2["token"])
    check("   women-only ride hidden from ineligible user", s == 404, (s, body))
    s, body, _ = api.call("POST", f"/rides/{wride['ride']['id']}/requests", {"pickup": ESTANCIA, "dropoff": TAMBARAM}, rider2["token"])
    check("   women-only join refused server-side", s == 404, (s, body))
    s, body, _ = api.call("POST", f"/rides/{wride['ride']['id']}/requests", {"pickup": ESTANCIA, "dropoff": TAMBARAM}, rider3["token"])
    check("   eligible woman can request", s == 201, (s, body))

    # Share-trip link: public, read-only, revocable
    s, share, _ = api.call("POST", f"/rides/{wride['ride']['id']}/shares", {"hours": 6, "includeParticipants": False,
                                                                            "includeEmergencyContacts": False}, rider1["token"])
    check("   share link created", s == 201 and len(share["token"]) >= 40, (s, share))
    s, pub, _ = api.call("GET", "/public/trips/" + share["token"])
    check("   public trip view works without login", s == 200 and pub["status"] == "OPEN", (s, pub))
    api.call("POST", f"/shares/{share['id']}/revoke", token=rider1["token"])
    s, pub, _ = api.call("GET", "/public/trips/" + share["token"])
    check("   revoked link returns 404", s == 404, (s, pub))

    # Report + block
    s, rep, _ = api.call("POST", "/reports", {"reportedUserId": outsider["id"], "category": "SUSPICIOUS_ACTIVITY",
                                              "description": "Kept messaging me about rides I never posted."}, rider1["token"])
    check("   report filed", s == 201 and rep["status"] == "OPEN", (s, rep))
    s, _, _ = api.call("POST", f"/blocks/{outsider['id']}", token=rider1["token"])
    s2, res, _ = api.call("POST", "/matches/search", {"origin": ESTANCIA, "destination": TAMBARAM,
                                                       "departureTime": dep2.isoformat().replace("+00:00", "Z")}, outsider["token"])
    check("   blocked user can't see blocker's rides", s == 204 and all(m["ride"]["host"]["id"] != rider1["id"] for m in res["matches"]), res)

    # Refresh-token rotation and reuse detection
    s, body, hdrs = api.call("POST", "/auth/login", {"email": rider2["email"], "password": PASSWORD})
    cookie = hdrs.get("Set-Cookie").split(";")[0]
    s, body, hdrs2 = api.call("POST", "/auth/refresh", headers={"Cookie": cookie, "X-Requested-With": "RideFinder"})
    new_cookie = hdrs2.get("Set-Cookie").split(";")[0]
    check("   refresh rotates the cookie", s == 200 and new_cookie != cookie, (s, body))
    s, body, _ = api.call("POST", "/auth/refresh", headers={"Cookie": cookie, "X-Requested-With": "RideFinder"})
    check("   reused refresh token rejected", s == 401, (s, body))
    s, body, _ = api.call("POST", "/auth/refresh", headers={"Cookie": new_cookie, "X-Requested-With": "RideFinder"})
    check("   reuse revoked the whole token family", s == 401, (s, body))
    s, body, _ = api.call("POST", "/auth/refresh", headers={"Cookie": new_cookie})
    check("   refresh without CSRF header refused", s == 403, (s, body))

    # ------------------------------------------------------------------ account settings
    s, prefs, _ = api.call("GET", "/users/me/preferences", token=rider2["token"])
    check("   preferences readable", s == 200 and "rideAlerts" in prefs, (s, prefs))
    prefs["sharePhoneWithParticipants"] = True
    s, prefs2, _ = api.call("PUT", "/users/me/preferences", prefs, rider2["token"])
    check("   preferences updated", s == 200 and prefs2["sharePhoneWithParticipants"] is True, (s, prefs2))

    ids = []
    for i in range(3):
        s, c, _ = api.call("POST", "/users/me/emergency-contacts", {"name": f"Contact {i}", "phone": f"+91 90000 0000{i}"}, rider2["token"])
        ids.append(c.get("id") if isinstance(c, dict) else None)
    s, c, _ = api.call("POST", "/users/me/emergency-contacts", {"name": "Fourth", "phone": "+91 90000 00009"}, rider2["token"])
    check("   emergency contacts capped at 3", s == 400, (s, c))
    s, _, _ = api.call("POST", "/users/me/emergency-contacts", {"name": "Bad", "phone": "call me"}, rider2["token"])
    check("   invalid phone rejected", s == 400, s)
    s, _, _ = api.call("DELETE", f"/users/me/emergency-contacts/{ids[0]}", token=rider2["token"])
    s2, lst, _ = api.call("GET", "/users/me/emergency-contacts", token=rider2["token"])
    check("   emergency contact deleted", len(lst) == 2, lst)

    png = bytes.fromhex("89504E470D0A1A0A0000000D49484452000000010000000108060000001F15C4890000000D4944415478DA63F8FFFF3F0005FE02FEA7D5A5B80000000049454E44AE426082")
    s, me, _ = api.upload("/users/me/avatar", "a.png", "image/png", png, rider2["token"])
    check("   avatar upload works", s == 200 and me.get("avatarUrl"), (s, me))
    s, err, _ = api.upload("/users/me/avatar", "a.png", "image/png", b"not really an image at all", rider2["token"])
    check("   fake image rejected", s == 400, (s, err))
    s, err, _ = api.upload("/users/me/avatar", "big.png", "image/png", png + b"\0" * (2 * 1024 * 1024 + 10), rider2["token"])
    check("   avatar over 2 MB rejected", s == 400, (s, err))

    s, _, _ = api.call("POST", "/auth/change-password", {"currentPassword": "Wrong@1234", "newPassword": "Changed@456"}, rider2["token"])
    check("   change password needs current password", s in (400, 401, 403), s)
    s, _, _ = api.call("POST", "/auth/change-password", {"currentPassword": PASSWORD, "newPassword": "Changed@456"}, rider2["token"])
    check("   password changed", s in (200, 204), s)
    s, _, _ = api.call("POST", "/auth/login", {"email": rider2["email"], "password": PASSWORD})
    s2, body, hdrs = api.call("POST", "/auth/login", {"email": rider2["email"], "password": "Changed@456"})
    check("   old password refused, new one works", s == 401 and s2 == 200, (s, s2))
    cookie = hdrs.get("Set-Cookie").split(";")[0]
    s, _, _ = api.call("POST", "/auth/logout-all", token=body["accessToken"], headers={"X-Requested-With": "RideFinder"})
    s2, _, _ = api.call("POST", "/auth/refresh", headers={"Cookie": cookie, "X-Requested-With": "RideFinder"})
    s3, _, _ = api.call("GET", "/users/me", token=body["accessToken"])
    check("   sign out everywhere revokes refresh and access tokens", s in (200, 204) and s2 == 401 and s3 == 401, (s, s2, s3))

    # ------------------------------------------------------------------ admin moderation (seeded dev admin)
    s, body, _ = api.call("POST", "/auth/login", {"email": "admin@srmist.edu.in", "password": "RideFinder@123"})
    if s != 200:
        print("SKIP admin moderation checks: seeded admin account not available", s)
    else:
        adm = body["accessToken"]
        s, u, _ = api.call("POST", f"/admin/users/{rider3['id']}/verify", token=adm)
        check("   admin marks student SRM-verified", s == 200 and u["verificationLevel"] == "INSTITUTION_VERIFIED", (s, u))
        s, _, _ = api.call("POST", f"/admin/users/{outsider['id']}/suspend", {"days": 3, "reason": "e2e"}, adm)
        s2, _, _ = api.call("GET", "/users/me", token=outsider["token"])
        s3, err, _ = api.call("POST", "/auth/login", {"email": outsider["email"], "password": PASSWORD})
        check("   suspension signs the user out and blocks login", s == 200 and s2 == 401 and s3 == 403, (s, s2, s3, err))
        s, _, _ = api.call("POST", f"/admin/users/{outsider['id']}/reinstate", token=adm)
        s2, _, _ = api.call("POST", "/auth/login", {"email": outsider["email"], "password": PASSWORD})
        check("   reinstated user can sign in", s == 200 and s2 == 200, (s, s2))
        s, _, _ = api.call("POST", f"/admin/users/{outsider['id']}/ban", {"reason": "e2e"}, adm)
        s2, _, _ = api.call("POST", "/auth/login", {"email": outsider["email"], "password": PASSWORD})
        check("   banned user cannot sign in", s == 200 and s2 == 403, (s, s2))
        s, page, _ = api.call("GET", "/admin/reviews?size=50", token=adm)
        review = next(r for r in page["items"] if r["revieweeId"] == host["id"])
        s, _, _ = api.call("POST", f"/admin/reviews/{review['id']}/hide", token=adm)
        s2, prof, _ = api.call("GET", f"/users/{host['id']}", token=rider1["token"])
        s3, revs, _ = api.call("GET", f"/users/{host['id']}/reviews", token=rider1["token"])
        check("   hidden review leaves rating and public list", s == 200 and prof.get("rating") is None and revs["totalItems"] == 0, (s, prof, revs))
        s, _, _ = api.call("POST", f"/admin/reviews/{review['id']}/hide?hidden=false", token=adm)
        s2, prof, _ = api.call("GET", f"/users/{host['id']}", token=rider1["token"])
        check("   restored review counts again", s == 200 and prof.get("rating") is not None, (s, prof))
        s, audit, _ = api.call("GET", "/admin/audit-logs?size=50", token=adm)
        actions = {a["action"] for a in audit["items"]}
        check("   admin actions are audit-logged", {"USER_SUSPENDED", "USER_BANNED", "REVIEW_HIDDEN"} <= actions, actions)

    summary()


if __name__ == "__main__":
    main()
