import json, os, random, sys
root = os.path.join(os.path.dirname(os.path.abspath(__file__)), "canvas", "project")
os.makedirs(root, exist_ok=True)
random.seed(4)
uid = 0

def art(kind, style):
    """Original poster art. Every film here is invented."""
    global uid
    uid += 1
    g = f"g{uid}"
    if kind == "monsoon":
        rain = "".join(f'<path d="M{x} {y}l-7 34"/>' for x, y in ((random.randint(5, 300), random.randint(0, 400)) for _ in range(46)))
        body = f'''<defs><linearGradient id="{g}" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#b3132b"/><stop offset="1" stop-color="#ff6a3d"/></linearGradient></defs>
<rect width="300" height="450" fill="url(#{g})"/><circle cx="186" cy="150" r="92" fill="#ffd0a1"/><path d="M94 160h184v7H94zM98 180h176v9H98zM108 203h156v12H108z" fill="#f4573a"/>
<path d="M0 262C50 214 88 226 130 252S224 206 300 244V450H0Z" fill="#a3142f"/><path d="M0 306C62 262 120 300 168 292S252 262 300 296V450H0Z" fill="#6b0c26"/>
<path d="M0 352C80 322 150 356 300 330V450H0Z" fill="#2b0617"/><g fill="#2b0617"><path d="M106 334v-46c0-9 14-9 14 0v46z"/><circle cx="113" cy="274" r="7"/><path d="M84 272c4-26 54-26 58 0-10-6-19-6-29 0-10-6-19-6-29 0Z"/></g>
<g stroke="#ffe3c9" stroke-width="1.4" opacity=".5">{rain}</g>'''
    elif kind == "ferry":
        stars = "".join(f'<circle cx="{random.randint(0,300)}" cy="{random.randint(0,190)}" r="{random.choice([.7,1,1.5])}"/>' for _ in range(50))
        ref = "".join(f'<rect x="{92+i*14}" y="{306+random.randint(0,8)}" width="5" height="{random.randint(30,90)}"/>' for i in range(10))
        body = f'''<defs><linearGradient id="{g}" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#0c1a4f"/><stop offset="1" stop-color="#3d6fd6"/></linearGradient></defs>
<rect width="300" height="450" fill="url(#{g})"/><g fill="#dfe9ff">{stars}</g><circle cx="78" cy="104" r="46" fill="#f3f0dc"/><circle cx="94" cy="96" r="42" fill="#16296a"/>
<path d="M0 262C70 236 110 256 170 244S260 236 300 252V300H0Z" fill="#1a337f"/><rect y="290" width="300" height="160" fill="#0a1540"/>
<path d="M66 280h178l-22 28H88z" fill="#050a22"/><path d="M92 254h126v26H92z" fill="#e8ecf7"/><path d="M112 232h80v22h-80z" fill="#c4cde6"/><path d="M160 206h18v26h-18z" fill="#e4364b"/>
<g fill="#ffcf5c"><path d="M100 262h10v9h-10zM120 262h10v9h-10zM140 262h10v9h-10zM160 262h10v9h-10zM180 262h10v9h-10zM200 262h10v9h-10zM122 239h8v8h-8zM142 239h8v8h-8zM174 239h8v8h-8z"/><g opacity=".45">{ref}</g></g>
<g stroke="#3d6fd6" stroke-width="2" opacity=".6"><path d="M10 330h60M210 344h70M30 380h44M190 396h90M80 424h70"/></g>'''
    elif kind == "signal":
        body = f'''<defs><linearGradient id="{g}" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#e9f4ee"/><stop offset="1" stop-color="#7cc7bd"/></linearGradient></defs>
<rect width="300" height="450" fill="url(#{g})"/><g fill="none" stroke="#0d4a4d" stroke-width="6"><circle cx="150" cy="132" r="34"/><circle cx="150" cy="132" r="66" opacity=".7"/><circle cx="150" cy="132" r="100" opacity=".45"/><circle cx="150" cy="132" r="138" opacity=".25"/></g>
<circle cx="150" cy="132" r="13" fill="#ff4d2e"/><path d="M150 140 104 372h14l32-160 32 160h14z" fill="#082c30"/><path d="M126 290h48v7h-48zM116 336h68v7h-68zM136 236h28v6h-28z" fill="#082c30"/>
<path d="M0 372C70 340 130 366 190 358S270 346 300 362V450H0Z" fill="#0d4a4d"/><path d="M0 408C90 384 190 414 300 394V450H0Z" fill="#082c30"/>'''
    elif kind == "express":
        body = f'''<defs><linearGradient id="{g}" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#ffc233"/><stop offset="1" stop-color="#ff8a3c"/></linearGradient></defs>
<rect width="300" height="450" fill="url(#{g})"/><circle cx="70" cy="86" r="40" fill="#fff3cf"/><path d="M0 230 74 130l54 70 60-92 112 132v60H0Z" fill="#e2632b"/><path d="M0 268 96 200l80 60 70-46 54 40v60H0Z" fill="#b03a2a"/>
<path d="M0 262h300v16H0z" fill="#3a1023"/><path d="M0 278h300v172h-22c0-74-50-74-50 0h-40c0-74-50-74-50 0H98c0-74-50-74-50 0H0Z" fill="#5a1730"/>
<path d="M0 222h236c24 0 42 16 46 40H0z" fill="#12355b"/><path d="M0 246h278l4 8H0z" fill="#ffc233"/><g fill="#fff3cf"><path d="M12 230h24v11H12zM48 230h24v11H48zM84 230h24v11H84zM120 230h24v11h-24zM156 230h24v11h-24zM192 230h24v11h-24zM236 231c12 2 20 6 26 12h-26z"/></g>
<path d="M0 420c80-16 200 14 300-6v36H0z" fill="#1f7a8c"/>'''
    else:  # orchard
        fruit = "".join(f'<circle cx="{150+random.randint(-86,86)}" cy="{170+random.randint(-60,56)}" r="9"/>' for _ in range(15))
        body = f'''<rect width="300" height="450" fill="#f7a9bd"/><circle cx="150" cy="172" r="132" fill="#fbd0da"/><path d="M142 400c6-80-4-120-46-172l10-6c24 28 36 44 42 66 2-34 0-60-8-92l12-2c8 30 10 56 10 86 10-22 24-36 48-56l8 8c-44 42-58 84-52 168z" fill="#4a1942"/>
<g fill="#7b2d6b"><circle cx="96" cy="160" r="48"/><circle cx="150" cy="120" r="56"/><circle cx="208" cy="162" r="50"/><circle cx="150" cy="182" r="46"/></g><g fill="#ff5d5d">{fruit}</g>
<path d="M0 392c90-30 210-30 300 0v58H0Z" fill="#4a1942"/>'''
    return f'<svg viewBox="0 0 300 450" preserveAspectRatio="xMidYMid slice" aria-hidden="true" style="display: block; {style}">{body}</svg>'

ICON = {
 "home": '<path d="M4 11 12 4l8 7v9h-5v-6H9v6H4z"/>',
 "shelf": '<path d="M5 4h4v16H5zM10 4h4v16h-4zM15.5 5l3.8-1 3 15-3.8 1z"/>',
 "search": '<circle cx="11" cy="11" r="6.5"/><path d="m16 16 5 5"/>',
 "you": '<path d="M4 20V10M10 20V4M16 20v-7M22 20H2"/>',
 "plus": '<path d="M12 5v14M5 12h14"/>', "check": '<path d="m5 12 5 5L20 7"/>',
 "back": '<path d="m14 5-7 7 7 7"/>', "share": '<path d="M12 15V4m0 0L8 8m4-4 4 4M5 13v7h14v-7"/>',
}
def icon(n, s=22):
    return f'<svg width="{s}" height="{s}" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">{ICON[n]}</svg>'

def nav(names, on, ink, dim, font, style):
    out = ""
    for key, label in zip(("home", "shelf", "search", "you"), names):
        c = ink if key == on else dim
        out += f'<button style="flex: 1; min-height: 52px; border: 0; background: none; color: {c}; font: 600 12px {font}; display: flex; flex-direction: column; align-items: center; justify-content: center; gap: 4px">{icon(key)}{label}</button>'
    return f'<nav aria-label="Main" style="display: flex; {style}">{out}</nav>'

def page(path, title, fonts, family, bg, ink, body):
    html = f'''<!doctype html>
<html lang="en">
<head>
<meta charset="utf-8">
<title>{title}</title>
<script src="./support.js"></script>
</head>
<body>
<x-dc>
<helmet>
<link rel="stylesheet" href="https://fonts.googleapis.com/css2?{fonts}&display=swap">
<style>
body{{margin:0}}
a{{color:inherit;text-decoration:none}}a:hover{{color:inherit}}
</style>
</helmet>
<div style="position: relative; width: 390px; height: 844px; box-sizing: border-box; overflow: hidden; background: {bg}; color: {ink}; font-family: {family}">
{body}
</div>
</x-dc>
<script type="text/x-dc" data-dc-script data-props='{{"$preview":{{"width":390,"height":844}}}}'>
class Component extends DCLogic {{
renderVals() {{
return {{}};
}}
}}
</script>
</body>
</html>
'''
    open(os.path.join(root, path), "w", encoding="utf-8", newline="\n").write(html)

full = "position: absolute; inset: 0; width: 100%; height: 100%"

# ---------- Look 1: One-sheet ----------
F1, B1 = "family=Anton&family=Barlow:wght@500;600;700", "Barlow, sans-serif"
page("Main.dc.html", "One-sheet home", F1, B1, "#2b0617", "#fff4e8", f'''
<a href="OneSheet-Movie.dc.html" aria-label="Open Red Monsoon" style="position: absolute; inset: 0 0 150px">{art("monsoon", full)}</a>
<div style="position: absolute; left: 20px; right: 20px; top: 44px; display: flex; align-items: center; gap: 20px; font: 400 21px Anton, sans-serif"><span style="padding-block: 11px 7px; border-bottom: 4px solid #fff4e8">Tonight</span><span style="padding-block: 11px; color: #ffe0cf">Up next</span><span style="padding-block: 11px; color: #ffe0cf">New</span><span style="margin-left: auto; font: 700 14px {B1}; background: #2b0617; padding: 9px 14px">3 of 12</span></div>
<div style="position: absolute; left: 20px; right: 20px; bottom: 166px; display: flex; flex-direction: column; gap: 14px">
<h1 style="margin: 0; font: 400 96px/0.94 Anton, sans-serif; text-transform: uppercase; letter-spacing: -1px">Red<br>Monsoon</h1>
<p style="margin: 0; font: 600 16px/1.4 {B1}">2026, 2h 14m, thriller. On two services you have.</p>
<div style="display: flex; gap: 8px"><button style="flex: 1; min-height: 60px; border: 0; background: #fff4e8; color: #2b0617; font: 400 22px Anton, sans-serif; display: flex; align-items: center; justify-content: center; gap: 10px">{icon("check",24)}Watched it</button><button aria-label="Save for later" style="width: 60px; min-height: 60px; border: 0; background: #ff6a3d; color: #2b0617">{icon("plus",28)}</button></div>
</div>
<div style="position: absolute; left: 0; right: 0; bottom: 72px; height: 72px; overflow: hidden; background: #16296a">{art("ferry", "position: absolute; left: 0; top: -270px; width: 390px; height: 585px; opacity: .55")}<div style="position: absolute; inset: 0; padding: 0 20px; display: flex; align-items: center; justify-content: space-between"><span style="font: 400 32px Anton, sans-serif; text-transform: uppercase">Night Ferry</span><span style="font: 600 14px {B1}">Swipe up</span></div></div>
{nav(("Tonight","Shelf","Search","You"), "home", "#fff4e8", "#d3a7a5", B1, "position: absolute; left: 0; right: 0; bottom: 0; height: 72px; align-items: center; background: #2b0617")}''')

bars = "".join(f'<div style="flex: 1; height: {h}px; background: {"#ff6a3d" if i < 8 else "#7a2340"}"></div>' for i, h in enumerate((16,20,25,30,36,42,48,54,60,66)))
cast = "".join(f'<div style="flex: none; width: 92px"><div style="height: 104px; background: {c}; display: flex; align-items: flex-end; justify-content: center; overflow: hidden"><svg width="92" height="96" viewBox="0 0 92 96" aria-hidden="true"><circle cx="46" cy="36" r="20" fill="{s}"/><path d="M8 96c2-26 18-36 38-36s36 10 38 36z" fill="{s}"/></svg></div><div style="padding-top: 8px; font: 700 14px/1.2 {B1}">{n}</div></div>' for n, c, s in (("Asha Rao","#ff6a3d","#6b0c26"),("Vikram Sen","#b3132b","#ffd0a1"),("Leela Das","#ffd0a1","#a3142f"),("Om Pillai","#6b0c26","#ff6a3d")))
page("OneSheet-Movie.dc.html", "One-sheet movie page", F1, B1, "#2b0617", "#fff4e8", f'''
<div style="position: absolute; left: 0; right: 0; top: 0; height: 316px; overflow: hidden">{art("monsoon", "position: absolute; left: 0; top: -40px; width: 390px; height: 585px")}</div>
<div style="position: absolute; left: 12px; right: 12px; top: 44px; display: flex; justify-content: space-between"><a href="Main.dc.html" aria-label="Back" style="width: 48px; height: 48px; background: #2b0617; display: grid; place-items: center">{icon("back")}</a><button aria-label="Share" style="width: 48px; height: 48px; border: 0; background: #2b0617; color: #fff4e8">{icon("share")}</button></div>
<div style="position: absolute; left: 20px; right: 20px; top: 244px; display: flex; flex-direction: column; gap: 22px">
<h1 style="margin: 0; font: 400 72px/0.95 Anton, sans-serif; text-transform: uppercase">Red<br>Monsoon</h1>
<div style="display: flex; align-items: flex-end; gap: 18px"><div><div style="font: 600 15px {B1}; color: #f3c9bd">Your score</div><div style="font: 400 92px/1 Anton, sans-serif; color: #ff8259">8.0</div></div><div aria-label="Score 8 out of 10" role="img" style="flex: 1; display: flex; align-items: flex-end; gap: 4px; padding-bottom: 12px">{bars}</div></div>
<p style="margin: 0; font: 500 16px/1.45 {B1}">A dam engineer has one night to empty a valley that refuses to believe her.</p>
<div style="display: flex; gap: 10px; overflow: hidden; margin-right: -20px">{cast}</div></div>
<div style="position: absolute; left: 0; right: 0; bottom: 0; padding: 14px 20px 20px; background: #2b0617; display: flex; gap: 8px"><button style="flex: 1; min-height: 60px; border: 0; background: #ff6a3d; color: #2b0617; font: 400 22px Anton, sans-serif">Log another watch</button><div style="padding: 0 16px; background: #6b0c26; display: flex; align-items: center; font: 700 15px/1.2 {B1}">Seen twice</div></div>''')

# ---------- Look 2: Ticket stubs ----------
F2, B2, D2 = "family=Big+Shoulders+Display:wght@800;900&family=Instrument+Sans:wght@500;600;700", "'Instrument Sans', sans-serif", "'Big Shoulders Display', sans-serif"
BLUE, PINK, NAVY = "#2430d9", "#ff7fae", "#0b0f3c"
def perf(y): return f'<div aria-hidden="true" style="position: absolute; left: -11px; right: -11px; top: {y}px; display: flex; align-items: center"><div style="width: 22px; height: 22px; border-radius: 50%; background: {BLUE}"></div><div style="flex: 1; border-top: 3px dashed #aeb3dc"></div><div style="width: 22px; height: 22px; border-radius: 50%; background: {BLUE}"></div></div>'
def stub(kind, name, date, rot, x, z): return f'<div style="position: absolute; left: {x}px; top: 12px; width: 104px; height: 178px; background: #fff; color: {NAVY}; transform: rotate({rot}deg); z-index: {z}; box-shadow: 0 6px 0 #141b8f"><div style="position: relative; height: 98px; overflow: hidden">{art(kind, full)}</div><div style="padding: 9px 9px; font: 900 18px/1 {D2}">{name}<div style="padding-top: 5px; font: 600 12px {B2}">{date}</div></div></div>'
page("Ticket-Home.dc.html", "Ticket stubs home", F2, B2, BLUE, "#ffffff", f'''
<div style="position: absolute; left: 20px; right: 20px; top: 48px; display: flex; align-items: center; justify-content: space-between"><h1 style="margin: 0; font: 900 40px/1 {D2}">Next up</h1><span style="background: {PINK}; color: {NAVY}; padding: 10px 14px; font: 700 14px {B2}; border-radius: 22px">5 waiting</span></div>
<a href="Ticket-Movie.dc.html" style="position: absolute; left: 20px; right: 20px; top: 108px; height: 384px; background: #fff; color: {NAVY}; border-radius: 6px; display: block">
<div style="position: relative; height: 190px; overflow: hidden; border-radius: 6px 6px 0 0">{art("ferry", "position: absolute; left: 0; top: -150px; width: 100%; height: 525px")}</div>
<div style="padding: 14px 18px; display: flex; justify-content: space-between; align-items: flex-end"><div><div style="font: 900 46px/0.95 {D2}">Night Ferry</div><div style="padding-top: 6px; font: 600 15px {B2}">The Wrong Harbour, 48 min</div></div></div>
{perf(278)}
<div style="position: absolute; left: 18px; right: 18px; bottom: 14px; height: 70px; display: flex; align-items: center; gap: 22px"><div><div style="font: 600 13px {B2}; color: #4a4f86">Season</div><div style="font: 900 38px/1 {D2}">1</div></div><div><div style="font: 600 13px {B2}; color: #4a4f86">Episode</div><div style="font: 900 38px/1 {D2}">9</div></div><div style="margin-left: auto; min-height: 56px; padding: 0 20px; background: {PINK}; border-radius: 4px; display: flex; align-items: center; font: 900 22px {D2}">Pull to tear</div></div></a>
<div style="position: absolute; left: 20px; right: 20px; top: 514px; display: flex; align-items: baseline; justify-content: space-between"><h2 style="margin: 0; font: 900 28px/1 {D2}">December stubs</h2><span style="font: 600 15px {B2}">4 films, 12 episodes</span></div>
<div style="position: absolute; left: 0; right: 0; top: 550px; height: 210px">{stub("express","Kaveri Express","2 Dec",-5,6,1)}{stub("signal","Last Signal","9 Dec",3,98,2)}{stub("orchard","Glass Orchard","15 Dec",-3,190,3)}{stub("monsoon","Red Monsoon","23 Dec",4,281,4)}</div>
{nav(("Next","Stubs","Search","You"), "home", "#ffffff", "#c9cdfb", B2, f"position: absolute; left: 0; right: 0; bottom: 0; height: 72px; align-items: center; background: {NAVY}; z-index: 9")}''')

punch = "".join(f'<div style="aspect-ratio: 1; border-radius: 50%; display: grid; place-items: center; font: 900 21px {D2}; {"background: " + BLUE + "; color: #fff" if i <= 9 else "border: 2px solid #aeb3dc; color: " + NAVY}">{i}</div>' for i in range(1, 11))
def cell(a, b): return f'<div><div style="font: 600 13px {B2}; color: #4a4f86">{a}</div><div style="font: 900 25px/1.1 {D2}">{b}</div></div>'
page("Ticket-Movie.dc.html", "Ticket stubs movie page", F2, B2, BLUE, "#ffffff", f'''
<div style="position: absolute; left: 12px; right: 20px; top: 44px; display: flex; align-items: center; justify-content: space-between"><a href="Ticket-Home.dc.html" aria-label="Back" style="width: 48px; height: 48px; display: grid; place-items: center">{icon("back",26)}</a><span style="font: 700 15px {B2}">Stub 31, 2026</span></div>
<div style="position: absolute; left: 20px; right: 20px; top: 100px; height: 604px; background: #fff; color: {NAVY}; border-radius: 6px">
<div style="position: relative; height: 250px; overflow: hidden; border-radius: 6px 6px 0 0">{art("signal", "position: absolute; left: 0; top: -20px; width: 100%; height: 525px")}<div style="position: absolute; right: 14px; top: 14px; transform: rotate(8deg); border: 3px solid #c1123f; color: #c1123f; background: #fff; padding: 4px 10px; font: 900 22px {D2}">Seen</div></div>
<div style="padding: 16px 18px; display: grid; gap: 16px"><h1 style="margin: 0; font: 900 54px/0.92 {D2}">Last Signal</h1>
<div style="display: grid; grid-template-columns: repeat(3, minmax(0, 1fr)); gap: 12px">{cell("Date","9 Dec")}{cell("Where","Cinema")}{cell("With","Ravi")}</div></div>
{perf(406)}
<div style="position: absolute; left: 18px; right: 18px; top: 434px; display: grid; gap: 12px"><div style="font: 700 16px {B2}">Punch your score</div><div style="display: grid; grid-template-columns: repeat(5, minmax(0, 1fr)); gap: 10px 20px; padding-inline: 14px">{punch}</div></div></div>
<div style="position: absolute; left: 20px; right: 20px; bottom: 44px; display: flex; gap: 10px"><button style="flex: 1; min-height: 58px; border: 0; border-radius: 4px; background: {PINK}; color: {NAVY}; font: 900 24px {D2}">Keep this stub</button><button aria-label="Share" style="width: 58px; border: 0; border-radius: 4px; background: #fff; color: {NAVY}">{icon("share")}</button></div>''')

# ---------- Look 3: Picture palace ----------
F3, B3, D3 = "family=Limelight&family=Outfit:wght@400;500;600", "Outfit, sans-serif", "Limelight, serif"
WINE, IV = "#22060f", "#fbeee0"
seats = ""
n = 0
for r in range(4):
    row = ""
    for c in range(13):
        n += 1
        on = n <= 31
        col = "#e2324c" if on else "#5b2132"
        row += f'<div style="flex: 1; height: {17 + r * 3}px; border-radius: 7px 7px 3px 3px; background: {col}; box-shadow: inset 0 -5px 0 {"#a11a33" if on else "#421523"}"></div>'
    seats += f'<div style="display: flex; gap: 4px; margin-inline: {36 - r * 12}px">{row}</div>'
bulbs = lambda k, on=99, lit='#fff0c2': "".join(f'<div style="width: 9px; height: 9px; border-radius: 50%; background: {lit if i < on else "#6b3340"}; box-shadow: {"0 0 9px #ffcf70" if i < on else "none"}"></div>' for i in range(k))
def leaf(kind, x, ry, s, z, op): return f'<div style="position: absolute; left: {x}px; top: 0; width: 124px; height: 180px; overflow: hidden; border-radius: 4px; transform: perspective(600px) rotateY({ry}deg) scale({s}); z-index: {z}; opacity: {op}; box-shadow: 0 14px 24px #0d0106">{art(kind, full)}</div>'
page("Palace-Home.dc.html", "Picture palace home", F3, B3, WINE, IV, f'''
<div aria-hidden="true" style="position: absolute; left: -60px; right: -60px; top: 0; height: 560px; background: radial-gradient(closest-side, #8c2036, {WINE})"></div>
<div style="position: absolute; left: 22px; right: 22px; top: 52px; border: 3px solid #d9a35a; background: #fdf3df; color: #22060f; border-radius: 6px; padding: 10px 12px; text-align: center"><div aria-hidden="true" style="display: flex; justify-content: space-between">{bulbs(17, 99, '#e59a1c')}</div><h1 style="margin: 8px 0 2px; font: 400 32px/1.1 {D3}">Night Ferry</h1><div style="padding-bottom: 8px; font: 600 15px {B3}">Episode 9 is ready for you</div><div aria-hidden="true" style="display: flex; justify-content: space-between">{bulbs(17, 99, '#e59a1c')}</div></div>
<a href="Palace-Movie.dc.html" aria-label="Open Night Ferry" style="position: absolute; left: 22px; right: 22px; top: 188px; height: 188px; overflow: hidden; clip-path: polygon(0 0, 100% 0, 95% 100%, 5% 100%)">{art("ferry", "position: absolute; left: 0; top: -190px; width: 100%; height: 520px")}</a>
<div aria-hidden="true" style="position: absolute; left: 0; right: 0; top: 376px; height: 150px; clip-path: polygon(11% 0, 89% 0, 100% 100%, 0 100%); background: linear-gradient(#5d7fd066, #5d7fd000)"></div>
<div style="position: absolute; left: 0; right: 0; top: 400px; height: 184px">{leaf("express",12,38,.82,1,.85)}{leaf("signal",70,24,.92,2,.95)}{leaf("orchard",254,-38,.82,1,.85)}{leaf("monsoon",196,-24,.92,2,.95)}<a href="Palace-Movie.dc.html" aria-label="Open Night Ferry" style="position: absolute; left: 133px; top: 0; z-index: 5; width: 124px; height: 180px; overflow: hidden; border-radius: 4px; outline: 3px solid #d9a35a; box-shadow: 0 16px 30px #0d0106">{art("ferry", full)}</a></div>
<div style="position: absolute; left: 20px; right: 20px; top: 606px; display: grid; gap: 12px"><div style="display: flex; justify-content: space-between; align-items: baseline"><h2 style="margin: 0; font: 400 21px {D3}">Your house this year</h2><span style="font: 600 15px {B3}">31 of 52 seats</span></div><div role="img" aria-label="31 of 52 seats filled" style="display: grid; gap: 5px">{seats}</div></div>
{nav(("House","Library","Search","You"), "home", "#ffd58f", "#cfa3a8", B3, "position: absolute; left: 0; right: 0; bottom: 0; height: 72px; align-items: center; background: #160309")}''')

folds = "repeating-linear-gradient(90deg, #7d1228 0 9px, #a31c38 9px 17px, #5d0b1d 17px 26px)"
eps = "".join(f'<div style="display: flex; align-items: center; gap: 14px; min-height: 52px; border-top: 1px solid #6b3340"><span style="width: 26px; font: 400 21px {D3}; color: #ffd58f">{i}</span><span style="flex: 1; font: 500 16px {B3}">{t}</span><button aria-label="{l}" style="width: 44px; height: 44px; border-radius: 50%; border: {b}; background: {bg}; color: #22060f">{icon("check",20) if s else ""}</button></div>' for i, t, s, l, b, bg in ((7,"Low Water",1,"Seen","0","#d9a35a"),(8,"A Borrowed Coat",1,"Seen","0","#d9a35a"),(9,"The Wrong Harbour",0,"Mark episode 9 seen","2px solid #d9a35a","transparent")))
page("Palace-Movie.dc.html", "Picture palace show page", F3, B3, WINE, IV, f'''
<div style="position: absolute; left: 0; right: 0; top: 0; height: 372px; overflow: hidden">{art("ferry", "position: absolute; left: 0; top: -60px; width: 390px; height: 585px")}
<div aria-hidden="true" style="position: absolute; left: 0; top: 0; width: 76px; height: 100%; background: {folds}; border-radius: 0 0 90px 0"></div><div aria-hidden="true" style="position: absolute; right: 0; top: 0; width: 76px; height: 100%; background: {folds}; border-radius: 0 0 0 90px"></div>
<div aria-hidden="true" style="position: absolute; left: 0; right: 0; top: 0; height: 36px; background: {folds}; border-bottom: 4px solid #d9a35a"></div></div>
<a href="Palace-Home.dc.html" aria-label="Back" style="position: absolute; left: 14px; top: 50px; width: 48px; height: 48px; border-radius: 50%; background: #22060f; display: grid; place-items: center">{icon("back")}</a>
<div style="position: absolute; left: 22px; right: 22px; top: 386px; display: grid; gap: 14px"><div><h1 style="margin: 0; font: 400 42px/1.05 {D3}">Night Ferry</h1><div style="padding-top: 6px; font: 500 16px {B3}; color: #f0cfc4">Series, 2025, 8 of 10 episodes seen</div></div>
<div style="display: flex; align-items: center; justify-content: space-between"><div role="img" aria-label="Rated 9 out of 10" style="display: flex; gap: 14px">{bulbs(10, 9)}</div><span style="font: 400 34px {D3}; color: #ffd58f">9.0</span></div>
<div>{eps}</div></div>
<div style="position: absolute; left: 22px; right: 22px; bottom: 24px"><button style="width: 100%; min-height: 60px; border: 0; border-radius: 30px; background: #d9a35a; color: #22060f; font: 400 21px {D3}">Raise the curtain on 9</button></div>''')

W, H = 390, 844
rows = [("One-sheet", ["Main.dc.html", "OneSheet-Movie.dc.html"]), ("Ticket stubs", ["Ticket-Home.dc.html", "Ticket-Movie.dc.html"]), ("Picture palace", ["Palace-Home.dc.html", "Palace-Movie.dc.html"])]
boards, notes, order = {}, {}, []
for i, (name, files) in enumerate(rows):
    x0 = i * 1100
    notes[f"t{i}"] = {"x": x0, "y": -260, "text": name, "kind": "title1", "maxW": 860}
    for j, f in enumerate(files):
        boards[f] = {"x": x0 + j * (W + 80), "y": 0, "w": W, "h": H, "title": f"{name}: " + ("home" if j == 0 else "title page"), "is_interactive": True}
        order.append(f)
json.dump({"v": 3, "createdOnFiles": {"v": 1, "at": "2026-12-24T14:45:00Z"}, "title": "Movie tracker looks", "launch": {"view": "canvas"}, "pages": [], "boards": boards, "order": order, "notes": notes, "designSystems": []}, open(os.path.join(root, "canvas.json"), "w"), indent=1)
