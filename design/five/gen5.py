import os, json, math, sys
here = os.path.dirname(os.path.abspath(__file__)); root = os.path.join(here, "canvas", "project")
IMG = {k: f"{{{{IMG:{k}}}}}" for k in "meridian district perigee beacon pines crimson".split()}
local = len(sys.argv) > 1 and sys.argv[1] == "local"
urls = {} if local else json.load(open(os.path.join(here, "urls.json")))
def src(k): return f"../../j/{k}.jpg" if local else urls[k]
def pic(k, st, pos="50% 50%", flt=""): return f'<img src="{src(k)}" alt="" style="display: block; object-fit: cover; object-position: {pos}; {"filter: "+flt+"; " if flt else ""}{st}">'
FULL = "position: absolute; inset: 0; width: 100%; height: 100%"
ICON = {"home":'<path d="M4 11 12 4l8 7v9h-5v-6H9v6H4z"/>',"shelf":'<path d="M5 4h4v16H5zM10 4h4v16h-4zM15.5 5l3.8-1 3 15-3.8 1z"/>',"search":'<circle cx="11" cy="11" r="6.5"/><path d="m16 16 5 5"/>',"you":'<path d="M4 20V10M10 20V4M16 20v-7M22 20H2"/>',"plus":'<path d="M12 5v14M5 12h14"/>',"check":'<path d="m5 12 5 5L20 7"/>',"back":'<path d="m14 5-7 7 7 7"/>',"more":'<path d="M5 12h.01M12 12h.01M19 12h.01"/>',"play":'<path d="M8 5v14l11-7z"/>'}
def icon(n, s=22, w=2): return f'<svg width="{s}" height="{s}" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="{w}" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">{ICON[n]}</svg>'
def nav(names, ink, dim, font, st, on=0): return f'<nav aria-label="Main" style="position: absolute; display: flex; {st}">' + "".join(f'<button style="flex: 1; min-height: 52px; border: 0; padding: 0; background: none; color: {ink if i==on else dim}; font: {font}; display: flex; flex-direction: column; align-items: center; justify-content: center; gap: 5px">{icon(k)}{n}</button>' for i,(k,n) in enumerate(zip(("home","shelf","search","you"), names))) + '</nav>'
def ibtn(n, label, st, href=None): 
    t = f'a href="{href}"' if href else "button"; return f'<{t} aria-label="{label}" style="width: 48px; height: 48px; padding: 0; display: grid; place-items: center; {st}">{icon(n)}</{t.split()[0]}>'
def page(path, title, fonts, fam, bg, ink, body):
    open(os.path.join(root, path), "w", encoding="utf-8", newline="\n").write(f'''<!doctype html>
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
<div style="position: relative; width: 390px; height: 844px; box-sizing: border-box; overflow: hidden; background: {bg}; color: {ink}; font-family: {fam}">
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
''')
def box(st, inner): return f'<div style="position: absolute; {st}">{inner}</div>'
def arc(cx, cy, r, a0, a1):
    p = lambda a: (cx+r*math.sin(math.radians(a)), cy-r*math.cos(math.radians(a))); (x0,y0),(x1,y1) = p(a0),p(a1)
    return f"M{x0:.1f} {y0:.1f}A{r} {r} 0 {int(a1-a0>180)} 1 {x1:.1f} {y1:.1f}"

# 1 ---------------- Obsidian
F, B = "family=Red+Hat+Display:wght@500;600;700;800;900", "'Red Hat Display', sans-serif"
panel = "background: linear-gradient(160deg, #1d1b1c, #0f0e0f); border: 1px solid #353033; border-radius: 26px"
ring = f'''<svg width="132" height="132" viewBox="0 0 132 132" role="img" aria-label="31 of 52 titles this year"><defs><linearGradient id="ob" x1="0" y1="0" x2="1" y2="1"><stop offset="0" stop-color="#ffd9a0"/><stop offset="1" stop-color="#f0622d"/></linearGradient></defs><circle cx="66" cy="66" r="54" fill="none" stroke="#2c2729" stroke-width="13"/><path d="{arc(66,66,54,0,215)}" fill="none" stroke="url(#ob)" stroke-width="13" stroke-linecap="round"/><text x="66" y="71" text-anchor="middle" fill="#fff" font-size="34" font-weight="900" font-family="Red Hat Display">31</text><text x="66" y="90" text-anchor="middle" fill="#cbbfb9" font-size="13" font-weight="600" font-family="Red Hat Display">of 52</text></svg>'''
wk = "".join(f'<div style="flex: 1; display: flex; flex-direction: column; align-items: center; justify-content: flex-end; gap: 7px"><div style="width: 100%; height: {h}px; border-radius: 6px; background: {"linear-gradient(#ffd9a0, #f0622d)" if d=="W" else "#3b3437"}"></div><span style="font: 600 13px {B}; color: #cbbfb9">{d}</span></div>' for d,h in (("M",22),("T",34),("W",74),("T",12),("F",46),("S",60),("S",38)))
page("Main.dc.html","Obsidian home",F,B,"#080708","#ffffff",f'''
<a href="Obsidian-Title.dc.html" aria-label="Open The Long Meridian" style="position: absolute; left: 0; right: 0; top: 0; height: 520px">{pic("meridian",FULL,"50% 40%")}</a>
<div aria-hidden="true" style="position: absolute; left: 0; right: 0; top: 180px; height: 342px; background: linear-gradient(#08070800, #080708 92%); pointer-events: none"></div>
{box("left: 20px; right: 20px; top: 48px; display: flex; justify-content: space-between; align-items: center", f'<span style="font: 800 19px {B}">Tonight</span>'+ibtn("search","Search","border: 0; border-radius: 24px; background: #120e0fcc; color: #fff"))}
{box("left: 24px; right: 24px; top: 316px; display: grid; gap: 14px", f'<h1 style="margin: 0; font: 900 46px/0.98 {B}; letter-spacing: -1.5px">The Long Meridian</h1><div style="display: flex; gap: 10px; align-items: center"><button style="min-height: 52px; padding: 0 26px; border: 0; border-radius: 26px; background: linear-gradient(#ffe1b3, #f58a4b); color: #1d0c05; font: 800 17px {B}">Mark watched</button>{ibtn("plus","Save for later","border: 1px solid #6a5a55; border-radius: 26px; background: #120e0f; color: #fff; width: 52px; height: 52px")}<span style="margin-left: auto; font: 700 16px {B}; color: #ffd9a0">94% you</span></div>')}
{box(f"left: 16px; width: 164px; top: 484px; height: 186px; {panel}; box-sizing: border-box; display: grid; place-items: center", ring+f'<span style="font: 700 14px {B}; margin-top: -14px">Year goal</span>')}
{box(f"left: 190px; right: 16px; top: 484px; height: 186px; {panel}; box-sizing: border-box; padding: 16px; display: flex; flex-direction: column; justify-content: space-between", f'<div style="display: flex; justify-content: space-between; align-items: baseline"><span style="font: 900 23px/1 {B}; white-space: nowrap; letter-spacing: -.5px">11h 20m</span><span style="font: 600 13px {B}; color: #cbbfb9; white-space: nowrap">7 days</span></div><div style="display: flex; gap: 6px">{wk}</div>')}
{box(f"left: 16px; right: 16px; top: 682px; height: 72px; {panel}; box-sizing: border-box; padding: 10px; display: flex; align-items: center; gap: 14px", pic("beacon","width: 50px; height: 50px; border-radius: 16px","50% 30%")+f'<div style="flex: 1; display: grid; gap: 7px"><span style="font: 700 15px {B}">Night Beacon, S1 E9</span><div style="height: 5px; border-radius: 3px; background: #3b3437"><div style="width: 80%; height: 5px; border-radius: 3px; background: linear-gradient(90deg, #ffd9a0, #f0622d)"></div></div></div>'+ibtn("check","Mark episode 9 watched","border: 0; border-radius: 24px; background: #2c2729; color: #ffd9a0"))}
{nav(("Tonight","Library","Search","Stats"),"#ffd9a0","#a99d98",f"600 12px {B}","left: 0; right: 0; bottom: 0; height: 80px; align-items: center")}''')
hist = "".join(f'<div style="flex: 1; height: {h}px; border-radius: 5px 5px 0 0; background: {"linear-gradient(#ffd9a0, #f0622d)" if i==8 else "#3b3437"}"></div>' for i,h in enumerate((6,8,12,18,26,40,58,74,66,34)))
page("Obsidian-Title.dc.html","Obsidian title page",F,B,"#080708","#ffffff",f'''
{box("left: 0; right: 0; top: 0; height: 420px", pic("meridian",FULL,"50% 60%"))}
<div aria-hidden="true" style="position: absolute; left: 0; right: 0; top: 160px; height: 262px; background: linear-gradient(#08070800, #080708)"></div>
{box("left: 16px; right: 16px; top: 46px; display: flex; justify-content: space-between", ibtn("back","Back","border-radius: 24px; background: #120e0fcc","Main.dc.html")+ibtn("more","More","border: 0; border-radius: 24px; background: #120e0fcc; color: #fff"))}
{box("left: 24px; right: 24px; top: 318px", f'<h1 style="margin: 0; font: 900 38px/1 {B}; letter-spacing: -1px">The Long Meridian</h1><div style="padding-top: 8px; font: 600 15px {B}; color: #e6d8d0">2026, 2h 21m, science fiction</div>')}
{box(f"left: 16px; right: 16px; top: 440px; height: 178px; {panel}; box-sizing: border-box; padding: 18px", f'<div style="display: flex; align-items: flex-end; gap: 20px; height: 100%"><div><div style="font: 900 64px/0.9 {B}; letter-spacing: -3px">9.0</div><div style="padding-top: 10px; font: 600 14px {B}; color: #cbbfb9">Your score</div></div><div style="flex: 1"><div style="display: flex; align-items: flex-end; gap: 4px; height: 90px">{hist}</div><div style="padding-top: 8px; font: 600 13px {B}; color: #cbbfb9">How you score everything</div></div></div>')}
{box("left: 24px; right: 24px; top: 640px", f'<p style="margin: 0; font: 500 16px/1.5 {B}; color: #efe6e1">A surveyor walks a line across a desert that keeps moving, toward a ring nobody built.</p>')}
{box("left: 16px; right: 16px; bottom: 28px; display: flex; gap: 10px", f'<button style="flex: 1; min-height: 60px; border: 0; border-radius: 30px; background: linear-gradient(#ffe1b3, #f58a4b); color: #1d0c05; font: 800 18px {B}">Log a rewatch</button><button style="min-height: 60px; padding: 0 22px; border: 1px solid #4a4245; border-radius: 30px; background: #171415; color: #fff; font: 700 16px {B}">Diary note</button>')}''')

# 2 ---------------- Orbit
F, B, D = "family=Michroma&family=Exo+2:wght@500;600;700", "'Exo 2', sans-serif", "Michroma, sans-serif"
order = ["pines","district","perigee","crimson","beacon","meridian"]
tiles = ""
for row in range(-2,3):
    for col in range(-3,4):
        lat, lon = row*21, col*24+(12 if row%2 else 0)
        if abs(lon) > 78: continue
        k = "perigee" if (row,col)==(0,0) else order[(row*2+col+9)%6]; depth = math.cos(math.radians(lat))*math.cos(math.radians(lon)); sel = (row,col)==(0,0)
        tiles += f'<div style="position: absolute; left: 157px; top: 206px; width: 76px; height: 104px; border-radius: 8px; overflow: hidden; transform: rotateX({-lat}deg) rotateY({lon}deg) translateZ(262px); opacity: {1 if sel else round(max(.25,depth**2.2*.92),2)}; {"outline: 2px solid #fff; box-shadow: 0 0 44px #7fa8ff" if sel else ""}">{pic(k,"width: 100%; height: 100%")}</div>'
space = '<div aria-hidden="true" style="position: absolute; inset: 0; background: radial-gradient(420px 380px at 50% 38%, #2a3f9a, #0b1238 58%, #04061a)"></div>'
page("Orbit-Home.dc.html","Orbit home",F,B,"#04061a","#f2f5ff",f'''{space}
{box("left: 20px; right: 20px; top: 48px; display: flex; justify-content: space-between; align-items: center", f'<h1 style="margin: 0; font: 400 19px {D}">My universe</h1>'+ibtn("search","Search","border: 1px solid #5a70c8; border-radius: 24px; background: #0b1238; color: #f2f5ff"))}
<div style="position: absolute; left: 0; top: 74px; width: 390px; height: 516px; perspective: 780px"><div style="position: absolute; inset: 0; transform-style: preserve-3d; transform: translateZ(-150px) rotateX(-4deg)">{tiles}</div></div>
<div aria-hidden="true" style="position: absolute; left: 25px; top: 512px; width: 340px; height: 64px; border: 1px solid #6f8bf0; border-radius: 50%"></div>
<a href="Orbit-Title.dc.html" style="position: absolute; left: 20px; right: 20px; top: 592px; text-align: center; display: grid; gap: 8px"><span style="font: 400 30px/1.1 {D}">Perigee</span><span style="font: 600 16px {B}; color: #c9d3ff">2025, 1h 58m, waiting 12 days</span></a>
{box("left: 20px; right: 20px; top: 672px; display: flex; gap: 8px", "".join(f'<button style="flex: 1; min-height: 48px; border-radius: 24px; border: 1px solid #5a70c8; background: {a}; color: {c}; font: 700 15px {B}">{t}</button>' for t,a,c in (("Seen 148","#0b1238","#f2f5ff"),("Next 23","#f2f5ff","#0b1238"),("New 9","#0b1238","#f2f5ff"))))}
{nav(("Universe","Lists","Search","Stats"),"#ffffff","#a3b1ea",f"600 12px {B}","left: 0; right: 0; bottom: 10px; height: 72px; align-items: center")}''')
orb = ""
for a, k, s in ((-62,"pines",64),(-22,"beacon",74),(24,"district",74),(64,"crimson",64)):
    x, y = 195+172*math.sin(math.radians(a)), 640+76*math.cos(math.radians(a)); orb += f'<div style="position: absolute; left: {x-s/2:.0f}px; top: {y-s/2:.0f}px; width: {s}px; height: {s}px; border-radius: 50%; overflow: hidden; border: 2px solid #8fa6ff">{pic(k,"width: 100%; height: 100%","50% 35%")}</div>'
page("Orbit-Title.dc.html","Orbit title page",F,B,"#04061a","#f2f5ff",f'''{space}
{box("left: -40px; right: -40px; top: -60px; height: 540px; border-radius: 0 0 50% 50% / 0 0 34% 34%; overflow: hidden; box-shadow: 0 0 70px #4f6fe8", pic("perigee",FULL,"60% 100%"))}
{box("left: 16px; right: 16px; top: 46px; display: flex; justify-content: space-between", ibtn("back","Back","border-radius: 24px; background: #04061acc","Orbit-Home.dc.html")+ibtn("plus","Save","border: 0; border-radius: 24px; background: #04061acc; color: #fff"))}
{box("left: 24px; right: 24px; top: 366px; text-align: center", f'<h1 style="margin: 0; font: 400 40px/1.1 {D}; text-shadow: 0 2px 20px #04061a">Perigee</h1>')}
{box("left: 28px; right: 28px; top: 496px; text-align: center", f'<p style="margin: 0; font: 500 16px/1.45 {B}">One pilot, one failing engine, and a planet that is getting closer.</p>')}
<div aria-hidden="true" style="position: absolute; left: 23px; top: 564px; width: 344px; height: 152px; border: 1px solid #6f8bf0; border-radius: 50%; clip-path: inset(34% 0 0 0)"></div>
{box("left: 0; right: 0; top: 592px; text-align: center", f'<span style="font: 700 16px {B}">In the same orbit</span>')}{orb}
{box("left: 20px; right: 20px; bottom: 28px", f'<button style="width: 100%; min-height: 60px; border: 0; border-radius: 30px; background: #f2f5ff; color: #0b1238; font: 400 15px {D}">Bring it into orbit</button>')}''')

# 3 ---------------- Command deck
F, B, D = "family=Chakra+Petch:wght@500;600;700", "'Chakra Petch', sans-serif", "'Chakra Petch', sans-serif"
C, R, G = "#7fe9ff", "#ff5148", "#05090d"
cut = lambda n: f"clip-path: polygon({n}px 0, 100% 0, 100% calc(100% - {n}px), calc(100% - {n}px) 100%, 0 100%, 0 {n}px)"
corner = lambda c: f'<svg width="100%" height="100%" viewBox="0 0 350 286" preserveAspectRatio="none" aria-hidden="true" style="position: absolute; inset: 0"><path d="M2 40V16L16 2h50M284 2h64v40M348 246v24l-14 14h-50M66 284H2v-40" fill="none" stroke="{c}" stroke-width="3"/><path d="M175 118v18M175 158v18M146 147h18M186 147h18" stroke="{c}" stroke-width="1.5"/><circle cx="175" cy="147" r="38" fill="none" stroke="{c}" stroke-width="1.5" stroke-dasharray="40 20"/></svg>'
blips = "".join(f'<circle cx="{84+r*math.sin(math.radians(a)):.0f}" cy="{84-r*math.cos(math.radians(a)):.0f}" r="{s}" fill="{c}"/>' for a,r,s,c in ((40,26,6,R),(110,48,4.5,C),(200,60,4.5,C),(300,42,4.5,C),(335,70,4,C)))
radar = f'<svg width="168" height="168" viewBox="0 0 168 168" role="img" aria-label="Five releases coming, the nearest tonight"><path d="M84 84 {84+76*math.sin(.35):.1f} {84-76*math.cos(.35):.1f}A76 76 0 0 1 {84+76*math.sin(1.35):.1f} {84-76*math.cos(1.35):.1f}Z" fill="#7fe9ff" opacity=".22"/><g fill="none" stroke="#37707e"><circle cx="84" cy="84" r="26"/><circle cx="84" cy="84" r="52"/><circle cx="84" cy="84" r="78"/><path d="M84 6v156M6 84h156"/></g>{blips}</svg>'
page("Deck-Home.dc.html","Command deck home",F,B,G,"#e8fbff",f'''
<div aria-hidden="true" style="position: absolute; inset: 0; background: repeating-linear-gradient(0deg, #0b151b 0 1px, {G} 1px 26px)"></div>
{box("left: 20px; right: 20px; top: 48px; display: flex; justify-content: space-between; align-items: center", f'<h1 style="margin: 0; font: 700 25px {D}">Next target</h1><span style="font: 600 15px {B}; color: {R}">Episode 4 airs tonight</span>')}
<a href="Deck-Title.dc.html" aria-label="Open Rain District" style="position: absolute; left: 20px; right: 20px; top: 100px; height: 286px"><div style="position: absolute; inset: 8px; overflow: hidden; {cut(14)}">{pic("district",FULL,"50% 62%")}</div>{corner(C)}</a>
{box("left: 20px; right: 20px; top: 400px; display: flex; justify-content: space-between; align-items: flex-end", f'<div><div style="font: 700 36px/1 {D}">Rain District</div><div style="padding-top: 7px; font: 500 16px {B}; color: #b9dbe3">Season 2, episode 3, 51 min</div></div><div style="text-align: right"><div style="font: 700 36px/1 {D}; color: {C}">92</div><div style="padding-top: 7px; font: 500 14px {B}; color: #b9dbe3">match</div></div>')}
{box("left: 20px; right: 20px; top: 480px", f'<button style="width: 100%; min-height: 56px; border: 0; background: {C}; color: {G}; font: 700 19px {D}; {cut(12)}">Confirm watched</button>')}
{box("left: 20px; top: 556px; width: 168px", radar)}
{box("left: 206px; right: 20px; top: 556px; height: 168px; display: flex; flex-direction: column; justify-content: space-between", f'<span style="font: 700 17px {D}">On the radar</span>'+"".join(f'<div style="border-top: 1px solid #37707e; padding-top: 7px"><div style="font: 600 15px {B}">{t}</div><div style="font: 500 14px {B}; color: {c}">{d}</div></div>' for t,d,c in (("Rain District","Tonight",R),("Night Beacon","In 2 days",C),("Perigee II","In 3 weeks",C))))}
{nav(("Deck","Archive","Scan","Stats"),C,"#9dbac2",f"600 13px {B}","left: 0; right: 0; bottom: 0; height: 80px; align-items: center; background: #0a141a; border-top: 1px solid #37707e")}''')
heat = "".join(f'<div style="height: 30px; background: {c}; display: grid; place-items: center; font: 700 14px {B}; color: {G if v>=7 else "#e8fbff"}">{v if v else "·"}</div>' for v in (7,8,8,9,7,8,9,10,9,8,9,0,0,0,0,0) for c in ({0:"#12242c",7:"#4aa7b8",8:"#7fd0de",9:"#b6f1fc",10:"#ffffff"}[v],))
page("Deck-Title.dc.html","Command deck title page",F,B,G,"#e8fbff",f'''
{box("left: 0; right: 0; top: 0; height: 380px", pic("district",FULL,"50% 70%"))}<div aria-hidden="true" style="position: absolute; left: 0; right: 0; top: 190px; height: 191px; background: linear-gradient(#05090d00, {G})"></div>
{box("left: 16px; right: 16px; top: 46px; display: flex; justify-content: space-between", ibtn("back","Back",f"background: {G}; border: 1px solid {C}; box-sizing: border-box; color: {C}","Deck-Home.dc.html")+ibtn("more","More",f"background: {G}; border: 1px solid {C}; color: {C}"))}
{box("left: 20px; right: 20px; top: 296px", f'<h1 style="margin: 0; font: 700 46px/0.95 {D}">Rain District</h1><div style="padding-top: 9px; font: 500 16px {B}; color: #cfeaf1">Series, 2 seasons, 11 of 16 episodes seen</div>')}
{box("left: 20px; right: 20px; top: 396px; display: grid; grid-template-columns: repeat(3, minmax(0, 1fr)); gap: 1px; background: #37707e", "".join(f'<div style="background: #0a141a; padding: 12px"><div style="font: 700 25px/1 {D}; white-space: nowrap; color: {c}">{a}</div><div style="padding-top: 6px; font: 500 14px {B}; color: #b9dbe3">{b}</div></div>' for a,b,c in (("8.4","your average",C),("9h 21m","time in",C),("4h 15m","still to go",R))))}
{box("left: 20px; right: 20px; top: 498px; display: grid; gap: 10px", f'<div style="display: flex; justify-content: space-between"><span style="font: 700 17px {D}">Episode signal</span><span style="font: 500 14px {B}; color: #b9dbe3">your score each week</span></div><div style="display: grid; grid-template-columns: repeat(8, minmax(0, 1fr)); gap: 4px">{heat}</div>')}
{box(f"left: 20px; right: 20px; top: 622px; border: 1px solid {R}; padding: 14px 16px; box-sizing: border-box; display: flex; align-items: center; gap: 14px", f'<div style="flex: 1"><div style="font: 700 17px {D}">Episode 4: Low Voltage</div><div style="padding-top: 4px; font: 500 15px {B}; color: #ffb3ae">Airs tonight, 21:00</div></div><button style="min-height: 44px; padding: 0 16px; border: 0; background: {R}; color: #160302; font: 700 15px {D}">Remind me</button>')}
{box("left: 20px; right: 20px; bottom: 28px", f'<button style="width: 100%; min-height: 60px; border: 0; background: {C}; color: {G}; font: 700 19px {D}; {cut(12)}">Catch up from episode 3</button>')}''')

# 4 ---------------- Noir
F, B, D = "family=Bodoni+Moda:ital,opsz,wght@0,6..96,500;0,6..96,800;1,6..96,500;1,6..96,700&family=Hanken+Grotesk:wght@500;600;700", "'Hanken Grotesk', sans-serif", "'Bodoni Moda', serif"
BW, RED = "grayscale(1) contrast(1.45) brightness(1.02)", "#e0162b"
page("Noir-Home.dc.html","Noir home",F,B,"#0a0a0a","#ffffff",f'''
<a href="Noir-Title.dc.html" aria-label="Open Hollow Pines" style="position: absolute; left: 58px; right: 0; top: 0; height: 590px">{pic("pines",FULL,"50% 60%",BW)}</a>
<div aria-hidden="true" style="position: absolute; left: 58px; right: 0; top: 330px; height: 262px; background: linear-gradient(#0a0a0a00, #0a0a0a); pointer-events: none"></div>
<div aria-hidden="true" style="position: absolute; left: 0; top: 0; width: 58px; height: 590px; background: #0a0a0a"></div>
{box("left: 17px; top: 60px; writing-mode: vertical-rl; transform: rotate(180deg); height: 480px; display: flex; justify-content: flex-end; gap: 34px; white-space: nowrap", f'<span style="font: 600 15px {B}; color: #b9b9b9">Diary</span><span style="font: 600 15px {B}; color: #b9b9b9">Coming soon</span><span style="font: 700 15px {B}; color: #fff; border-left: 4px solid {RED}; padding-left: 6px">Tonight</span>')}
{box("right: 16px; top: 48px", ibtn("search","Search","border: 0; background: #0a0a0a; color: #fff"))}
<h1 style="position: absolute; left: 18px; top: 408px; margin: 0; font: italic 500 92px/0.8 {D}; letter-spacing: -4px">Hollow<br><span style="padding-left: 72px">Pines</span></h1>
{box("left: 18px; right: 20px; top: 590px; display: flex; align-items: center; gap: 18px", f'<button style="min-height: 56px; padding: 0 28px; border: 0; background: {RED}; color: #fff; font: 700 17px {B}">Seen it</button><button style="min-height: 56px; padding: 0; border: 0; background: none; color: #fff; font: 600 17px {B}; text-decoration: underline; text-underline-offset: 6px">Keep for later</button><span style="margin-left: auto; font: 500 17px {B}; color: #cfcfcf">1h 49m</span>')}
{box("left: 18px; right: 0; top: 668px; display: flex; gap: 6px; overflow: hidden", "".join(f'<div style="flex: none; width: {w}px; height: 92px; overflow: hidden">{pic(k,"width: 100%; height: 100%","50% 45%",BW)}</div>' for k,w in (("crimson",62),("beacon",128),("meridian",62),("district",128))))}
{nav(("Tonight","Shelf","Search","You"),"#ffffff","#a8a8a8",f"600 12px {B}","left: 0; right: 0; bottom: 0; height: 76px; align-items: center")}''')
page("Noir-Title.dc.html","Noir title page",F,B,"#0a0a0a","#ffffff",f'''
{box("left: 0; right: 0; top: 0; height: 462px", pic("pines",FULL,"50% 78%",BW))}
{box("left: 12px; right: 12px; top: 46px; display: flex; justify-content: space-between", ibtn("back","Back","background: #0a0a0a","Noir-Home.dc.html")+ibtn("more","More","border: 0; background: #0a0a0a; color: #fff"))}
{box(f"left: 0; width: 262px; top: 372px; height: 178px; background: {RED}; box-sizing: border-box; padding: 18px 22px", f'<h1 style="margin: 0; font: italic 500 62px/0.86 {D}; letter-spacing: -2px">Hollow Pines</h1><div style="padding-top: 14px; font: 600 15px {B}">2024, 1h 49m, mystery</div>')}
{box("right: 22px; top: 470px; text-align: right", f'<div style="font: 500 82px/0.9 {D}; letter-spacing: -4px">8.5</div>')}
{box("left: 22px; right: 22px; top: 574px; display: grid; gap: 16px", f'<p style="margin: 0; font: italic 500 23px/1.3 {D}">She followed the red coat for three winters before it turned around.</p><div style="display: flex; justify-content: space-between; border-top: 1px solid #5c5c5c; padding-top: 14px; font: 600 15px {B}"><span>Seen 14 November</span><span style="color: #cfcfcf">Alone, at home</span></div>')}
{box("left: 22px; right: 22px; bottom: 28px; display: flex; gap: 10px", f'<button style="flex: 1; min-height: 58px; border: 0; background: #fff; color: #0a0a0a; font: 700 17px {B}">Watch again</button><button style="flex: 1; min-height: 58px; border: 1px solid #fff; background: none; color: #fff; font: 700 17px {B}">Edit my note</button>')}''')

# 5 ---------------- Manga
F, B, D = "family=Bangers&family=Dela+Gothic+One&family=M+PLUS+Rounded+1c:wght@700;800", "'M PLUS Rounded 1c', sans-serif", "'Dela Gothic One', sans-serif"
INK, YEL, RD = "#0c0a0d", "#ffe100", "#f0142f"
dots = lambda c, s=6: f'<div aria-hidden="true" style="position: absolute; inset: 0; background: radial-gradient(circle, {c} 1.5px, transparent 1.9px) 0 0 / {s}px {s}px; pointer-events: none"></div>'
speed = lambda c: '<svg viewBox="0 0 400 400" preserveAspectRatio="none" aria-hidden="true" style="position: absolute; inset: 0; width: 100%; height: 100%">' + "".join(f'<path d="M{200+330*math.cos(a):.0f} {200+330*math.sin(a):.0f}L{200+(118+(i*37)%50)*math.cos(a+.012):.0f} {200+(118+(i*37)%50)*math.sin(a+.012):.0f}L{200+330*math.cos(a+.05):.0f} {200+330*math.sin(a+.05):.0f}Z" fill="{c}"/>' for i in range(52) for a in (i*math.tau/52,)) + '</svg>'
MG = "grayscale(1) contrast(2.1) brightness(1.15)"
page("Manga-Home.dc.html","Manga home",F,B,INK,"#ffffff",f'''
<a href="Manga-Title.dc.html" aria-label="Open Crimson Field" style="position: absolute; left: 0; right: 0; top: 0; height: 474px; clip-path: polygon(0 0, 100% 0, 100% 84%, 0 100%); background: {RD}">{pic("crimson",FULL,"50% 80%","contrast(1.35) saturate(1.25) brightness(1.15)")}{speed("#0c0a0d")}{dots("#0c0a0d55")}</a>
{box(f"left: 14px; top: 48px; background: {YEL}; color: {INK}; padding: 9px 16px; transform: rotate(-3deg); border: 3px solid {INK}", f'<span style="font: 400 20px/1 {D}">Episode 9 is out!</span>')}
<h1 style="position: absolute; left: 16px; top: 286px; margin: 0; font: 400 58px/0.98 {D}; color: #fff; transform: rotate(-5deg); -webkit-text-stroke: 10px {INK}; paint-order: stroke fill">Crimson<br>Field</h1>
{box("left: 16px; right: 16px; top: 482px; display: flex; gap: 10px; justify-content: flex-end", f'<button style="min-height: 58px; padding: 0 26px; border: 3px solid #fff; background: {RD}; color: #fff; font: 400 21px {D}; transform: skewX(-8deg)">Done! Next</button>')}
<div style="position: absolute; left: 0; top: 520px; width: 204px; height: 232px; clip-path: polygon(0 12%, 100% 26%, 88% 100%, 0 100%); background: #fff">{pic("district",FULL,"50% 60%",MG)}{dots("#0c0a0d66",5)}</div>
<div style="position: absolute; right: 0; top: 556px; width: 190px; height: 196px; clip-path: polygon(13% 8%, 100% 0, 100% 100%, 0 100%); background: {YEL}; color: {INK}"><div style="position: absolute; left: 34px; top: 34px; right: 12px"><div style="font: 400 56px/1 {D}">31</div><div style="padding-top: 6px; font: 800 15px/1.3 {B}">episodes this month. Your best yet!</div></div></div>
{box(f"left: 14px; top: 694px; background: #fff; color: {INK}; border: 3px solid {INK}; border-radius: 22px; padding: 8px 14px", f'<span style="font: 800 15px {B}">Rain District, 2 left</span>')}
{nav(("Now","Shelf","Search","Power"),YEL,"#ffffff",f"800 12px {B}",f"left: 0; right: 0; bottom: 0; height: 84px; align-items: center; background: {INK}")}''')
chap = "".join(f'<div style="display: flex; align-items: center; gap: 14px; min-height: 58px; padding: 0 14px; background: {bg}; color: {c}; border: 3px solid {INK}"><span style="font: 400 26px {D}; width: 38px">{n}</span><span style="flex: 1; font: 800 16px {B}">{t}</span>{icon("check" if s else "play",24,3)}</div>' for n,t,s,bg,c in ((7,"The Borrowed Blade",1,"#fff",INK),(8,"Grass Remembers",1,"#fff",INK),(9,"Red Moon Oath",0,YEL,INK)))
page("Manga-Title.dc.html","Manga title page",F,B,"#ffffff",INK,f'''
{dots("#0c0a0d22",7)}
<div style="position: absolute; left: 0; right: 0; top: 0; height: 392px; clip-path: polygon(0 0, 100% 0, 100% 100%, 0 86%); background: {INK}"><div style="position: absolute; inset: 0 0 8px; clip-path: polygon(0 0, 100% 0, 100% 100%, 0 86%)">{pic("crimson",FULL,"50% 92%","contrast(1.35) saturate(1.25) brightness(1.15)")}{dots("#0c0a0d44")}</div></div>
{box("left: 12px; right: 12px; top: 46px; display: flex; justify-content: space-between", ibtn("back","Back",f"background: #fff; border: 3px solid {INK}; box-sizing: border-box; color: {INK}","Manga-Home.dc.html")+ibtn("plus","Save",f"background: {YEL}; border: 3px solid {INK}; color: {INK}"))}
<h1 style="position: absolute; left: 16px; top: 322px; margin: 0; font: 400 50px/1 {D}; color: #fff; transform: rotate(4deg); -webkit-text-stroke: 10px {INK}; paint-order: stroke fill">Crimson<br>Field</h1>
{box(f"right: 16px; top: 412px; width: 104px; height: 104px; background: {RD}; color: #fff; display: grid; place-items: center; clip-path: polygon(50% 0, 61% 14%, 78% 6%, 80% 24%, 98% 28%, 88% 44%, 100% 58%, 84% 66%, 86% 86%, 67% 82%, 56% 100%, 43% 85%, 25% 95%, 23% 76%, 4% 72%, 13% 55%, 0 42%, 17% 33%, 14% 13%, 34% 17%)", f'<span style="font: 400 32px {D}">9.5</span>')}
{box("left: 16px; width: 236px; top: 454px", f'<p style="margin: 0; font: 800 16px/1.4 {B}">One sword, one promise, and a moon that will not set.</p>')}
{box("left: 16px; right: 16px; top: 536px; display: grid; gap: 8px", chap)}
{box("left: 16px; right: 16px; bottom: 24px", f'<button style="width: 100%; min-height: 62px; border: 3px solid {INK}; background: {RD}; color: #fff; font: 400 22px {D}; box-shadow: 6px 6px 0 {INK}">Finish episode 9!</button>')}''')

rows = [("Obsidian",["Main","Obsidian-Title"]),("Orbit",["Orbit-Home","Orbit-Title"]),("Command deck",["Deck-Home","Deck-Title"]),("Noir",["Noir-Home","Noir-Title"]),("Manga",["Manga-Home","Manga-Title"])]
boards, notes, od = {}, {}, []
for i,(n,fs) in enumerate(rows):
    notes[f"n{i}"] = {"x": i*1060, "y": -260, "text": f"{i+1}. {n}", "kind": "title1", "maxW": 860, "page": "five"}
    for j,f in enumerate(fs): boards[f+".dc.html"] = {"x": i*1060+j*470, "y": 0, "w": 390, "h": 844, "title": f"{n}: "+("home" if j==0 else "title page"), "is_interactive": True, "page": "five"}; od.append(f+".dc.html")
json.dump({"v":3,"createdOnFiles":{"v":1,"at":"2026-12-24T15:10:00Z"},"title":"Five movie tracker designs","launch":{"view":"canvas"},"pages":[{"id":"five","name":"Five designs"}],"boards":boards,"order":od,"notes":notes,"designSystems":[]}, open(os.path.join(root,"canvas.json"),"w"), indent=1)
