import subprocess,time,re,base64,sys
def sh(*a,b=False):
    r=subprocess.run(["adb",*a],capture_output=True); return r.stdout if b else r.stdout.decode(errors="replace")
n=0
def shot(name):
    global n; n+=1
    png=sh("exec-out","screencap","-p",b=True); open("s.png","wb").write(png)
    subprocess.run("convert s.png -resize 640x -quality 45 s.jpg",shell=True)
    d=base64.b64encode(open("s.jpg","rb").read()).decode()
    print(f"@@SHOT {n:02d}_{name}"); 
    for i in range(0,len(d),4000): print("@@D "+d[i:i+4000])
    print("@@END",flush=True)
def dump():
    sh("shell","uiautomator","dump","/sdcard/u.xml"); x=sh("shell","cat","/sdcard/u.xml")
    out=[]
    for m in re.finditer(r'<node [^>]*>',x):
        t=(re.search(r' text="([^"]*)"',m[0]) or [0,''])[1] or (re.search(r'content-desc="([^"]*)"',m[0]) or [0,''])[1]
        b=re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',m[0])
        if t: out.append((t,tuple(map(int,b.groups())),'focused="true"' in m[0]))
    return out
def texts(): print("  TEXT:"," | ".join(t for t,_,_ in dump())[:900],flush=True)
K=dict(U=19,D=20,L=21,R=22,OK=23,B=4,H=3)
def key(s,w=0.7):
    for k in s.split(): sh("shell","input","keyevent",str(K[k])); time.sleep(w)
def tap(label,w=2.5):
    for _ in range(4):
        for t,(a,b,c,d),_f in dump():
            if label.lower() in t.lower():
                sh("shell","input","tap",str((a+c)//2),str((b+d)//2)); time.sleep(w); print("  tapped",t); return True
        time.sleep(2)
    print("  NOT FOUND",label); texts(); return False
def crashes():
    l=sh("logcat","-d","-b","crash"); print("CRASHLOG:",l[-3000:],flush=True)
exec(open(".github/tv/steps.py").read())
