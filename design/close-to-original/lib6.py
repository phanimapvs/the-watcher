import os, json, math, sys
here = os.path.dirname(os.path.abspath(__file__)); root = os.path.join(here, "canvas6", "project")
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

