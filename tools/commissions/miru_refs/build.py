from parts import *
import sys
from PIL import ImageFilter
S=4
def draw(im,fn):
    """supersampled drawing in 480-space"""
    k=im.size[0]/480; L=Image.new('RGBA',(im.size[0]*2,)*2,(0,0,0,0)); fn(ImageDraw.Draw(L),lambda *p:[(x*k*2,y*k*2) for x,y in p],k*2); L=L.resize(im.size,Image.BOX); o=im.copy(); o.alpha_composite(L); return o
INK=(42,30,20,255)
def poly(d,P,pts,f,w,k,ink=INK):
    q=P(*pts); d.polygon(q,fill=f); d.line(q+[q[0],q[1]],fill=ink,width=int(w*k),joint='curve')
def bez(p,n=14):
    o=[]
    for i in range(0,len(p)-1,3):
        a,b,c,e=p[i:i+4]
        for t in range(n): t/=n; u=1-t; o.append(tuple(u**3*a[j]+3*u*u*t*b[j]+3*u*t*t*c[j]+t**3*e[j] for j in(0,1)))
    return o
def bell(d,P,cx,cy,r,k,f=(255,190,30,255)):
    b=bez([(cx-r*.85,cy+r*.55),(cx-r*.5,cy+r*.2),(cx-r*.62,cy-r*.75),(cx,cy-r*.8),(cx+r*.62,cy-r*.75),(cx+r*.5,cy+r*.2),(cx+r*.85,cy+r*.55)])
    q=P((cx-r*.24,cy+r*.45),(cx+r*.24,cy+r*.93)); d.ellipse([*q[0],*q[1]],fill=f,outline=INK,width=int(3*k)); poly(d,P,b,f,3.2,k)
def rr(d,P,cx,cy,w,h,rad,f,wd,k,ang=0,ink=INK):
    c=[]; 
    for sx,sy,a0 in((1,-1,-90),(1,1,0),(-1,1,90),(-1,-1,180)):
        for t in range(0,91,10):
            t=math.radians(a0+t); c.append((sx*(w/2-rad)+rad*math.cos(t),sy*(h/2-rad)+rad*math.sin(t)))
    A=math.radians(ang); poly(d,P,[(cx+x*math.cos(A)-y*math.sin(A),cy+x*math.sin(A)+y*math.cos(A)) for x,y in c],f,wd,k,ink)
def handset(d,P,cx,cy,r,k,ang):
    p=[]; 
    for t in range(-62,63,8): p.append((r*math.sin(math.radians(t)),-r*math.cos(math.radians(t))))
    A=math.radians(ang); rot=lambda x,y:(cx+x*math.cos(A)-y*math.sin(A),cy+x*math.sin(A)+y*math.cos(A)); off=r*.62
    d.line(P(*[rot(x,y+off) for x,y in p]),fill='white',width=int(r*.36*k),joint='curve')
    for t in(-60,60):
        x,y=rot(r*math.sin(math.radians(t)),-r*math.cos(math.radians(t))+off+r*.12); z=r*.32; q=P((x-z,y-z),(x+z,y+z)); d.ellipse([*q[0],*q[1]],fill='white')
def body(n,im=None): a,m=clean(n,im); return Image.fromarray(np.dstack([a[...,:3],(m*255).astype(np.uint8)]),'RGBA')
def face(dst,src,shift,box):
    a=Image.new('L',(480,480),0); ImageDraw.Draw(a).ellipse(box,fill=255); a=a.filter(ImageFilter.GaussianBlur(3)); s=Image.new('RGBA',(480,480)); s.paste(src,shift); o=dst.copy(); o.paste(s,(0,0),a); o.putalpha(dst.getchannel('A')); return o
def P_b03():
    im=body('b03')
    def f(d,P,k):
        for x,y,r in((207,200,15.5),(280,195,13.5)):
            q=P((x-r,y-r-2),(x+r,y+r+2)); d.ellipse([*q[0],*q[1]],fill='white',outline=INK,width=int(3*k)); z=5; q=P((x-z,y-z),(x+z,y+z)); d.ellipse([*q[0],*q[1]],fill=(214,130,10,255),outline=INK,width=int(2*k))
    return draw(im,f)
def P_c10():
    im=body('c10'); k=2
    L=Image.new('RGBA',(960,960)); d=ImageDraw.Draw(L)
    d.ellipse([110,40,850,190],outline=INK,width=26); d.ellipse([117,47,843,183],outline=(255,184,28,255),width=12); L=L.rotate(5,center=(480,115),resample=Image.BICUBIC).resize((480,480),Image.LANCZOS)
    o=Image.new('RGBA',(480,480)); im2=Image.new('RGBA',(480,480)); im2.paste(im,(0,20)); o.alpha_composite(L.transform((480,480),Image.AFFINE,(1,0,0,0,1,-34))); o.alpha_composite(im2)
    def f(d,P,k):
        for cx,cy,r in((92,98,24),(388,72,24)):
            poly(d,P,[(cx+(r if i%2==0 else r*.45)*math.sin(math.pi*i/5),cy-(r if i%2==0 else r*.45)*math.cos(math.pi*i/5)) for i in range(10)],(255,200,40,255),4,k)
    return draw(o,f)
def P_r01():
    im=body('b09')
    def f(d,P,k):
        d.polygon(P((190,150),(202,140),(300,140),(312,150),(300,200),(262,214),(214,206),(196,190)),fill=(246,226,222,255))
        d.line(P(*bez([(186,158),(200,136),(300,136),(314,158)])),fill=INK,width=int(4*k))
        s=[(162,34),(205,40),(235,30),(248,18),(261,30),(291,40),(334,34),(340,100),(312,140),(248,172),(184,140),(156,100),(162,34)]
        sh=[(166,40)]+bez([(166,40),(205,44),(232,36),(248,20),(264,36),(291,44),(330,40),(338,112),(300,142),(248,168),(196,142),(158,112),(166,40)])
        poly(d,P,sh,(255,176,20,255),5,k); poly(d,P,[(248+(x-248)*.8,94+(y-94)*.8) for x,y in sh],(255,206,60,255),2.5,k,(214,130,10,255)); bell(d,P,248,90,30,k,(255,184,28,255))
    return draw(im,f)
def P_r02(): return face(body('b08'),load('i04'),(6,3),(204,184,324,277))
def P_r03():
    im=body('i08').transform((480,480),Image.AFFINE,(1,.16,-68,0,1,0),Image.BICUBIC)
    def f(d,P,k):
        for x,y,w in((52,128,56),(18,286,62),(12,336,50)): rr(d,P,x+w/2,y,w,13,6,(60,214,240,255),3.5,k)
    return draw(im,f)
def P_t01():
    im=body('n06')
    def f(d,P,k):
        q=P((214,220),(278,264)); d.ellipse([*q[0],*q[1]],fill=(255,232,214,255)); q=P((236,230),(251,248)); d.ellipse([*q[0],*q[1]],fill=(214,96,88,255),outline=INK,width=int(2.5*k))
        rr(d,P,243,334,80,124,14,(38,42,54,255),5,k); rr(d,P,243,334,66,108,8,(22,26,38,255),0.1,k)
        q=P((219,308),(267,356)); d.ellipse([*q[0],*q[1]],fill=(40,196,84,255)); handset(d,P,243,330,14,k,-45)
    o=draw(im,f); h=im.crop((0,0,480,480)); a=Image.new('L',(480,480),0); dd=ImageDraw.Draw(a)
    dd.polygon([(168,330),(196,328),(203,336),(204,384),(196,392),(160,392)],fill=255); dd.polygon([(284,334),(292,328),(322,330),(330,392),(292,392),(283,384)],fill=255)
    o.paste(im,(0,0),Image.composite(a.filter(ImageFilter.GaussianBlur(.8)),Image.new('L',(480,480),0),im.getchannel('A')))
    def g(d,P,k):
        for s in(-1,1):
            for i,rad in enumerate((62,78)): 
                pts=[(243+s*(rad*math.cos(math.radians(t))),300+rad*.55*math.sin(math.radians(t))) for t in range(-28,29,7)]
                d.line(P(*pts),fill=(255,255,255,255),width=int(10*k),joint='curve'); d.line(P(*pts),fill=(40,150,240,255),width=int(5*k),joint='curve')
    return draw(o,g)
def P_j09():
    im=face(body('a04'),load('i04'),(6,-2),(208,176,326,262))
    def f(d,P,k):
        c=[(184,238),(238,214),(270,296),(212,322)]
        rr(d,P,130,274,68,112,11,(38,42,54,255),5,k,-4)
        q=P((107,250),(153,296)); d.ellipse([*q[0],*q[1]],fill=(234,54,50,255)); handset(d,P,130,277,14,k,0)
        for z,col in((4,INK),(0,(222,236,248,255))):
            for x,y,r in((392,150,14),(412,138,17),(428,154,13),(410,160,14)): q=P((x-r-z,y-r-z),(x+r+z,y+r+z)); d.ellipse([*q[0],*q[1]],fill=col)
    return draw(im,f)
def P_p01():
    im=raw('p01'); ImageDraw.Draw(im).line([(292,1204),(880,1204)],fill=INK,width=9); a=np.asarray(im).copy(); a[600:1010,1080:,3][:, :]=np.where(np.arange(600,1010)[:,None]<770,0,a[600:1010,1080:,3]); im=Image.fromarray(a,'RGBA')
    q=load('q01').resize((720,720),Image.LANCZOS).resize((1881,1881),Image.LANCZOS); T=Image.new('RGBA',(1254,1254)); T.paste(q,(715-int(212*3.919),1010-int(330*3.919)))
    m=Image.new('L',(1254,1254),0); ImageDraw.Draw(m).polygon([(600,776),(690,774),(780,766),(862,792),(866,900),(812,955),(640,955),(596,900)],fill=255); o=im.copy(); o.paste(T,(0,0),m.filter(ImageFilter.GaussianBlur(2))); 
    x,y=clean('zz',o); return Image.fromarray(np.dstack([x[...,:3],(y*255).astype(np.uint8)]),'RGBA')
POSE={n:(lambda n=n:body(n)) for n in 'b02 d01 d02 a02 a04 g09 d04 a03 a07 a08 a09 b01 b06 g04 g06 g07 c07'.split()}
POSE.update(b03=P_b03,c10=P_c10,r01=P_r01,r02=P_r02,r03=P_r03,t01=P_t01,j09=P_j09,p01=P_p01)
def finish(im,size=1024,hs=1.0,border=15,bottom=948,bg='#ff00ff'):
    a=np.asarray(im); al=a[...,3]>128; ys,xs=np.where(al); x0,x1,y0,y1=xs.min(),xs.max()+1,ys.min(),ys.max()+1
    k=min(884/(x1-x0),(bottom-72)/(y1-y0),hs*size/im.size[0]*1.09)
    c=im.crop((x0,y0,x1,y1)); w,h=round((x1-x0)*k),round((y1-y0)*k); cv=np.asarray(c).astype(float); cv[...,:3]*=cv[...,3:]/255
    p=np.stack([np.asarray(Image.fromarray(cv[...,i]).resize((w,h),Image.LANCZOS)) for i in range(4)],-1).clip(0,255)
    F=np.zeros((size,size,4)); ox,oy=(size-w)//2,bottom-h; F[oy:oy+h,ox:ox+w]=p; hard=F[...,3]>120; d=N.distance_transform_edt(~hard); b=np.clip(border+.5-d,0,1)
    lab,_=N.label(b<.5); z=np.bincount(lab.ravel()); sm=np.isin(lab,[i for i in range(1,len(z)) if z[i]<900]); b[sm]=1
    al=F[...,3:]/255; out=255*(1-al)+F[...,:3]; BG=np.array(tuple(int(bg[i:i+2],16) for i in(1,3,5)),float); al2=np.maximum(b[...,None],al); return Image.fromarray((out*al2+BG*(1-al2)).clip(0,255).astype(np.uint8))
if __name__=='__main__':
    want=sys.argv[1:] or list(POSE)
    import os; os.makedirs('out',exist_ok=True); W=Image.new('RGB',(2000,2000))
    want=sys.argv[1:] or list(POSE)
    finish(body('b04',raw('b04')),1254,1.35,18,1160,'#9aa3ad').save('out/miru-style.png')
    for n in want: finish(POSE[n]()).save(f'out/pose-{n}.png')
    for i,n in enumerate(want[:25]): W.paste(Image.open(f'out/pose-{n}.png').resize((400,400),Image.LANCZOS),(i%5*400,i//5*400)); ImageDraw.Draw(W).text((i%5*400+6,i//5*400+4),n,fill='black')
    W.save('../c/look.png')
