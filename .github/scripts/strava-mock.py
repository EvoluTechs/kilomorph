#!/usr/bin/env python3
"""Faux serveur Kilomorph + faux Strava pour l'émulateur (10.0.2.2:8765).

Routes : /token, /refresh, /revoke (serveur Kilomorph) et /api/v3/athlete/activities (Strava).
Après la première lecture des activités, une nouvelle course apparaît (test de la notification).
Journal des requêtes dans le fichier passé en argument.
"""
import calendar, json, sys, time
from http.server import BaseHTTPRequestHandler, HTTPServer
from urllib.parse import urlparse, parse_qs

LOG = open(sys.argv[1] if len(sys.argv) > 1 else "/dev/stdout", "a", buffering=1)
now = int(time.time())
day = 86400


def act(i, name, sport, km, dplus, pace, ago, manual=False):
    start = now - ago
    return {"id": 9000 + i, "name": name, "sport_type": sport, "type": sport, "distance": km * 1000,
            "total_elevation_gain": dplus, "moving_time": int(km * pace), "manual": manual,
            "start_date": time.strftime("%Y-%m-%dT%H:%M:%SZ", time.gmtime(start))}


ACTS = [
    act(1, "Footing du lundi", "Run", 6.2, 40, 330, 20 * day),
    act(2, "Vélo boulot", "Ride", 18.0, 90, 150, 15 * day),
    act(3, "Rando au Salève", "Hike", 9.5, 620, 720, 12 * day),
    act(4, "Tapis saisi à la main", "Run", 5.0, 0, 340, 9 * day, manual=True),
    act(5, "Sortie longue", "Run", 14.1, 180, 345, 6 * day),
    act(6, "Trail des crêtes", "TrailRun", 11.3, 540, 420, 2 * day),
]
NEW = act(7, "Fractionné du soir", "Run", 8.4, 60, 300, 3600)
reads = 0


class H(BaseHTTPRequestHandler):
    def reply(self, code, body):
        data = json.dumps(body).encode()
        self.send_response(code)
        self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(data)))
        self.end_headers()
        self.wfile.write(data)

    def log_message(self, fmt, *args):
        LOG.write("%s %s\n" % (time.strftime("%H:%M:%S"), fmt % args))

    def do_POST(self):
        body = self.rfile.read(int(self.headers.get("Content-Length", 0)) or 0).decode()
        LOG.write("POST %s %s\n" % (self.path, body))
        u = urlparse(self.path)
        route = parse_qs(u.query).get("r", [u.path.rstrip("/").split("/")[-1]])[0]
        if route in ("token", "refresh"):
            return self.reply(200, {"access_token": "acc-%d" % time.time(), "refresh_token": "ref", "expires_at": now + 6 * 3600,
                                    "scope": "read,activity:read_all", "athlete": {"id": 42, "firstname": "Yannick"}})
        if route == "revoke":
            return self.reply(200, {"ok": True})
        self.reply(404, {"error": "not_found"})

    def do_GET(self):
        global reads
        u = urlparse(self.path)
        LOG.write("GET %s auth=%s\n" % (self.path, self.headers.get("Authorization")))
        if u.path == "/api/v3/athlete/activities":
            after = int(parse_qs(u.query).get("after", ["0"])[0])
            page = int(parse_qs(u.query).get("page", ["1"])[0])
            items = ACTS + ([NEW] if reads >= 1 else [])
            reads += 1
            out = [a for a in items if calendar.timegm(time.strptime(a["start_date"], "%Y-%m-%dT%H:%M:%SZ")) > after]
            return self.reply(200, sorted(out, key=lambda a: a["start_date"], reverse=True) if page == 1 else [])
        self.reply(200, {"ok": True, "configured": True})


HTTPServer(("0.0.0.0", 8765), H).serve_forever()
