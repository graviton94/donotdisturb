from seg import *
import math
YB=dict(b04=[(16,86,95,229),(34,228,68,266),(385,150,460,236),(410,228,452,278)],a02=[(40,170,112,236)],a03=[(36,246,112,302)],a04=[(42,180,98,240)],a07=[(46,152,104,250)],a09=[(338,80,404,128)],b01=[(362,150,434,250)],
 b02=[(122,46,180,116),(378,210,436,270),(46,232,104,294)],b03=[(322,46,353,104),(338,46,440,100),(349,98,440,162),(50,200,100,276)],b06=[(46,218,116,292),(376,180,442,264)],
 d01=[(332,146,414,226)],d02=[(350,92,424,204)],d04=[(362,154,424,234)],g04=[(366,143,420,192)],g07=[(350,142,420,238)],
 g09=[(344,178,410,248),(60,222,118,292)],b09=[(148,108,186,134),(100,16,160,150),(56,60,132,168),(336,60,408,168)],c10=[(44,48,126,146),(126,48,268,92),(350,64,425,150),(376,186,430,236),(40,206,92,250)],n06=[(364,186,418,252)],i08=[(46,126,112,186)])
ALL=dict(a08=[(394,272,440,310)],c07=[(313,56,436,166)],a09=[(344,122,373,152)],b08=[(50,172,102,238)],i04=[(376,120,436,232)],b03=[(50,200,92,276)],g04=[(398,254,424,276)],
 b09=[(90,96,152,160),(100,10,178,120)])
RB=dict(g06=[(346,146,412,212)])
KEEP=dict(a08=[(397,226),(391,258)],a09=[(375,180)],g04=[(364,102)])
sel=lambda s,b:(lambda m:(m.__setitem__((slice(b[1]*s//480,b[3]*s//480),slice(b[0]*s//480,b[2]*s//480)),True),m)[1])(np.zeros((s,s),bool))
def badge(im,fillbig=True):
    """red dots on the sleeve bell go; on a big bell only the figure 1 goes"""
    a=np.asarray(im).copy(); r,g,b=[a[...,i].astype(int) for i in range(3)]; s=a.shape[0]; k=(s/480)**2
    red=(r>170)&(g<95)&(b<95)&(a[...,3]>128); lab,n=N.label(N.binary_dilation(red,iterations=1))
    for i in range(1,n+1):
        m=lab==i; z=m.sum()/k; ys,xs=np.where(m); w,h=np.ptp(xs)+1,np.ptp(ys)+1
        if z<10 or z>1100 or not .75<w/h<1.35: continue
        full=N.binary_fill_holes(m)
        if full.sum()/(w*h)<.6: continue
        if z>300: a[full,0:3]=(232,40,38); continue
        if (xs.mean()/s,)[0]>.95: continue
        big=N.binary_dilation(full,iterations=max(3,s//130)); ring=N.binary_dilation(big,iterations=9)&~big
        px=a[ring][:,:3]; px=px[(px.min(1)>170)]
        if len(px)>8: a[big,:3]=np.median(px,0)
    return Image.fromarray(a,'RGBA')
def clean(n,im=None):
    im=badge(im or load(n)); a=np.asarray(im).copy(); s=a.shape[0]; r,g,b=[a[...,i].astype(int) for i in range(3)]
    blue=N.binary_dilation((b>r+60)&(b>120),iterations=3); yel=(r>190)&(g>110)&(b<130)&(r-b>90)
    for bx in YB.get(n,()):
        m=N.binary_dilation(yel&sel(s,bx),iterations=7*s//480)&sel(s,bx)&~blue; a[m,3]=0
    for bx in ALL.get(n,()):
        m=sel(s,bx)&~(blue&(n not in('b08','i04'))); a[m,3]=0
    for bx in RB.get(n,()):
        m=N.binary_dilation((r>200)&(g<140)&(b<140)&sel(s,bx),iterations=6)&sel(s,bx)&~blue; a[m,3]=0
    a,m=core(Image.fromarray(a,'RGBA'),KEEP.get(n,()),(),white=225)
    e=N.binary_opening(m,iterations=2); lab,_=N.label(e); z=np.bincount(lab.ravel()); z[0]=0; ok=np.isin(lab,np.where(z>150)[0])
    ok=N.binary_dilation(ok,iterations=4)&m; ok=N.binary_fill_holes(ok)&(ok|(a[...,3]>200)); lab,_=N.label(ok); 
    return a,ok
if __name__=='__main__':
    L=list(YB)+['a08','c07','g06','b08','i04','c10']; W=Image.new('RGB',(5*400,((len(L)-1)//5+1)*400),'#ff00ff'); d=ImageDraw.Draw(W)
    for i,n in enumerate(L):
        a,m=clean(n); s=sticker(a,m,400,8); W.paste(s,(i%5*400,i//5*400),s); d.text((i%5*400+6,i//5*400+4),n,fill='black')
    W.save('../c/look.png')
