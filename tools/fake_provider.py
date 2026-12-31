"""
A pretend IPTV provider for testing mytv on the emulator. Nothing real: made-up channels,
a made-up TV guide, and streams that point at public test videos.

    python tools/fake_provider.py            # listens on 127.0.0.1:8080

In the emulator sign in with server 10.0.2.2:8080, username demo, password demo123.
Any other password gives the "wrong login" answer, so that screen can be tested too.
Only listens on this computer (127.0.0.1); the emulator reaches it through 10.0.2.2.
"""

import base64
import json
import struct
import sys
import time
import zlib
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from urllib.parse import parse_qs, urlparse

ARGS = [a for a in sys.argv[1:] if not a.startswith("--")]
PORT = int(ARGS[0]) if ARGS else 8080
# --block-mytv: act like a provider that only serves apps it recognises, and send mytv's own name a web page.
BLOCK_MYTV = "--block-mytv" in sys.argv
USER, PASSWORD = "demo", "demo123"

TEST_STREAMS = [
    "https://test-streams.mux.dev/x36xhzz/x36xhzz.m3u8",
    "https://devstreaming-cdn.apple.com/videos/streaming/examples/img_bipbop_adv_example_fmp4/master.m3u8",
]

CATEGORIES = [
    ("1", "News"),
    ("2", "Sports"),
    ("3", "Movies"),
    ("4", "Kids"),
    ("5", "Music"),
    ("6", "Documentaries"),
    ("7", "Lifestyle"),
    ("8", "Religious"),
]

# (name, category, logo colour or None)
CHANNELS = [
    ("City News 24", "1", (0xE1, 0x4B, 0x3C)),
    ("World Report", "1", None),
    ("Business Today", "1", (0x2F, 0x80, 0xED)),
    ("Morning Desk", "1", None),
    ("Sports Arena 1", "2", (0x27, 0xAE, 0x60)),
    ("Sports Arena 2", "2", (0x27, 0xAE, 0x60)),
    ("Goal TV", "2", None),
    ("Racing Live", "2", None),
    ("Cinema Gold", "3", (0xF2, 0xC9, 0x4C)),
    ("Family Movies", "3", None),
    ("Action Screen", "3", (0xEB, 0x57, 0x57)),
    ("Classic Films", "3", None),
    ("Kids Fun", "4", (0xBB, 0x6B, 0xD9)),
    ("Cartoon Time", "4", None),
    ("Little Learners", "4", None),
    ("Music Hits", "5", (0xF2, 0x99, 0x4A)),
    ("Retro Beats", "5", None),
    ("Nature World", "6", (0x6F, 0xCF, 0x97)),
    ("History Plus", "6", None),
    ("Science Today", "6", (0x56, 0xCC, 0xF2)),
    ("Travel Life", "7", None),
    ("Kitchen Live", "7", (0xF2, 0x80, 0x5A)),
    ("Home & Garden", "7", None),
    ("Quran Radio", "8", None),
    ("KSA | Saudi Quran TV", "8", (0x1E, 0x8E, 0x5A)),
    ("Sunnah TV", "8", None),
]

SHOWS = {
    "1": ["Headlines", "The Evening Report", "Business Hour", "Weather Watch", "World Tonight", "Late Edition"],
    "2": ["Match of the Week", "Goals Round-up", "Pre-match Talk", "Classic Games", "Highlights", "Live: Cup Final"],
    "3": ["The Long Road", "Midnight Express Train", "Summer in the City", "The Last Heist", "Starlight", "Ocean Deep"],
    "4": ["Puzzle Pals", "The Busy Bears", "Rocket Kids", "Story Time", "Draw With Me", "Animal Friends"],
    "5": ["Top 40 Countdown", "Non-stop Hits", "Acoustic Sessions", "80s Rewind", "Chill Mix", "Live Concert"],
    "6": ["Wild Coasts", "Ancient Cities", "Inside the Atom", "Rivers of Ice", "Night Animals", "Lost Empires"],
    "7": ["Weekend Kitchen", "Garden Makeover", "Hidden Places", "Quick Dinners", "Room Rescue", "City Breaks"],
    "8": ["Recitation", "Tafsir", "Live from Makkah", "Recitation", "Duaa", "Live from Makkah"],
}

SLOT = 30 * 60  # every programme is 30 minutes

VOD_CATEGORIES = [("11", "Action"), ("12", "Comedy"), ("13", "Family")]
# (id, name, category, days since added, rating, colour or None)
MOVIES = [
    (5001, "The Last Heist (2024)", "11", 2, "7.1", (0xEB, 0x57, 0x57)),
    (5002, "Summer in the City", "12", 40, "6.4", None),
    (5003, "Rocket Family", "13", 1, "7.8", (0x56, 0xCC, 0xF2)),
    (5004, "Midnight Express Train", "11", 120, "", (0x2F, 0x80, 0xED)),
    (5005, "Ocean Deep", "13", 9, "8.2", (0x6F, 0xCF, 0x97)),
    (5006, "Laugh Out Loud", "12", 0, "5.9", (0xF2, 0xC9, 0x4C)),
    (5007, "Starlight", "11", 300, "6.8", None),
]

SERIES_CATEGORIES = [("21", "Drama"), ("22", "Kids")]
# (id, name, category, hours since a new episode, colour, episodes per season)
SERIES = [
    (7001, "City Lights", "21", 3, (0xBB, 0x6B, 0xD9), [4, 3]),
    (7002, "The Busy Bears", "22", 200, (0xF2, 0x99, 0x4A), [5]),
    (7003, "Cold Case Files", "21", 30, None, [3, 3, 2]),
]


def png_logo(rgb, size=96):
    """A coloured ring with a dot in the middle, as a PNG, built without any image library."""
    r, g, b = rgb
    rows = []
    c = (size - 1) / 2
    for y in range(size):
        row = bytearray([0])
        for x in range(size):
            d = ((x - c) ** 2 + (y - c) ** 2) ** 0.5
            inside = d < size * 0.46 and (d > size * 0.32 or d < size * 0.16)
            row += bytes([r, g, b, 255]) if inside else bytes([0, 0, 0, 0])
        rows.append(bytes(row))
    raw = zlib.compress(b"".join(rows), 9)

    def chunk(kind, data):
        return struct.pack(">I", len(data)) + kind + data + struct.pack(">I", zlib.crc32(kind + data) & 0xFFFFFFFF)

    header = struct.pack(">IIBBBBB", size, size, 8, 6, 0, 0, 0)
    return b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", header) + chunk(b"IDAT", raw) + chunk(b"IEND", b"")


def b64(text):
    return base64.b64encode(text.encode("utf-8")).decode("ascii")


def streams(host, category=None):
    out = []
    for i, (name, cat, logo) in enumerate(CHANNELS, start=1):
        if category and category != cat:
            continue
        out.append({
            "num": i,
            "name": name,
            "stream_type": "live",
            "stream_id": 1000 + i,
            "stream_icon": f"http://{host}/logo/{1000 + i}.png" if logo else "",
            "epg_channel_id": f"ch{1000 + i}",
            "added": str(int(time.time()) - i * 86400),
            "category_id": cat,
            "tv_archive": 0,
        })
    return out


def short_epg(stream_id, limit):
    index = stream_id - 1001
    if not 0 <= index < len(CHANNELS):
        return {"epg_listings": []}
    cat = CHANNELS[index][1]
    shows = SHOWS[cat]
    now = int(time.time())
    # Stagger channels by 10 minutes so the progress bars differ.
    offset = (index % 3) * 600
    start = (now - offset) // SLOT * SLOT + offset
    listings = []
    for n in range(max(1, limit)):
        s = start + n * SLOT
        title = shows[(s // SLOT + index) % len(shows)]
        listings.append({
            "id": str(s),
            "epg_id": f"ch{stream_id}",
            "title": b64(title),
            "description": b64(f"{title} on {CHANNELS[index][0]}. A made-up programme for testing."),
            "start_timestamp": str(s),
            "stop_timestamp": str(s + SLOT),
        })
    return {"epg_listings": listings}


class Handler(BaseHTTPRequestHandler):
    server_version = "FakeProvider/1.0"

    def log_message(self, fmt, *args):
        # Keep the log short and never print passwords.
        sys.stderr.write("%s %s\n" % (self.command, urlparse(self.path).path))

    def send_json(self, data, code=200):
        body = json.dumps(data).encode("utf-8")
        self.send_response(code)
        self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(body)))
        self.end_headers()
        self.wfile.write(body)

    def do_GET(self):
        url = urlparse(self.path)
        q = {k: v[0] for k, v in parse_qs(url.query).items()}
        host = self.headers.get("Host", f"10.0.2.2:{PORT}")

        if BLOCK_MYTV and self.headers.get("User-Agent", "").startswith("mytv/") and not url.path.startswith("/logo/"):
            body = b"<html><head><title>Access Denied</title></head><body>Unsupported player</body></html>"
            self.send_response(200)
            self.send_header("Content-Type", "text/html")
            self.send_header("Content-Length", str(len(body)))
            self.end_headers()
            self.wfile.write(body)
            return

        if url.path.startswith("/logo/"):
            try:
                sid = int(url.path.rsplit("/", 1)[1].split(".")[0])
                rgb = CHANNELS[sid - 1001][2]
            except (ValueError, IndexError):
                rgb = None
            if not rgb:
                self.send_error(404)
                return
            body = png_logo(rgb)
            self.send_response(200)
            self.send_header("Content-Type", "image/png")
            self.send_header("Content-Length", str(len(body)))
            self.end_headers()
            self.wfile.write(body)
            return

        if url.path.startswith("/poster/"):
            try:
                pid = int(url.path.rsplit("/", 1)[1].split(".")[0])
                rgb = {m[0]: m[5] for m in MOVIES}.get(pid) or {x[0]: x[4] for x in SERIES}.get(pid)
            except ValueError:
                rgb = None
            if not rgb:
                self.send_error(404)
                return
            body = png_logo(rgb, size=120)
            self.send_response(200)
            self.send_header("Content-Type", "image/png")
            self.send_header("Content-Length", str(len(body)))
            self.end_headers()
            self.wfile.write(body)
            return

        if url.path.startswith(("/movie/", "/series/")):
            parts = url.path.split("/")
            if len(parts) < 5 or parts[2] != USER or parts[3] != PASSWORD:
                self.send_error(403)
                return
            sid = int(parts[4].split(".")[0]) if parts[4].split(".")[0].isdigit() else 0
            self.send_response(302)
            self.send_header("Location", TEST_STREAMS[sid % len(TEST_STREAMS)])
            self.end_headers()
            return

        if url.path.startswith("/live/"):
            parts = url.path.split("/")
            if len(parts) < 5 or parts[2] != USER or parts[3] != PASSWORD:
                self.send_error(403)
                return
            sid = int(parts[4].split(".")[0]) if parts[4].split(".")[0].isdigit() else 0
            self.send_response(302)
            self.send_header("Location", TEST_STREAMS[sid % len(TEST_STREAMS)])
            self.end_headers()
            return

        if url.path != "/player_api.php":
            self.send_error(404)
            return

        if q.get("username") != USER or q.get("password") != PASSWORD:
            self.send_json({"user_info": {"auth": 0}})
            return

        action = q.get("action")
        if action is None:
            now = int(time.time())
            self.send_json({
                "user_info": {
                    "username": USER,
                    "auth": 1,
                    "status": "Active",
                    "exp_date": str(now + 200 * 86400),
                    "is_trial": "0",
                    "active_cons": "0",
                    "created_at": str(now - 30 * 86400),
                    "max_connections": "2",
                    "allowed_output_formats": ["m3u8", "ts"],
                },
                "server_info": {
                    "url": host.split(":")[0],
                    "port": str(PORT),
                    "server_protocol": "http",
                    "timezone": "UTC",
                    "timestamp_now": now,
                },
            })
        elif action == "get_live_categories":
            self.send_json([{"category_id": c, "category_name": n, "parent_id": 0} for c, n in CATEGORIES])
        elif action == "get_live_streams":
            self.send_json(streams(host, q.get("category_id")))
        elif action in ("get_short_epg", "get_simple_data_table"):
            try:
                sid = int(q.get("stream_id", "0"))
            except ValueError:
                sid = 0
            self.send_json(short_epg(sid, int(q.get("limit", "4") or 4)))
        elif action == "get_vod_categories":
            self.send_json([{"category_id": c, "category_name": n, "parent_id": 0} for c, n in VOD_CATEGORIES])
        elif action == "get_series_categories":
            self.send_json([{"category_id": c, "category_name": n, "parent_id": 0} for c, n in SERIES_CATEGORIES])
        elif action == "get_vod_streams":
            now = int(time.time())
            self.send_json([{
                "num": i + 1, "name": name, "stream_type": "movie", "stream_id": mid,
                "stream_icon": f"http://{host}/poster/{mid}.png" if rgb else "",
                "rating": rating, "added": str(now - days * 86400), "category_id": cat,
                # The test videos are HLS, so the fake says so; real providers mostly send mp4 or mkv.
                "container_extension": "m3u8",
            } for i, (mid, name, cat, days, rating, rgb) in enumerate(MOVIES)])
        elif action == "get_vod_info":
            mid = int(q.get("vod_id", "0") or 0)
            m = next((x for x in MOVIES if x[0] == mid), None)
            if not m:
                self.send_json({"info": [], "movie_data": []})
                return
            self.send_json({
                "info": {
                    "movie_image": f"http://{host}/poster/{mid}.png" if m[5] else "",
                    "plot": f"A made-up film called {m[1]}, for testing mytv. Nothing real here.",
                    "genre": dict(VOD_CATEGORIES)[m[2]], "cast": "Sam Example, Alex Test",
                    "director": "Jo Placeholder", "releasedate": "2023-05-01", "rating": m[4],
                    "duration_secs": 634, "duration": "00:10:34", "backdrop_path": [],
                },
                "movie_data": {"stream_id": mid, "name": m[1], "container_extension": "m3u8"},
            })
        elif action == "get_series":
            now = int(time.time())
            self.send_json([{
                "num": i + 1, "name": name, "series_id": sid,
                "cover": f"http://{host}/poster/{sid}.png" if rgb else "",
                "plot": f"{name} is a made-up show for testing.", "genre": dict(SERIES_CATEGORIES)[cat],
                "releaseDate": "2021-09-01", "last_modified": str(now - hours * 3600),
                "rating": "7.5", "category_id": cat,
            } for i, (sid, name, cat, hours, rgb, seasons) in enumerate(SERIES)])
        elif action == "get_series_info":
            sid = int(q.get("series_id", "0") or 0)
            x = next((v for v in SERIES if v[0] == sid), None)
            if not x:
                self.send_json({"info": [], "episodes": [], "seasons": []})
                return
            episodes = {}
            for season, count in enumerate(x[5], start=1):
                episodes[str(season)] = [{
                    "id": str(sid * 100 + season * 10 + n), "episode_num": n,
                    "title": f"{x[1]} - S{season:02d}E{n:02d} - Chapter {n}",
                    "container_extension": "m3u8", "season": season,
                    "info": {"plot": f"Episode {n} of season {season}.", "duration_secs": 634},
                } for n in range(1, count + 1)]
            self.send_json({
                "seasons": [{"season_number": i + 1} for i in range(len(x[5]))],
                "info": {"name": x[1], "cover": f"http://{host}/poster/{sid}.png" if x[4] else "",
                         "plot": f"{x[1]} is a made-up show for testing.", "genre": dict(SERIES_CATEGORIES)[x[2]],
                         "releaseDate": "2021-09-01", "rating": "7.5"},
                "episodes": episodes,
            })
        else:
            self.send_json({})


if __name__ == "__main__":
    print(f"Fake provider on http://127.0.0.1:{PORT}  (emulator: 10.0.2.2:{PORT})", flush=True)
    ThreadingHTTPServer(("127.0.0.1", PORT), Handler).serve_forever()
