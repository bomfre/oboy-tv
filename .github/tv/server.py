import http.server, json, io, urllib.parse
from PIL import Image, ImageDraw, ImageFont, ImageFilter
import colorsys
FN='../../composeApp/src/commonMain/composeResources/font/'
FB=FN+'jetbrains_sans_bold.ttf'
W=['Harbor Lights','Night Train','The Long Way','Copper Sky','Little Rivers','Glass Town','Northbound','Paper Moons','Quiet Storm','Red Canyon','Silver Coast','Winter Post']
CH=[('News',['World News 24','City News','Business Today','Weather Now','Morning Report','Euro News Live','Capital News','Newsroom HD','Africa Today','Global Desk','Metro News','Parliament TV']),
('Sports',['ESPN','ESPN 2','ESPNews','Sky Sports Main Event','Sky Sports Football','TNT Sports 1','NBC','ABC','FOX','Fight Night HD','Golf Channel','Tennis TV']),
('Movies',['Cinema One','Cinema Action','Cinema Classics','Film Four HD','Movie Max','Late Show Movies','Family Films','Drama Plus','Comedy House','Mystery TV','Sci-Fi Zone','Western Gold']),
('Kids',['Cartoon Corner','Little Stars','Junior TV','Toon Town','Learning Tree','Story Time','Play Days','Puppet House','Animal Pals','Teen Zone','Music Kids','Bedtime TV'])]
T={'News':['Morning Briefing','World Report','The Interview','Markets Live','Newsnight','Weather Update','Inside Politics','The Big Story'],'Sports':['Premier League Live','SportsCenter','Champions Review','NBA Tonight','The Football Show','Race Weekend','Fight Replay','Basketball: Lakers at Celtics'],'Movies':['Harbor Lights','Night Train to Lisbon','The Long Way Home','Copper Sky','Glass Town','Northbound','Red Canyon','Silver Coast'],'Kids':['Robo Friends','The Tiny Explorers','Captain Pickle','Forest School','Dino Rescue','Magic Pencil','Bubble Town','Sleepy Bears']}
import time,random
def guide():
    now=int(time.time())//1800*1800; o='<?xml version="1.0"?><tv>'; f=lambda t: time.strftime('%Y%m%d%H%M%S +0000',time.gmtime(t))
    for i in range(48):
        g,ns=CH[i//12]; o+=f'<channel id="c{i}"><display-name>{ns[i%12]}</display-name></channel>'
    for i in range(48):
        g,ns=CH[i//12]; r=random.Random(i); t=now-6*3600; k=i
        while t<now+30*3600:
            d=r.choice([1800,1800,3600,3600,5400,900 if g=='News' else 7200]); o+=f'<programme channel="c{i}" start="{f(t)}" stop="{f(t+d)}"><title>{T[g][k%8]}</title><desc>{T[g][k%8]}: the stories, the people and the moments that matter, with guests in the studio and reports from around the world.</desc><category>{ {"News":"News","Sports":"Sport","Movies":"Film","Kids":"Children"}[g]}</category></programme>'; t+=d; k+=1
    return (o+'</tv>').encode()
class H(http.server.BaseHTTPRequestHandler):
    protocol_version='HTTP/1.1'
    def log_message(s,*a): pass
    def out(s,b,t='application/json'):
        s.send_response(200); s.send_header('Content-Type',t); s.send_header('Access-Control-Allow-Origin','*'); s.send_header('Content-Length',str(len(b))); s.end_headers(); s.wfile.write(b)
    def do_HEAD(s): s.out(b'')
    def do_GET(s):
        p=urllib.parse.unquote(s.path.split('?')[0]); B='http://127.0.0.1:8099'
        if p.startswith('/img/'):
            _,_,k,n=p.split('/'); n=int(n.split('.')[0]); sz=(300,450) if k=='p' else (1280,720) if k=='b' else (200,200)
            hue=(n*0.137)%1; C=lambda h,l,a=.6: tuple(int(x*255) for x in colorsys.hls_to_rgb(h%1,l,a)); f=io.BytesIO()
            if k=='l':
                nm=CH[n//12][1][n%12]; ws=nm.split(); im=Image.new('RGBA',(400,240),(0,0,0,0)); d=ImageDraw.Draw(im)
                lines=[' '.join(ws[:-1]),ws[-1]] if len(ws)>1 else [nm]; z=92
                while max(d.textlength(l.upper(),font=ImageFont.truetype(FB,z)) for l in lines)>380: z-=4
                ft=ImageFont.truetype(FB,z); y=120-len(lines)*z*.56
                for q,l in enumerate(lines): d.text((200,y+q*z*1.08),l.upper(),font=ft,anchor='ma',fill=(255,255,255) if q==0 and len(lines)>1 else C(hue,.62,.85))
                im.save(f,'PNG'); return s.out(f.getvalue(),'image/png')
            im=Image.new('RGB',(sz[0]//8,sz[1]//8)); px=im.load(); w,h=im.size
            for x in range(w):
                for y in range(h): px[x,y]=C(hue+.12*x/w,.42-.30*y/h,.55)
            im=im.resize(sz,Image.BICUBIC); d=ImageDraw.Draw(im); r=random.Random(n)
            sx=sz[0]*(.62 if k=='b' else .55); d.ellipse((sx,sz[1]*.12,sx+sz[1]*.22,sz[1]*.34),fill=C(hue+.08,.8,.7))
            for q in range(4):
                b=sz[1]*(.42+.13*q); pts=[(0,sz[1])]; x=0
                while x<=sz[0]+60: pts.append((x,b+r.uniform(-1,1)*sz[1]*.07)); x+=sz[0]//7
                pts.append((sz[0],sz[1])); d.polygon(pts,fill=C(hue+.03*q,.30-.06*q,.45))
            if k=='p':
                z=44; ft=ImageFont.truetype(FB,z); y=225
                for wd in W[n%12].split(): d.text((22,y),wd.upper(),font=ft,fill=(255,255,255)); y+=50
            im.save(f,'JPEG',quality=88); return s.out(f.getvalue(),'image/jpeg')
        if p=='/tv.m3u':
            o=f'#EXTM3U url-tvg="{B}/guide.xml"\n'
            for i in range(48): o+=f'#EXTINF:-1 tvg-id="c{i}" tvg-logo="{B}/img/l/{i}.png" group-title="{CH[i//12][0]}",{CH[i//12][1][i%12]}\n{B}/live/{i}.ts\n'
            return s.out(o.encode(),'audio/x-mpegurl')
        if p=='/guide.xml': return s.out(guide(),'application/xml')
        M=lambda t,i:{'id':f'tt90000{i:02d}','type':t,'name':W[i%12]+('' if t=='movie' else ' Series'),'poster':f'{B}/img/p/{i}.png','background':f'{B}/img/b/{i}.png','releaseInfo':'2024','description':'A test title with a description long enough to wrap over a couple of lines on the page.','genres':['Drama','Adventure'],'imdbRating':'7.4','runtime':'112 min','cast':['A. Person','B. Person'],'videos':[{'id':f'tt90000{i:02d}:1:{e}','title':f'Episode {e}','season':1,'episode':e,'released':'2024-01-0%dT00:00:00.000Z'%e} for e in range(1,8)] if t=='series' else []}
        if p=='/v.mp4' or p.startswith('/live/'):
            b=open('v.mp4','rb').read(); r=s.headers.get('Range'); a=int(r.split('=')[1].split('-')[0]) if r else 0
            s.send_response(206 if r else 200); s.send_header('Content-Type','video/mp4'); s.send_header('Accept-Ranges','bytes'); s.send_header('Content-Length',str(len(b)-a))
            if r: s.send_header('Content-Range',f'bytes {a}-{len(b)-1}/{len(b)}')
            s.end_headers()
            try: s.wfile.write(b[a:])
            except OSError: pass
            return
        if p=='/manifest.json': return s.out(json.dumps({'id':'test.addon','version':'1.0.0','name':'Test addon','description':'Local test','resources':['catalog','meta','stream'],'types':['movie','series'],'idPrefixes':['tt'],'catalogs':[{'type':'movie','id':'pop','name':'Popular'},{'type':'series','id':'pops','name':'Popular'},{'type':'movie','id':'s','name':'Search','extra':[{'name':'search','isRequired':True}]}]}).encode())
        q=p.strip('/').split('/')
        if q[0]=='catalog': return s.out(json.dumps({'metas':[M(q[1],i) for i in range(12)]}).encode())
        if q[0]=='meta': return s.out(json.dumps({'meta':M(q[1],int(q[2].split('.')[0][-2:]))}).encode())
        if q[0]=='stream': return s.out(json.dumps({'streams':[{'name':'Test 1080p','title':f'Stream {i}','url':f'{B}/v.mp4'} for i in range(5)]}).encode())
        s.send_response(404); s.send_header('Content-Length','0'); s.end_headers()
http.server.ThreadingHTTPServer(('127.0.0.1',8099),H).serve_forever()
