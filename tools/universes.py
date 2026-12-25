"""Builds app/src/main/assets/universes.json from Wikidata (CC0), which stores TMDB ids. Never shipped.
Run: python tools/universes.py   then raise SEED in data/Universes.kt so phones pick up the new list."""
import json, os, time, urllib.parse, urllib.request
from concurrent.futures import ThreadPoolExecutor

# id, name, category, description, the Wikidata series, franchises or universes whose films and series count
LIST = [
    ("marvel", "Marvel Cinematic Universe", "Superheroes", "Marvel Studios' heroes, whose films and series share one story.", ["Q642878"]),
    ("star-wars", "Star Wars", "Science fiction", "The galaxy far, far away, in films, live-action and animated series.", ["Q462"]),
    ("dceu", "DC Extended Universe", "Superheroes", "The DC films that began with Man of Steel, and the series tied to them.", ["Q18281265"]),
    ("dcu", "DC Universe", "Superheroes", "The DC Studios films and series that share a new continuity.", ["Q116545465"]),
    ("wizarding-world", "Wizarding World", "Fantasy", "Harry Potter, Fantastic Beasts and their world of magic.", ["Q30739117"]),
    ("middle-earth", "Middle-earth", "Fantasy", "Peter Jackson's films of The Lord of the Rings and The Hobbit.", ["Q26214973"]),
    ("jurassic-park", "Jurassic Park", "Science fiction", "Dinosaurs brought back to life, from the first park to today.", ["Q17862144"]),
    ("mission-impossible", "Mission: Impossible", "Action", "Ethan Hunt's missions, and the television series they come from.", ["Q1356213", "Q87816991"]),
    ("planet-of-the-apes", "Planet of the Apes", "Science fiction", "The original films, the 2001 remake and the later reboot series.", ["Q731663"]),
]
# Not part of the story, or not made by the rights holders.
OUT = ("fan film", "web series", "micro-series", "documentary", "short film", "parody", "talk show", "making-of", "film series", "film trilogy")
# Parodies, documentaries, tributes and re-cuts of episodes that Wikidata files under the same name.
SKIP = {"m653528", "m278427", "m625651", "m394387", "m17244", "t118924", "m287663", "m899082", "m72803", "m541618", "t3122", "m1126842", "m385733"}

# Story order, only where the makers publish one. Read on 2026-12-25 from https://www.starwars.com/news/star-wars-movies-and-series-guide
# Left out because that page marks them as spanning several periods: the three Tales series and Resistance.
STORY = {"star-wars": ("StarWars.com", ["t114479", "m1893", "m1894", "m12180", "t4194", "m1895", "t105971", "t289219", "m348350", "t92830", "t83867", "t60554", "m330459", "m11", "m1891", "m1892", "t82856", "t115036", "t114461", "t202879", "m1228710", "m140607", "m181808", "m181812"])}

def ask(q):
    url = "https://query.wikidata.org/sparql?" + urllib.parse.urlencode({"query": q, "format": "json"})
    for wait in (5, 20, 60):
        try: return json.load(urllib.request.urlopen(urllib.request.Request(url, headers={"User-Agent": "universe-list-builder/1.0"}), timeout=90))["results"]["bindings"]
        except OSError: time.sleep(wait)
    raise SystemExit("Wikidata didn't answer")

def members(ids):
    rows = ask("""SELECT ?i ?m ?t ?en ?mul ?a ?ap ?b ?bp ?ty WHERE { VALUES ?u { %s } ?i (wdt:P179|wdt:P8345|wdt:P1434|wdt:P361) ?u .
        { ?i wdt:P4947 ?m } UNION { ?i wdt:P4983 ?t } OPTIONAL { ?i p:P577/psv:P577 ?x . ?x wikibase:timeValue ?a ; wikibase:timePrecision ?ap } OPTIONAL { ?i p:P580/psv:P580 ?y . ?y wikibase:timeValue ?b ; wikibase:timePrecision ?bp }
        OPTIONAL { ?i rdfs:label ?en FILTER(LANG(?en) = "en") } OPTIONAL { ?i rdfs:label ?mul FILTER(LANG(?mul) = "mul") }
        OPTIONAL { ?i wdt:P31 ?k . ?k rdfs:label ?ty FILTER(LANG(?ty) = "en") } }""" % " ".join("wd:" + i for i in ids))
    found = {}
    for r in rows:
        v = lambda k: r.get(k, {}).get("value"); key = "m" + v("m") if v("m") else "t" + v("t")
        name = v("en") or v("mul"); x = found.setdefault(key, dict(name=name, item=v("i").rsplit("/", 1)[1], days=set(), types=set()))
        # A re-release can carry the same TMDB id; the plain title is the shorter one.
        if name and (not x["name"] or len(name) < len(x["name"])): x["name"] = name
        # Some dates are only a year. Those stay a year, so they never pose as 1 January.
        x["days"] |= {d[:10] if p == "11" else d[:4] for d, p in ((v("a"), v("ap")), (v("b"), v("bp"))) if d and d[0].isdigit()}; x["types"].add(v("ty") or "")
    # Without a date it is only a plan.
    first = lambda days: min([d for d in days if len(d) == 10] or days)
    good = [(first(x["days"]), k, x) for k, x in found.items() if x["days"] and x["name"] and k not in SKIP and not x["name"].lower().startswith(("lego ", "untitled ")) and not any(o in t for o in OUT for t in x["types"])]
    for k, x in found.items():
        if k not in {g[1] for g in good}: print("   left out:", k, x["name"], sorted(x["types"]))
    return [dict(key=k, name=x["name"], released=d, item=x["item"]) for d, k, x in sorted(good)]

if __name__ == "__main__":
    out = []
    with ThreadPoolExecutor(3) as pool: every = list(pool.map(members, [x[4] for x in LIST]))
    for (id, name, kind, about, ids), m in zip(LIST, every):
        print(name, len(m)); [print("  ", x["released"], x["key"], x["name"]) for x in m]
        by, story = STORY.get(id, ("", [])); assert set(story) <= {x["key"] for x in m}, "a title in the story order is missing"
        for x in m: x.update({"story": story.index(x["key"]) + 1} if x["key"] in story else {}); del x["item"]
        out.append(dict(id=id, name=name, category=kind, about=about, storyBy=by, titles=m))
    path = os.path.join(os.path.dirname(__file__), "..", "app", "src", "main", "assets", "universes.json")
    json.dump(out, open(path, "w", encoding="utf-8"), ensure_ascii=False, indent=0)
