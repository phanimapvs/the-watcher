import sys, numpy as np
from PIL import Image, ImageFilter
import os; os.makedirs("j",exist_ok=True)
for n in sys.argv[1:]:
    im=Image.open(f"r/{n}.png").convert("RGB"); a=np.asarray(im).astype(float)/255
    hi=np.clip((a-.62)/.38,0,1)*a; b=sum(np.asarray(Image.fromarray((hi*255).astype("uint8")).filter(ImageFilter.GaussianBlur(r))).astype(float)/255*w for r,w in ((6,.45),(22,.5),(60,.45)))
    a=1-(1-a)*(1-np.clip(b,0,1)); h,w=a.shape[:2]; y,x=np.mgrid[0:h,0:w]; v=1-.42*(((x/w-.5)**2+(y/h-.5)**2)*2)**1.2
    a=a*v[...,None]+np.random.default_rng(1).normal(0,.016,(h,w,1)); a=np.clip(a,0,1); a=a*.88+.12*(a*a*(3-2*a))
    Image.fromarray((np.clip(a,0,1)*255).astype("uint8")).save(f"j/{n}.jpg",quality=86)
