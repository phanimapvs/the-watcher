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
    ("middle-earth", "Middle-earth", "Fantasy", "The Lord of the Rings, The Hobbit and the series and films set in the same world.", ["Q26214973", "Q142330074", "Q190214"]),
    ("jurassic-park", "Jurassic Park", "Science fiction", "Dinosaurs brought back to life, from the first park to today.", ["Q17862144", "Q2336369"]),
    ("mission-impossible", "Mission: Impossible", "Action", "Ethan Hunt's missions, and the television series they come from.", ["Q1356213", "Q87816991"]),
    ("planet-of-the-apes", "Planet of the Apes", "Science fiction", "The original films, the 2001 remake and the later reboot series.", ["Q731663"]),
    ("hunger-games", "The Hunger Games", "Science fiction", "Panem and the games its twelve districts are forced to play.", ["Q11885031"]),
    ("pirates", "Pirates of the Caribbean", "Adventure", "Captain Jack Sparrow and the cursed seas.", ["Q194318", "Q384426"]),
    ("x-men", "X-Men", "Superheroes", "Fox's films about mutants, with Wolverine and Deadpool, and the series tied to them.", ["Q2006869", "Q43230964"]),
    ("spider-man", "Spider-Man films", "Superheroes", "Every film run of Spider-Man, live action and animated.", ["Q2307877"]),
    ("dark-knight", "The Dark Knight trilogy", "Superheroes", "Christopher Nolan's three Batman films.", ["Q12859908"]),
    ("arrowverse", "Arrowverse", "Superheroes", "The linked DC television series that began with Arrow.", ["Q113094863", "Q20775209"]),
    ("the-boys", "The Boys", "Superheroes", "Superheroes gone wrong, and the series around them.", ["Q113071736"]),
    ("fast-furious", "Fast & Furious", "Action", "Street racing, heists and family.", ["Q1576873"]),
    ("james-bond", "James Bond", "Action", "Agent 007, from Dr. No to today.", ["Q2484680"]),
    ("john-wick", "John Wick", "Action", "The assassin who came back, and the world of the Continental.", ["Q29554576", "Q106544377"]),
    ("bourne", "Bourne", "Action", "An agent without a memory, hunted by the people who made him.", ["Q868683"]),
    ("rocky", "Rocky and Creed", "Drama", "Rocky Balboa's fights, and Adonis Creed's after him.", ["Q1078084"]),
    ("rambo", "Rambo", "Action", "John Rambo, a soldier who can't leave the war behind.", ["Q1621266"]),
    ("indiana-jones", "Indiana Jones", "Adventure", "The archaeologist with the hat and the whip.", ["Q2562640", "Q98018448"]),
    ("matrix", "The Matrix", "Science fiction", "The world as you know it is a simulation.", ["Q1210827", "Q20019907"]),
    ("terminator", "Terminator", "Science fiction", "Machines from the future, sent to change the past.", ["Q620588", "Q98063049"]),
    ("alien", "Alien", "Science fiction", "The perfect organism, and the people who keep finding it.", ["Q1990792"]),
    ("predator", "Predator", "Science fiction", "Hunters from space who come to Earth for sport.", ["Q2138108"]),
    ("back-to-the-future", "Back to the Future", "Science fiction", "Marty, Doc and a car that travels through time.", ["Q98112763", "Q91558"]),
    ("transformers", "Transformers", "Science fiction", "Autobots and Decepticons, in films and series.", ["Q1323565", "Q2073466"]),
    ("star-trek", "Star Trek", "Science fiction", "The voyages of Starfleet, in films and series.", ["Q1092", "Q18043309"]),
    ("stargate", "Stargate", "Science fiction", "A ring that opens a way to other worlds.", ["Q11927"]),
    ("monsterverse", "MonsterVerse", "Science fiction", "Godzilla, Kong and the other Titans.", ["Q21527684"]),
    ("avatar", "Avatar", "Science fiction", "James Cameron's Pandora.", ["Q29387886"]),
    ("dune", "Dune", "Science fiction", "The desert planet Arrakis, in every film and series version.", ["Q18011049", "Q109300883"]),
    ("blade-runner", "Blade Runner", "Science fiction", "Replicants and the people who hunt them.", ["Q48724847"]),
    ("mad-max", "Mad Max", "Action", "Survival on the roads of a ruined world.", ["Q3275141"]),
    ("men-in-black", "Men in Black", "Science fiction", "The agents who keep the aliens among us a secret.", ["Q6816260", "Q3305670"]),
    ("ghostbusters", "Ghostbusters", "Comedy", "Who you're going to call, in films and animated series.", ["Q2365168"]),
    ("divergent", "Divergent", "Science fiction", "A city divided into factions, and one who fits none.", ["Q17512668"]),
    ("maze-runner", "Maze Runner", "Science fiction", "The Gladers and what lies beyond the maze.", ["Q18611408"]),
    ("tron", "Tron", "Science fiction", "Life inside the computer.", ["Q17130203"]),
    ("resident-evil", "Resident Evil", "Horror", "The Umbrella Corporation and its outbreaks.", ["Q220260"]),
    ("twilight", "Twilight", "Fantasy", "Bella, Edward and Jacob.", ["Q652599"]),
    ("narnia", "The Chronicles of Narnia", "Fantasy", "Through the wardrobe.", ["Q1211909"]),
    ("game-of-thrones", "Game of Thrones", "Fantasy", "Westeros, before and during the war for the throne.", ["Q17164884"]),
    ("the-witcher", "The Witcher", "Fantasy", "Geralt of Rivia and the Continent.", ["Q142592704", "Q1989642"]),
    ("the-last-airbender", "Avatar: The Last Airbender", "Fantasy", "The four nations and the Avatar, animated and live action.", ["Q60518601"]),
    ("conjuring", "The Conjuring Universe", "Horror", "The Warrens' cases, Annabelle and the Nun.", ["Q25339704"]),
    ("saw", "Saw", "Horror", "Jigsaw's games.", ["Q1145690"]),
    ("scream", "Scream", "Horror", "Ghostface, film after film.", ["Q388659"]),
    ("halloween", "Halloween", "Horror", "Michael Myers, in every version of the story.", ["Q1364022"]),
    ("insidious", "Insidious", "Horror", "The Further and what comes out of it.", ["Q16997013"]),
    ("a-quiet-place", "A Quiet Place", "Horror", "Don't make a sound.", ["Q111993071", "Q126949542"]),
    ("final-destination", "Final Destination", "Horror", "You can't cheat death.", ["Q223261"]),
    ("evil-dead", "Evil Dead", "Horror", "Ash, the cabin and the book.", ["Q921605"]),
    ("the-walking-dead", "The Walking Dead", "Horror", "The survivors, across all of its series.", ["Q3177580", "Q99429862"]),
    ("breaking-bad", "Breaking Bad", "Crime", "Walter White, Jesse Pinkman and Saul Goodman.", ["Q113461786"]),
    ("dexter", "Dexter", "Crime", "The killer who hunts killers.", ["Q98538809", "Q98539264"]),
    ("the-godfather", "The Godfather", "Crime", "The Corleone family.", ["Q3225260"]),
    ("oceans", "Ocean's", "Crime", "Danny Ocean, his crew and his sister's.", ["Q4463076"]),
    ("knives-out", "Knives Out", "Crime", "Benoit Blanc's cases.", ["Q115676286"]),
    ("kingsman", "Kingsman", "Action", "Tailors by day.", ["Q17018738", "Q44099631"]),
    ("toy-story", "Toy Story", "Animation", "Woody, Buzz and what toys do when you leave the room.", ["Q2316015"]),
    ("cars", "Cars", "Animation", "Lightning McQueen and Radiator Springs.", ["Q5046850"]),
    ("monsters-inc", "Monsters, Inc.", "Animation", "Mike, Sulley and the monsters at work.", ["Q6902872"]),
    ("the-incredibles", "The Incredibles", "Animation", "A family of superheroes.", ["Q55360232"]),
    ("frozen", "Frozen", "Animation", "Elsa, Anna and Arendelle.", ["Q18148065"]),
    ("shrek", "Shrek", "Animation", "The ogre, his friends and Puss in Boots.", ["Q1203222"]),
    ("ice-age", "Ice Age", "Animation", "Manny, Sid, Diego and an acorn.", ["Q98831520"]),
    ("despicable-me", "Despicable Me and Minions", "Animation", "Gru, his girls and the Minions.", ["Q5264979"]),
    ("how-to-train-your-dragon", "How to Train Your Dragon", "Animation", "Hiccup, Toothless and Berk, in films and series.", ["Q3715071"]),
    ("kung-fu-panda", "Kung Fu Panda", "Animation", "Po, the Dragon Warrior.", ["Q2081372"]),
    ("madagascar", "Madagascar", "Animation", "Four zoo animals a long way from New York.", ["Q2261392", "Q125396701"]),
    ("hotel-transylvania", "Hotel Transylvania", "Animation", "Dracula's hotel for monsters.", ["Q61732288"]),
    ("sonic", "Sonic the Hedgehog", "Animation", "The blue hedgehog, in films and series.", ["Q131916745"]),
    ("dragon-ball", "Dragon Ball", "Anime", "Goku's story, in every series and film.", ["Q2020", "Q16515139"]),
    ("naruto", "Naruto", "Anime", "Naruto, Boruto and the Hidden Leaf.", ["Q642", "Q1088263"]),
    ("one-piece", "One Piece", "Anime", "Luffy's search for the greatest treasure, in series and films.", ["Q673", "Q16682047"]),
    ("yrf-spy", "YRF Spy Universe", "Indian cinema", "Tiger, Kabir and Pathaan.", ["Q109255401"]),
    ("cop-universe", "Cop Universe", "Indian cinema", "Rohit Shetty's Singham, Simmba and Sooryavanshi.", ["Q60768065"]),
    ("dhoom", "Dhoom", "Indian cinema", "Jai, Ali and the thieves they chase.", ["Q5269743"]),
    ("kgf", "K.G.F", "Indian cinema", "Rocky and the gold fields of Kolar.", ["Q111973464"]),
    # Wikidata has no series for these; their titles are in MORE.
    ("baahubali", "Baahubali", "Indian cinema", "The kingdom of Mahishmati.", []),
    ("drishyam", "Drishyam", "Indian cinema", "A father, an alibi and the police, in Malayalam and Hindi.", []),
    ("krrish", "Krrish", "Indian cinema", "Rohit, Jadoo and the hero Krrish.", []),
    ("lokesh", "Lokesh Cinematic Universe", "Indian cinema", "Lokesh Kanagaraj's linked films about drugs, agents and gangs.", []),
    ("pushpa", "Pushpa", "Indian cinema", "Pushpa Raj and the red sandalwood trade.", []),
    ("hit", "HIT", "Indian cinema", "The Homicide Intervention Team's cases, in Telugu, with the Hindi remake.", []),
    ("sony-spider-man", "Sony's Spider-Man Universe", "Superheroes", "Venom, Morbius and Spider-Man's other foes.", []),
    ("die-hard", "Die Hard", "Action", "John McClane, in the wrong place at the wrong time.", []),
    ("the-purge", "The Purge", "Horror", "One night a year when all crime is legal.", []),
    ("percy-jackson", "Percy Jackson", "Fantasy", "The son of Poseidon, in films and a series.", []),
    ("night-at-the-museum", "Night at the Museum", "Comedy", "What the exhibits do after closing time.", []),
]
# Titles Wikidata doesn't link to their series. The year is for those without a date there.
MORE = {
    "middle-earth": ["m1362", "m123"], "spider-man": ["m569094", "m911916", "m969681"], "x-men": ["t138502"], "oceans": ["m402900"], "resident-evil": ["m1576", "t108296"], "cop-universe": ["m496524", "m285803"],
    "fast-furious": ["m384018"], "matrix": ["m55931"], "blade-runner": [("t84553", "2021")], "star-trek": [("t223530", "2026")], "baahubali": ["m256040", "m350312", ("t253371", "2024")], "drishyam": ["m244049", "m352173", "m706872", "m1029827"],
    "krrish": ["m25516", "m32740", "m204435"], "lokesh": ["m587030", "m743563", "m949229"], "pushpa": ["m690957", "m857598"], "hit": ["m678391", "m887109", ("m811945", "2022"), ("m1060046", "2025")], "sony-spider-man": ["m335983", "m580489", "m526896", "m912649", "m634492", "m539972"],
    "die-hard": ["m562", "m1573", "m1572", "m1571", "m47964"], "the-purge": ["m158015", "m238636", "m316727", "m442249", "t80213", "m602223"], "percy-jackson": ["m32657", "m76285", "t103540"], "night-at-the-museum": ["m1593", "m18360", "m181533"],
}
# Not part of the story, or not made by the rights holders.
OUT = ("fan film", "web series", "micro-series", "documentary", "short film", "parody", "talk show", "making-of", "film series", "film trilogy")
# Parodies, documentaries, tributes and re-cuts of episodes that Wikidata files under the same name.
SKIP = {"m653528", "m278427", "m625651", "m394387", "m17244", "t118924", "m287663", "m899082", "m72803", "m541618", "t3122", "m1126842", "m385733",
    # Making-of films, talk shows, single or joined episodes, shorts, and films listed twice.
    "m31162", "t98069", "m281661", "m1733878", "m222148", "t56150", "m588216", "m330127", "m361999", "m521494", "m1143894", "m1462546", "m731926", "m767590", "m771592", "m927124", "m573374", "m414260", "t100451", "m522055", "m57656", "m73362",
    "t66346", "m591278", "m736759", "t42021", "t64902", "t65664", "m665287", "m381696", "m54551", "m54559", "m576575", "m279443", "m279442", "m275298", "m1584793", "m698940"}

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

def more():
    want = {k if isinstance(k, str) else k[0]: None if isinstance(k, str) else k[1] for v in MORE.values() for k in v}; found = {}
    for p, letter in (("P4947", "m"), ("P4983", "t")):
        for r in ask("""SELECT ?n (SAMPLE(?en) AS ?name) (MIN(?d) AS ?day) WHERE { VALUES ?n { %s } ?i wdt:%s ?n . OPTIONAL { ?i rdfs:label ?en FILTER(LANG(?en) IN ("en", "mul")) } OPTIONAL { ?i wdt:P577|wdt:P580 ?d } } GROUP BY ?n""" % (" ".join('"%s"' % k[1:] for k in want if k[0] == letter), p)):
            k = letter + r["n"]["value"]; day = r.get("day", {}).get("value", want[k] or "")[:10]
            # The first of January is how a bare year comes out here.
            found[k] = dict(key=k, name=r["name"]["value"], released=day[:4] if day.endswith("-01-01") else day, item="")
    assert set(want) == set(found) and all(x["released"] for x in found.values()), "not found: %s" % (set(want) - set(found))
    return found

if __name__ == "__main__":
    out = []
    with ThreadPoolExecutor(3) as pool: every = list(pool.map(lambda x: members(x[4]) if x[4] else [], LIST))
    extra = more()
    for (id, name, kind, about, ids), m in zip(LIST, every):
        m = sorted({x["key"]: x for x in m + [dict(extra[k if isinstance(k, str) else k[0]]) for k in MORE.get(id, [])]}.values(), key=lambda x: x["released"])
        print(name, len(m)); [print("  ", x["released"], x["key"], x["name"]) for x in m]
        by, story = STORY.get(id, ("", [])); assert set(story) <= {x["key"] for x in m}, "a title in the story order is missing"
        for x in m: x.update({"story": story.index(x["key"]) + 1} if x["key"] in story else {}); del x["item"]
        out.append(dict(id=id, name=name, category=kind, about=about, storyBy=by, titles=m))
    path = os.path.join(os.path.dirname(__file__), "..", "app", "src", "main", "assets", "universes.json")
    json.dump(out, open(path, "w", encoding="utf-8"), ensure_ascii=False, indent=0)
