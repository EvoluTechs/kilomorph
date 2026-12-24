#!/usr/bin/env python3
"""Faux serveur Kilomorph + faux Strava pour l'émulateur (10.0.2.2:8765).

Routes : /token, /refresh, /revoke, /bonus, /redeem, /claim (serveur Kilomorph) et /api/v3/athlete/activities (Strava).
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
if "--ancienne" in sys.argv:  # sortie hors des 30 derniers jours (test de réinstallation)
    ACTS.append(act(8, "Marathon d'automne", "Run", 42.2, 210, 340, 80 * day))
NEW = act(7, "Fractionné du soir", "Run", 8.4, 60, 300, 3600)
reads = 0
# Codes promo et parrainage : un filleul arrivé (300 éclats en attente), code promo BIENVENUE.
pending = [{"id": 7, "amount": 300, "reason": "Un ami a rejoint Kilomorph avec ton code"}]
used = set()
# Joueurs : pseudo#code, recherche, amis.
PLAYERS = [{"pseudo": "Malik", "tag": "7K2Q", "species": "taureau"}, {"pseudo": "Marion", "tag": "B4XZ", "species": "coureur_trail"},
           {"pseudo": "Inès", "tag": "Q9PA", "species": "raton"}]
me = {}
friends = []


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
        global pending
        data = json.loads(body or "{}")
        global me, friends
        if route == "player":
            me = {"pseudo": data.get("pseudo") or me.get("pseudo", "?"), "tag": "Y4N1", "species": data.get("species")}
            return self.reply(200, dict(me, friend=False))
        if route == "search":
            q = data.get("q", "").split("#")[0].lower()
            out = [dict(p, friend=p["pseudo"] in friends) for p in PLAYERS if p["pseudo"].lower().startswith(q)]
            return self.reply(200, {"players": out})
        if route == "friends":
            return self.reply(200, {"friends": [dict(p, friend=True) for p in PLAYERS if p["pseudo"] in friends]})
        if route in ("friend_add", "friend_remove"):
            name = data.get("pseudo")
            friends = [f for f in friends if f != name] + ([name] if route == "friend_add" else [])
            return self.reply(200, {"ok": True})
        if route == "bonus":
            return self.reply(200, {"referral_code": "KM7F3K2Q", "referrals": 1, "referrals_max": 20, "referred": False,
                                    "can_be_referred": True, "referral_days": 30, "reward_referee": 300,
                                    "reward_referrer": 300, "rewards": pending})
        if route == "redeem":
            code = "".join(ch for ch in data.get("code", "").upper() if ch.isalnum())
            if code != "BIENVENUE":
                return self.reply(400, {"error": "unknown_code", "message": "Ce code n’existe pas."})
            if code in used:
                return self.reply(409, {"error": "already_used", "message": "Tu as déjà utilisé ce code."})
            used.add(code)
            pending = pending + [{"id": 8, "amount": 200, "reason": "Code promo BIENVENUE"}]
            return self.reply(200, {"ok": True, "kind": "promo", "amount": 200, "message": "Code accepté : +200 éclats !"})
        if route == "claim":
            ids = set(data.get("ids", []))
            pending = [r for r in pending if r["id"] not in ids]
            return self.reply(200, {"ok": True})
        self.reply(404, {"error": "not_found"})

    def do_GET(self):
        global reads
        u = urlparse(self.path)
        LOG.write("GET %s auth=%s\n" % (self.path, self.headers.get("Authorization")))
        if u.path == "/api/v3/athlete":
            return self.reply(200, {"id": 42, "firstname": "Yannick"})
        if u.path == "/api/v3/athlete/activities":
            after = int(parse_qs(u.query).get("after", ["0"])[0])
            page = int(parse_qs(u.query).get("page", ["1"])[0])
            items = ACTS + ([NEW] if reads >= 1 else [])
            reads += 1
            out = [a for a in items if calendar.timegm(time.strptime(a["start_date"], "%Y-%m-%dT%H:%M:%SZ")) > after]
            return self.reply(200, sorted(out, key=lambda a: a["start_date"], reverse=True) if page == 1 else [])
        self.reply(200, {"ok": True, "configured": True})


HTTPServer(("0.0.0.0", 8765), H).serve_forever()
