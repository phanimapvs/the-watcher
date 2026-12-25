"""Local stand-in for TMDB, so the app can be tested without a key. Never shipped.
Run: python tools/fake_tmdb.py   then build with -Pfake. Any key works except ones starting with "bad"."""
import datetime as D, json, os, re
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from urllib.parse import parse_qs, urlparse

ART = os.path.join(os.path.dirname(__file__), "..", "design", "close-to-original", "j")
day = lambda n: (D.date.today() + D.timedelta(days=n)).isoformat()
G = {18: "Drama", 9648: "Mystery", 878: "Science Fiction", 53: "Thriller", 16: "Animation", 27: "Horror"}
FILMS = [(1, "The Long Meridian", 141, "meridian", 878, "Asha Rao"), (2, "Hollow Pines", 109, "pines", 9648, "Asha Rao"), (3, "The Quiet Floor", 96, "pines", 18, "Asha Rao"),
         (4, "Cold Harbour", 111, "beacon", 9648, "Len Voss"), (5, "Perigee", 118, "perigee", 878, "Len Voss"), (6, "Crimson Field", 111, "crimson", 16, "Mio Tanaka"),
         (7, "Paper Moon Oath", 72, "crimson", 16, "Mio Tanaka"), (8, "Last Lamp", 78, "beacon", 18, "Len Voss"), (9, "Salt Road", 155, "meridian", 18, "Asha Rao"),
         (10, "Neon Tide", 104, "district", 53, "Len Voss"), (17, "A Film With No Poster And A Very Long Name Indeed", 0, None, 18, ""), (12, "Interstellar", 169, "perigee", 878, ""),
         (13, "Glass Orbit", 102, "perigee", 878, "Len Voss"), (14, "Night Ferry", 99, "beacon", 53, "Mio Tanaka"), (15, "Red Static", 88, "crimson", 27, "Asha Rao"), (16, "Low Sun", 124, "meridian", 18, "Mio Tanaka")]
# id, name, episodes per season, minutes, picture, days ago the last season began
SHOWS = [(101, "Rain District", [9, 7], 51, "district", 21), (102, "Night Beacon", [10], 38, "beacon", 200), (103, "Iron Moon", [12], 45, "crimson", 300), (104, "Endless Harbour", [24] * 13, 24, "beacon", 400), (105, "Crimson Voyage", [61,16,15,38,13,52,33,35,73,45,26,14,101,58,62,50,118,33,36,197,46], 24, "crimson", 500)]
ARCS = {105: {13: "The Long Winter", 14: "Harbour War", 20: "Island of Masks"}}
# film: (release type, days from today); type 0 is only a worldwide date
DATES = {1: [(3, 3)], 5: [(3, -12), (4, 5)], 10: [(3, 16)], 13: [(0, 75)], 14: [(4, -4)], 16: [(3, 0)], 17: [(0, 100)]}
pic = lambda p, k: f"/{p}.jpg" if p else None

PEOPLE = {900: ("Asha Rao", "Directing"), 901: ("Len Voss", "Directing"), 902: ("Mio Tanaka", "Directing"), 903: ("Ira Bell", "Acting"), 904: ("Noor Haddad", "Sound"), 905: ("Tomas Reyes", "Acting")}
ID = {n: i for i, (n, _) in PEOPLE.items()}
SERIES = {500: ("The Meridian Collection", [1, 9, 16])}
UNIVERSE = {t["key"]: t for u in json.load(open(os.path.join(os.path.dirname(__file__), "../app/src/main/assets/universes.json"), encoding="utf-8")) for t in u["titles"]}
NEWS = []  # GET /3/test/news adds a project for Asha Rao, as if TMDB had just listed it
def who(name, **x): return dict(id=ID[name], name=name, profile_path=None, known_for_department=PEOPLE[ID[name]][1], **x)
def crew(f): return [who(n, job=j) for n, j in ((f[5], "Director"), (f[5], "Screenplay"), ("Noor Haddad", "Original Music Composer")) if n]
def cast(f): return [who("Ira Bell", character="Captain Sol"), who("Tomas Reyes", character=f"Guard {f[0]}")]
def person(i):
    n = PEOPLE[i][0]; m = lambda f, **x: dict(film(f), media_type="movie", original_language="en", **x)
    return dict(id=i, name=n, known_for_department=PEOPLE[i][1], profile_path=None, biography=f"{n} is an invented person used for testing. " * 6, combined_credits={
        "cast": [m(f, character=c["character"]) for f in FILMS for c in cast(f) if c["id"] == i] + [dict(show(SHOWS[0]), media_type="tv", character="Self", genre_ids=[10767])],
        "crew": [m(f, job=c["job"]) for f in FILMS for c in crew(f) if c["id"] == i] + ([dict(id=990, title="The Unmade Film", media_type="movie", release_date="", job="Director")] if i == 900 else []) + (NEWS if i == 900 else [])})
def known(key):
    t = UNIVERSE[key]; n = int(key[1:]); p = ["meridian", "pines", "beacon", "perigee", "crimson", "district"][n % 6]; d = t["released"] if len(t["released"]) == 10 else t["released"] + "-06-01"; f = (n, t["name"], 0, p, 878, "Asha Rao")
    return dict(id=n, title=t["name"], name=t["name"], release_date=d, first_air_date=d, poster_path=pic(p, "p"), backdrop_path=pic(p, "b"), overview="A stand-in for testing.", genres=[{"name": "Science Fiction"}], runtime=120, seasons=[], credits={"crew": crew(f), "cast": cast(f)}, **{"watch/providers": WATCH})

def film(f): return dict(original_language=["en", "ja", "ko"][f[0] % 3], origin_country=[["US", "JP", "KR"][f[0] % 3]], id=f[0], title=f[1], release_date=day(-300) if f[0] != 10 else day(16), poster_path=pic(f[3], "p"), backdrop_path=pic(f[3], "b"), overview=f"{f[1]} is an invented film used for testing. A surveyor walks a line across a moving desert.", genre_ids=[f[4]], popularity=20 - f[0])
def show(s): return dict(original_language="en", origin_country=["GB"], id=s[0], name=s[1], first_air_date=day(-900), poster_path=pic(s[4], "p"), backdrop_path=pic(s[4], "b"), overview="An invented series used for testing.", genre_ids=[53], popularity=5)
def eps(s, n): return [dict(season_number=n, episode_number=e, name=f"Chapter {e}", runtime=s[3], overview="Someone returns an umbrella that recorded a crime.", still_path=pic(["crimson", "district", "beacon", "meridian", "pines", "perigee"][(n + e) % 6], "b") if s[0] in (101, 105) else None,
    air_date=None if s[0] == 101 and n == 2 and e == 7 else day((-s[5] if n == len(s[2]) else -700) + 7 * (e - 1)) if s[0] == 101 else day(-300)) for e in range(1, s[2][n - 1] + 1)]
WORDS = ["time travel", "artificial intelligence", "sea", "revenge", "aftercreditsstinger"]
def words(i): return [{"id": 100 + n, "name": w} for n, w in enumerate(WORDS) if (i + n) % 3]
# Films nobody has on record, for discovery zones: any language or genre you ask for.
NEW = [(700 + i, n, 90 + 7 * i, p, 18, w) for i, (n, p, w) in enumerate([("Harbour of Kites", "beacon", "Mio Tanaka"), ("The Ninth Window", "pines", "Asha Rao"), ("Salt and Thunder", "crimson", "Len Voss"), ("A Map of Rain", "district", "Mio Tanaka")])]
FOUND = {}  # what each was last found as, so its own page agrees
WATCH = {"results": {c: {"flatrate": [{"provider_name": "Lumen"}, {"provider_name": "Tidebox"}]} for c in ("US", "IN")}}

def answer(path, q):
    if path == "authentication": return {"success": True}
    if path == "search/multi":
        t = q["query"][0].lower()
        r = [dict(film(f), media_type="movie") for f in FILMS if t in f[1].lower()] + [dict(show(s), media_type="tv") for s in SHOWS if t in s[1].lower()]
        r += [who(n, media_type="person", known_for=[film(FILMS[0]), film(FILMS[1])]) for n in ID if t in n.lower()]
        return {"results": r}
    if path == "discover/movie" and "vote_count.gte" in q:
        first = q.get("primary_release_date.gte", [f"{D.date.today().year - 9}-01-01"])[0]; ids = [int(x) for x in re.split("[,|]", q.get("with_genres", ["27"])[0])]; r = []
        for f in (NEW[:3] if "with_genres" in q else NEW[2:]):
            FOUND[f[0]] = dict(id=f[0], title=f[1], release_date=f"{int(first[:4]) + 4}-03-02", original_language=q.get("with_original_language", ["en"])[0], genre_ids=ids[:2], poster_path=pic(f[3], "p"), backdrop_path=pic(f[3], "b"), overview="Invented."); r.append(FOUND[f[0]])
        return {"results": r}
    if (m := re.fullmatch(r"movie/(\d+)", path)) and int(m[1]) in FOUND:
        f = next(f for f in NEW if f[0] == int(m[1])); d = FOUND[f[0]]
        return dict(d, runtime=f[2], vote_average=8.2, vote_count=900, genres=[{"name": G.get(i, "Drama")} for i in d["genre_ids"]], credits={"crew": crew(f), "cast": cast(f)}, keywords={"keywords": words(f[0])}, **{"watch/providers": WATCH})
    if path == "discover/movie":
        lo, hi = next(((q[k + ".gte"][0], q[k + ".lte"][0]) for k in ("release_date", "primary_release_date") if k + ".gte" in q))
        kind = {"3|2": 3, "4": 4}.get(q.get("with_release_type", [""])[0]); r = []
        for i, dates in DATES.items():
            f = next(f for f in FILMS if f[0] == i); d = [day(n) for t, n in dates if t == (kind or 0) or (kind is None)]
            r += [dict(film(f), release_date=x) for x in d if lo <= x <= hi][:1]
        return {"results": r}
    if path == "discover/tv":
        return {"results": [dict(show(s), first_air_date=day(n)) for s, n in ((SHOWS[1], -9), (SHOWS[2], 4), (SHOWS[3], 40)) if q["first_air_date.gte"][0] <= day(n) <= q["first_air_date.lte"][0]]}
    if m := re.fullmatch(r"(movie|tv)/(\d+)/watch/providers", path): return WATCH if int(m[2]) % 2 == 0 else {"results": {}}
    if m := re.fullmatch(r"movie/(\d+)/release_dates", path):
        return {"results": [{"iso_3166_1": c, "release_dates": [{"release_date": day(n) + "T00:00:00.000Z", "type": t} for t, n in DATES.get(int(m[1]), []) if t]} for c in ("US", "IN")]}
    if path == "test/news": NEWS[:] = [dict(id=991, title="Second Meridian", media_type="movie", release_date=day(200), job="Director")]; return {}
    if m := re.fullmatch(r"person/(\d+)", path): return person(int(m[1])) if int(m[1]) in PEOPLE else None
    if path == "search/collection": return {"results": [dict(id=i, name=n, overview="An invented film series.", poster_path=pic("meridian", "p")) for i, (n, _) in SERIES.items() if q["query"][0].lower() in n.lower()]}
    if m := re.fullmatch(r"collection/(\d+)", path):
        n, ids = SERIES[int(m[1])]; return dict(id=int(m[1]), name=n, overview="An invented film series.", poster_path=pic("meridian", "p"), backdrop_path=pic("meridian", "b"), parts=[film(f) for f in FILMS if f[0] in ids])
    if (m := re.fullmatch(r"(movie|tv)/(\d+)", path)) and m[1][0] + m[2] in UNIVERSE and not any(x[0] == int(m[2]) for x in FILMS + SHOWS): return known(m[1][0] + m[2])
    if path in ("movie/popular", "trending/all/week"): return {"results": [film(f) for f in FILMS]}
    if path == "trending/movie/week": return {"results": [dict(film(f), media_type="movie") for f in FILMS]}
    if path == "trending/tv/week": return {"results": [dict(show(s), media_type="tv") for s in SHOWS]}
    if path.endswith("/recommendations"): return {"results": [dict(film(f), media_type="movie") for f in FILMS[12:14]]}
    if path == "tv/popular": return {"results": [show(s) for s in SHOWS]}
    if m := re.fullmatch(r"movie/(\d+)", path):
        f = next(f for f in FILMS if f[0] == int(m[1]))
        return dict(film(f), runtime=f[2], vote_average=6 + f[0] % 4, vote_count=900, genres=[{"name": G[f[4]]}], keywords={"keywords": words(f[0])}, credits={"crew": crew(f), "cast": cast(f)}, belongs_to_collection=next((dict(id=i, name=n) for i, (n, ids) in SERIES.items() if f[0] in ids), None), **{"watch/providers": WATCH if f[0] % 2 else {"results": {}}})
    if m := re.fullmatch(r"tv/(\d+)", path):
        s = next(s for s in SHOWS if s[0] == int(m[1])); a = q.get("append_to_response", [""])[0]
        d = dict(show(s), vote_average=8.1, vote_count=700, episode_run_time=[s[3]], genres=[{"name": "Thriller"}], seasons=[{"season_number": n, "name": ARCS.get(s[0], {}).get(n, f"Season {n}")} for n in range(len(s[2]) + 1)], created_by=[{"name": "Len Voss"}], keywords={"results": words(s[0])}, **{"watch/providers": WATCH})
        for n in re.findall(r"season/(\d+)", a): d[f"season/{n}"] = {"episodes": eps(s, int(n))}
        return d

class H(BaseHTTPRequestHandler):
    protocol_version = "HTTP/1.1"
    def log_message(self, *a): pass
    def do_GET(self):
        u = urlparse(self.path); q = parse_qs(u.query); code, kind = 200, "application/json"
        if u.path == "/ai/v1/models": body = json.dumps({"data": [{"id": "small-test"}, {"id": "big-test"}, {"id": "text-embedding-x"}]}).encode(); code = 401 if self.headers.get("Authorization") == "Bearer bad" else 200
        elif u.path == "/update": v = open(UPDATE).read().strip() if os.path.exists(UPDATE) else ""; code = 200 if v else 503; body = json.dumps({"tag_name": f"v{v}", "body": "Intro\n\n- A first new thing\n- A second new thing", "assets": [{"browser_download_url": f"https://github.com/phanimapvs/the-watcher/releases/download/v{v}/The-Watcher-{v}.apk"}]}).encode()
        elif u.path.startswith("/t/p/"): body, kind = open(os.path.join(ART, os.path.basename(u.path)), "rb").read(), "image/jpeg"
        else:
            key = q.get("api_key", [self.headers.get("Authorization", "")])[0]
            r = None if key.startswith("bad") else answer(u.path.removeprefix("/3/"), q)
            code = 401 if key.startswith("bad") else 200 if r is not None else 404; body = json.dumps(r or {}).encode()
        self.send_response(code); self.send_header("Content-Type", kind); self.send_header("Content-Length", str(len(body))); self.end_headers(); self.wfile.write(body)

# The version /update answers with. Without this file it fails.
UPDATE = os.path.join(os.path.dirname(__file__), "update.txt")

# A stand-in for an AI service, at http://10.0.2.2:8099/ai/v1. It answers by keyword and prints what it was sent.
def n(name, year=None, kind="film", why=""): return {"name": name, "year": year, "kind": kind, "why": why}
SAID = [
    ("dream", [{"do": "Suggest", "names": [n("Glass Orbit", 2026, why="Someone wakes up in the same orbit every day."), n("Red Static", 2026, why="A radio that plays tomorrow's news."), n("Low Sun", why="Two people share one dream."), n("A Film That Was Never Made", 1999, why="Made up.")]}], "It sounds like one of these."),
    ("everything", [{"do": "List", "names": [n(x) for x in ("Glass Orbit", "Red Static", "Low Sun", "Night Ferry", "Salt Road")]}], ""),
    ("lamp stories", [{"do": "AddUniverse", "text": "The Lamp stories", "names": [n("Last Lamp"), n("Night Ferry"), n("Rain District", kind="series"), n("Not A Real One")]}], ""),
    ("loved", [{"do": "Watch", "names": [n("Salt Road")]}, {"do": "Score", "names": [n("Salt Road")], "number": 9}], ""),
    ("cosy", [{"do": "Find", "rules": [{"trait": "Genre", "op": "Is", "values": ["Comedy", "Family"]}]}, {"do": "DropTables", "names": []}], ""),
]
def post(h):
    body = json.loads(h.rfile.read(int(h.headers["Content-Length"]))); asked = body["messages"][-1]["content"]; print("AI got:", asked.replace("\n", " / "), flush=True)
    steps, say = next(((s, t) for w, s, t in SAID if w in asked.split("Asked now:")[-1].lower()), ([], "I only help with films and series."))
    out = json.dumps({"choices": [{"message": {"role": "assistant", "content": "```json\n" + json.dumps({"steps": steps, "say": say}) + "\n```"}}]}).encode()
    ok = h.headers.get("Authorization") != "Bearer bad"; h.send_response(200 if ok else 401); h.send_header("Content-Type", "application/json"); h.send_header("Content-Length", str(len(out))); h.end_headers(); h.wfile.write(out)
H.do_POST = post

if __name__ == "__main__": ThreadingHTTPServer(("127.0.0.1", 8099), H).serve_forever()
