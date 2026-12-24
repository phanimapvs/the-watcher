exec(open("gen8.py", encoding="utf-8").read())
# Final: Time is the base; You, Series, Search and "Also on the go" come from Rings
go = f'<div style="position: absolute; left: 12px; right: 12px; top: 624px; display: flex; justify-content: space-between">{mini("Old Harvest",10,8,"2 left")}{mini("Iron Moon",12,8,"4 left")}{mini("Low Tide",6,1,"5 left")}{mini("Outer Nine",8,5,"3 left")}</div>'
sfit = lambda *a: fit(*a).replace("height: 138px", "height: 120px")
ask = f'''<div style="position: absolute; left: 20px; right: 20px; top: 88px; display: flex; align-items: flex-end; justify-content: space-between"><div><h2 style="margin: 0; font: 700 17px {B}; color: #dbe6e3">How long have you got?</h2><div style="padding-top: 6px; font: 800 58px/1 {B}; letter-spacing: -2px">1h 20m</div></div><span style="padding-bottom: 8px; font: 700 15px {B}; color: {A}">12 titles fit</span></div>
<svg width="354" height="62" viewBox="0 0 354 62" role="slider" aria-label="Free time" aria-valuemin="0" aria-valuemax="180" aria-valuenow="80" aria-valuetext="1 hour 20 minutes" style="position: absolute; left: 20px; top: 180px; overflow: visible"><g transform="translate(0,8)">{ruler}</g><rect x="152" y="0" width="20" height="62" rx="10" fill="#fff" stroke="{A}" stroke-width="5"/></svg>
<div aria-hidden="true" style="position: absolute; left: 20px; right: 16px; top: 250px; height: 18px; font: 600 13px {B}; color: {DIM}"><span style="position: absolute; left: 50px">30m</span><span style="position: absolute; left: 114px">1h</span><span style="position: absolute; left: 232px">2h</span><span style="position: absolute; right: 0">3h</span></div>'''
fits = f'''<div style="position: absolute; left: 14px; right: 14px; top: 282px; height: 162px; border-radius: 30px; overflow: hidden; border: 1px solid #2d5a50"><a href="Final-Series.dc.html" aria-label="Open Rain District" style="position: absolute; inset: 0">{art("Rain District",FULL)}</a><div aria-hidden="true" style="position: absolute; inset: 0; pointer-events: none; background: linear-gradient(#04070600 10%, #040706f0 80%)"></div><div style="position: absolute; left: 18px; right: 14px; bottom: 14px; display: flex; align-items: flex-end; gap: 12px; pointer-events: none"><div style="flex: 1"><div style="font: 700 14px {B}; color: {A}">Your next episode, ends 21:51</div><div style="padding-top: 4px; font: 800 26px/1.05 {B}">Rain District</div><div style="padding-top: 5px; font: 600 14px {B}; color: #d5e4e0">S2 E3, 51 min</div></div>{tick("Mark episode 3 watched",52)}</div></div>
<div style="position: absolute; left: 14px; right: 14px; top: 454px; display: flex; gap: 10px">{sfit("Night Beacon","2 episodes, 1h 16m","Ends 22:16")}{sfit("Last Lamp","Film, 1h 18m","Ends 22:18")}</div>
{head("Also on the go",590)}{go}'''
more = f'''<a href="Final-Week.dc.html" aria-label="Open your week" style="position: absolute; left: 14px; right: 14px; top: 764px; display: block"><span style="display: flex; justify-content: space-between; padding: 0 6px 10px; font: 800 20px {B}">Your week<span style="font: 700 14px {B}; color: {A}">Open</span></span><span style="display: flex; gap: 6px">{strip}</span></a>
{head("Because you liked Hollow Pines",900)}<div style="position: absolute; left: 14px; right: 0; top: 936px; display: flex; gap: 10px; overflow: hidden">{rowp}</div>'''
scr("Final-Home.dc.html","Home",f'''{bar3("All")}{ask}{fits}{dock(0)}''')
scr("Final-Home2.dc.html","Home, scrolled down",f'''<div style="position: absolute; left: 0; right: 0; top: -372px; height: 1216px">{fits}{more}</div><div aria-hidden="true" style="position: absolute; left: 0; right: 0; top: 0; height: 96px; background: linear-gradient({BG} 74%, #04070600); z-index: 4"></div>{bar3("All")}{dock(0)}''')
SRC = {"Week":"Time","ToWatch":"Time","Search":"Ring","Watched":"Time","Series":"Ring","Film":"Time","Score":"Time","You":"Ring","Settings":"Time"}
for k, S in SRC.items(): open(fp("Final-"+k),"w",encoding="utf-8",newline="\n").write(open(fp(f"{S}-{k}"),encoding="utf-8").read())
FL = ["Home","Home2","Week","ToWatch","Search","Watched","Series","Film","Score","You","Settings"]
for k in FL:
    t = open(fp("Final-"+k),encoding="utf-8").read(); t = re.sub(r'href="(?:Time|Ring)-', 'href="Final-', t)
    for a in ("Main","ToWatch","Search","Watched","You","Settings"): t = t.replace(f'href="{a}.dc.html"', f'href="Final-{"Home" if a=="Main" else a}.dc.html"')
    for h in re.findall(r'href="([^"]+)\.dc\.html"', t): assert h.startswith("Final-") and os.path.exists(fp(h)), (k,h)
    open(fp("Final-"+k),"w",encoding="utf-8",newline="\n").write(t)
TINTS += ["#3f5953","#33433f","#2c3b37"]
fh = open(fp("Final-Home"),encoding="utf-8").read()
for n, acc in THEMES[1:]: open(fp("Theme-"+n),"w",encoding="utf-8",newline="\n").write(re.sub(r' href="[^"]*\.dc\.html"',"",retheme(fh,acc)).replace("<title>Home</title>",f"<title>Home in {n}</title>"))
cv = json.load(open(os.path.join(root,"canvas.json"))); NM["Home2"] = "Home, scrolled down"
bd = {f"Final-{k}.dc.html": {"x": i%6*470, "y": i//6*964, "w": 390, "h": 844, "title": NM[k], "is_interactive": True, "page": "final"} for i,k in enumerate(FL)}
for i,(n,_) in enumerate(THEMES[1:]): cv["boards"].pop(f"Theme-{n}.dc.html"); bd[f"Theme-{n}.dc.html"] = {"x": i*470, "y": 0, "w": 390, "h": 844, "title": f"Home in {n}", "is_interactive": True, "page": "themes"}
cv.update(boards={**bd, **cv["boards"]}, notes={}, pages=[{"id":"final","name":"Merged design"},{"id":"themes","name":"Colour themes"},{"id":"time","name":"Time"},{"id":"ring","name":"Rings"},{"id":"earlier","name":"First look"}])
cv["order"] = ["Main.dc.html"]+[k for k in cv["boards"] if k!="Main.dc.html"]
json.dump(cv, open(os.path.join(root,"canvas.json"),"w"), indent=1)
