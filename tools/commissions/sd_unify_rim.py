"""Unify SD sticker edges (tools/game-page/ui/mascot): peel the old white rim, then one dark outline + one white band.
  python3 tools/commissions/sd_unify_rim.py <src> <dst> [<src> <dst> ...]
Run it on fresh cut-ins after miru_cutout.py in + the 480 fit, so every sticker keeps the same edge.
Run once per raw sticker: a second pass would thicken the dark line."""
import sys,numpy as np
from PIL import Image
from scipy import ndimage
S=2; LINE=2.6; BAND=8.0; DARK=(58,40,34)
def disk(r):
  yy,xx=np.ogrid[-r:r+1,-r:r+1]; return xx*xx+yy*yy<=r*r
def unify(im):
  W,H=im.size
  big=np.asarray(im.resize((W*S,H*S),Image.LANCZOS)).astype(float)
  rgb,a=big[...,:3],big[...,3]
  solid=a>16
  outside=~solid
  lab,_=ndimage.label(outside); outside=np.isin(lab,np.unique(np.r_[lab[0],lab[-1],lab[:,0],lab[:,-1]]))
  d_out=ndimage.distance_transform_edt(~outside)
  mn,mx=rgb.min(-1),rgb.max(-1)
  whiteish=((mn>226)&(mx-mn<20))|(a<210)
  rw=24*S
  for k in range(1,24*S):
    ring=(d_out>k-.5)&(d_out<=k+.5)
    if ring.any() and whiteish[ring].mean()<.5: rw=k; break
  cand=outside|(whiteish&(d_out<=rw+2*S))
  lab,_=ndimage.label(cand); peel=np.isin(lab,np.unique(lab[outside]))
  fig=solid&~peel
  fig=ndimage.binary_opening(fig,disk(1))
  lab,n=ndimage.label(fig)
  if n:
    sz=ndimage.sum(fig,lab,range(1,n+1)); fig=np.isin(lab,[i+1 for i,s in enumerate(sz) if s>=60*S*S])
  # figure alpha: keep original alpha inside, soften the cut edge a little
  fa=np.where(fig,a,0)
  fa=np.minimum(fa,np.clip(ndimage.gaussian_filter(fig.astype(float),.7)*1.6,0,1)*255)
  din=ndimage.distance_transform_edt(~fig)
  line=np.clip(LINE*S-din+.5,0,1)
  r=int(BAND*S*.9)
  pad=r*2
  inside=ndimage.binary_closing(np.pad(fig,pad),structure=disk(r))[pad:-pad,pad:-pad]|fig
  inside=ndimage.binary_fill_holes(inside)
  inside=ndimage.gaussian_filter(inside.astype(float),BAND*S*.45)>.5
  dist=ndimage.distance_transform_edt(~inside)-ndimage.distance_transform_edt(inside)
  band=np.clip((LINE+BAND)*S-dist+.5,0,1)
  out=np.zeros_like(big)
  out[...,:3]=255; out[...,3]=band*255
  # dark line over white
  la=line
  out[...,:3]=out[...,:3]*(1-la[...,None])+np.array(DARK)*la[...,None]
  # figure over
  fa1=fa[...,None]/255
  out[...,:3]=out[...,:3]*(1-fa1)+rgb*fa1
  out[...,3]=np.maximum(out[...,3],fa)
  o=Image.fromarray(np.clip(out,0,255).astype(np.uint8),'RGBA').resize((W,H),Image.LANCZOS)
  return o
if __name__=='__main__':
  for src,dst in zip(sys.argv[1::2],sys.argv[2::2]):
    unify(Image.open(src).convert('RGBA')).save(dst,'WEBP',quality=92,method=6) if dst.endswith('.webp') else unify(Image.open(src).convert('RGBA')).save(dst)
