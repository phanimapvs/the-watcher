"""Five app icons for The Watcher, each drawn at a moment t (0 to 1) of its own startup animation."""
import math, os, subprocess, base64, io
from PIL import Image
A, MID, DEEP, BG = "#3ddcbf", "#23907c", "#12362f", "#040706"
CH = "C:/Program Files/Google/Chrome/Application/chrome.exe"; here = os.path.dirname(os.path.abspath(__file__)).replace("\\", "/")
part = lambda t, a, b: max(0, min(1, (t-a)/(b-a)))
out = lambda x: 1-(1-x)**3
def pop(x): return 0 if x<=0 else 1+2.2*(x-1)**3+1.2*(x-1)**2  # a small overshoot
at = lambda a, r, c=50: (c+r*math.sin(math.radians(a)), c-r*math.cos(math.radians(a)))
def arc(a0, a1, r, w, c, cap="round"):
    if a1-a0 < .5: return ""
    a1 = min(a1, a0+359.9); (x0,y0),(x1,y1) = at(a0,r),at(a1,r)
    return f'<path d="M{x0:.2f} {y0:.2f}A{r} {r} 0 {int(a1-a0>180)} 1 {x1:.2f} {y1:.2f}" fill="none" stroke="{c}" stroke-width="{w}" stroke-linecap="{cap}"/>'
def tri(s, c="#fff", x=51.5, k=1): return f'<g transform="translate({x} 50) scale({s*k:.3f})"><path d="M-7 -10.500 L10 0 L-7 10.500Z" fill="{c}" stroke="{c}" stroke-width="4" stroke-linejoin="round"/></g>' if s>0 else ""
def eye(t):  # a lid opens, then the play mark looks out
    h = 2+41*out(part(t,.1,.7)); lid = f"M13 50Q50 {50-h:.1f} 87 50Q50 {50+h:.1f} 13 50Z"
    return f'<clipPath id="ID"><path d="{lid}"/></clipPath><g clip-path="url(#ID)"><circle cx="50" cy="50" r="19" fill="{DEEP}"/><circle cx="50" cy="50" r="19" fill="{A}" opacity="{part(t,.3,.7):.2f}"/>{tri(pop(part(t,.5,1)),"#04211b",51,.78)}</g><path d="{lid}" fill="none" stroke="{A}" stroke-width="6.500" stroke-linejoin="round"/>'
def ring(t):  # episodes light up one by one
    n, step = 8, 45; s = "".join(arc(i*step+12, (i+1)*step-12, 32, 8.5, A if i<6 and t>.08+i*.085 else "#29413b") for i in range(n))
    return s+tri(pop(part(t,.55,1)))
def time(t):  # a clock sweeps out the time you have
    a = 125*out(part(t,.1,.85)); (x,y) = at(a,30); x2,y2 = at(a,29)
    return f'<circle cx="50" cy="50" r="33" fill="none" stroke="{MID}" stroke-width="6"/>'+(f'<path d="M50 50L50 20A30 30 0 0 1 {x:.2f} {y:.2f}Z" fill="{A}"/>' if a>.5 else "")+f'<path d="M50 21V50L{at(a,21)[0]:.2f} {at(a,21)[1]:.2f}" fill="none" stroke="#fff" stroke-width="7" stroke-linecap="round" stroke-linejoin="round"/>'
def dub(t):  # a W drawn in one stroke, with an eye over it
    L = 134; d = L*(1-out(part(t,.05,.75))); s = pop(part(t,.65,1))
    return f'<path d="M19 38L34 72L50 46L66 72L81 38" fill="none" stroke="#fff" stroke-width="10" stroke-linecap="round" stroke-linejoin="round" pathLength="{L}" stroke-dasharray="{L} {L+20}" stroke-dashoffset="{d:.2f}" {"opacity=\'0\'" if d>L-1 else ""}/>'+(f'<circle cx="50" cy="24" r="{7.5*s:.2f}" fill="{A}"/>' if s>0 else "")
def lens(t):  # a camera iris opens onto the light
    o = out(part(t,.08,.95)); r = 2+15*o; turn = -70*(1-o); s = ""
    V = [at(60*i+turn, r) for i in range(6)]
    for i in range(6):
        (x,y),(u,v) = V[i], V[(i+1)%6]; l = math.hypot(u-x,v-y); s += f'<path d="M{x:.2f} {y:.2f}L{x+(u-x)/l*60:.2f} {y+(v-y)/l*60:.2f}" stroke="{BG}" stroke-width="3.200"/>'
    return f'<clipPath id="ID"><circle cx="50" cy="50" r="36"/></clipPath><g clip-path="url(#ID)"><circle cx="50" cy="50" r="36" fill="{MID}"/><path d="M{" L".join(f"{x:.2f} {y:.2f}" for x,y in V)}Z" fill="#d9fff6"/>{s}</g><circle cx="50" cy="50" r="36" fill="none" stroke="{A}" stroke-width="4"/>'
def now(t): return f'<circle cx="50" cy="50" r="29" fill="none" stroke="#2c3b37" stroke-width="8.300"/>'+arc(0,287,29,8.3,A)+tri(1,"#fff",51.5,.85)
OPT = [("1. Open eye",eye),("2. Episode ring",ring),("3. Time left",time),("4. Letter W",dub),("5. Lens",lens)]
n = 0
def svg(f, t, s, plate=True, mono=None):
    global n; n += 1; body = f(t).replace("ID", f"c{n}")
    back = f'<defs><radialGradient id="g{n}" cx=".3" cy=".2" r="1"><stop stop-color="#0f3a31"/><stop offset="1" stop-color="{BG}"/></radialGradient></defs><rect width="100" height="100" fill="url(#g{n})"/>' if plate else ""
    return f'<svg width="{s}" height="{s}" viewBox="0 0 100 100" style="display: block; {"border-radius: 27%" if plate else ""}">{back}<g transform="translate(50 50) scale({.84 if plate else 1}) translate(-50 -50)">{body}</g></svg>'
def render(html, w, h, to, k=1):
    p = here+"/_tmp.html"; open(p,"w",encoding="utf-8").write(f'<!doctype html><meta charset="utf-8"><link rel="stylesheet" href="https://fonts.googleapis.com/css2?family=Figtree:wght@500;600;700;800&display=swap"><style>body{{margin:0;background:#1b1f1e;color:#fff;font-family:Figtree}}*{{box-sizing:border-box}}</style>{html}')
    subprocess.run([CH,"--headless=new","--disable-gpu","--hide-scrollbars",f"--force-device-scale-factor={k}",f"--window-size={w},{h}","--virtual-time-budget=6000",f"--screenshot={here}/{to}","file:///"+p],capture_output=True); os.remove(p)
def still():
    cell = lambda t, f: f'<div style="width: 260px"><div style="font: 800 25px Figtree; padding-bottom: 20px">{t}</div>{svg(f,1,224)}<div style="display: flex; align-items: center; gap: 22px; padding-top: 26px"><div style="text-align: center">{svg(f,1,62)}<div style="font: 500 12.5px Figtree; padding-top: 7px; margin: 0 -8px">The Watcher</div></div><div style="padding-bottom: 22px">{svg(f,1,34)}</div></div></div>'
    render('<div style="display: flex; gap: 34px; padding: 44px">'+"".join(cell(*o) for o in OPT+[("Current icon",now)])+'</div>', 1820, 476, "icons.png", 2)
def moving():
    im = Image.open("C:/Users/use/AppData/Local/Temp/claude/s/817554610235/scratchpad/run/c1.png").convert("RGB").resize((400,889)); b = io.BytesIO(); im.save(b,"JPEG",quality=85); home = "data:image/jpeg;base64,"+base64.b64encode(b.getvalue()).decode()
    F, W, H = 24, 1160, 500; times = [i/25 for i in range(F)]  # 0.6 s of drawing, then 0.25 s into Home
    def phone(name, f, s):
        k = part(s,.62,.88); return f'<div><div style="font: 800 19px Figtree; padding: 0 0 12px 4px; height: 36px">{name}</div><div style="position: relative; width: 196px; height: 420px; border-radius: 26px; overflow: hidden; background: {BG}"><div style="position: absolute; inset: 0; background: url(#H) center/cover; opacity: {k:.2f}; transform: scale({.94+.06*out(k):.3f})" class="h"></div><div style="position: absolute; left: 43px; top: 155px; opacity: {1-k:.2f}; transform: scale({1+.5*k:.2f})">{svg(f,part(s,0,.6),110,False)}</div></div></div>'
    rows = "".join(f'<div style="height: {H}px; padding: 24px 30px; display: flex; gap: 30px">{"".join(phone(a,f,s) for a,f in OPT)}</div>' for s in times)
    render(f"<style>.h{{background-image:url({home})!important}}</style>"+rows, W, H*F, "_frames.png")
    im = Image.open(here+"/_frames.png").convert("RGB"); fr = [im.crop((0,H*i,W,H*(i+1))) for i in range(F)]
    pal = Image.new("RGB",(W,H*3)); [pal.paste(fr[j],(0,H*i)) for i,j in enumerate((8,15,23))]; pal = pal.quantize(255)
    q = [x.quantize(palette=pal, dither=Image.Dither.FLOYDSTEINBERG) for x in fr]
    q[0].save(here+"/startups.gif", save_all=True, append_images=q[1:], duration=[350]+[40]*(F-2)+[1500], loop=0, optimize=False)
    s = Image.new("RGB",(W,H*3)); [s.paste(fr[j],(0,H*i)) for i,j in enumerate((5,10,18))]; s.save(here+"/_check.png")
if __name__ == "__main__": still(); moving()
