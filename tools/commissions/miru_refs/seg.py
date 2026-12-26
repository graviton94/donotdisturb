import numpy as np
from PIL import Image, ImageDraw
from scipy import ndimage as N
R='/home/user/andpjt2/'; G=R+'tools/game-page/ui/mascot/'
def load(n):
    im=Image.open(G+n+'.webp').convert('RGBA'); return im
def raw(n):
    import importlib.util
    im=Image.open(R+f'docs/design/mascot/cuts-raw/{n}.png').convert('RGB'); a=np.asarray(im).astype(int); k=np.minimum(a[...,0],a[...,2])-a[...,1]
    al=np.clip((225-k)/110,0,1)*255; al[k<100]=255
    return Image.fromarray(np.dstack([a,al]).astype(np.uint8),'RGBA')
def core(im,keep=(),drop=(),minsize=.0008,white=236):
    """mask of the drawing without its white border; keep: points of loose pieces to keep, drop: boxes to erase first"""
    a=np.asarray(im).copy(); 
    for b in drop: a[b[1]:b[3],b[0]:b[2],3]=0
    op=a[...,3]>128; wh=(a[...,:3].min(-1)>white)
    # white reachable from outside
    lab,_=N.label(~op|wh); edge=np.unique(np.r_[lab[0],lab[-1],lab[:,0],lab[:,-1]]); out=np.isin(lab,edge[edge>0])
    c=op&~out; lab,n=N.label(c); s=np.bincount(lab.ravel()); s[0]=0; big=s.argmax(); m=lab==big
    for x,y in keep:
        w=lab[max(0,y-6):y+7,max(0,x-6):x+7]; w=w[w>0]
        if len(w): m|=lab==np.bincount(w).argmax()
        else: print('nothing at',x,y)
    return a,m
def sticker(a,m,size,border):
    """drawing on transparent with a fresh even white border"""
    im=Image.fromarray(np.dstack([a[...,:3],(m*255).astype(np.uint8)]),'RGBA'); w,h=im.size; k=size/w
    pre=np.asarray(im).astype(float); pre[...,:3]*=pre[...,3:]/255
    ch=[Image.fromarray(pre[...,i]).resize((size,size),Image.LANCZOS) for i in range(4)]; p=np.stack([np.asarray(c) for c in ch],-1).clip(0,255)
    al=p[...,3:]/255; hard=p[...,3]>120
    d=N.distance_transform_edt(~hard); hole=N.binary_fill_holes(hard)&~hard
    b=np.clip(border+.5-d,0,1); lab,_=N.label((~hard)&(b<.5)); s=np.bincount(lab.ravel()); 
    small=np.isin(lab,[i for i in range(1,len(s)) if s[i]<size*size*.0006]); b[small]=1
    out=np.zeros((size,size,4)); out[...,:3]=255*(1-al)+p[...,:3]; out[...,3]=np.maximum(b,al[...,0])*255
    return Image.fromarray(out.clip(0,255).astype(np.uint8),'RGBA')
