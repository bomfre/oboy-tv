import xml.etree.ElementTree as ET
def nodes():
    for _ in range(4):
        sh("shell","uiautomator","dump","/sdcard/u.xml"); x=sh("shell","cat","/sdcard/u.xml")
        try: root=ET.fromstring(x[x.index("<?xml"):]); break
        except Exception as e: print("  dump failed",e); time.sleep(2)
    else: return []
    return [(n.get("text") or n.get("content-desc") or "",tuple(map(int,re.findall(r"-?\d+",n.get("bounds")))),n.get("focused")=="true") for n in root.iter("node")]
def go(label,ok=True,w=3,exact=False,beside=None,menu=False):
    """Walk to it with the arrows only, the way a person would."""
    last=None
    for i in range(24):
        ns=nodes(); f=[b for _,b,fo in ns if fo]
        t=[b for tx,b,_ in ns if (tx==label if exact else label.lower() in tx.lower())]
        if menu: t=[b for b in t if b[0]<110]
        if beside:
            ys=[(b[1]+b[3])//2 for tx,b,_ in ns if beside in tx]
            t=[b for b in t if ys and abs((b[1]+b[3])//2-ys[0])<60]
        if not f: print("  !! NOTHING HIGHLIGHTED"); shot("nofocus"); key("D"); continue
        f=min(f,key=lambda b:(b[2]-b[0])*(b[3]-b[1]))
        if t:
            c=t[0]; cx,cy=(c[0]+c[2])//2,(c[1]+c[3])//2
            if f[0]-4<=cx<=f[2]+4 and f[1]-4<=cy<=f[3]+4:
                print(f"  reached {label!r} in {i} presses",flush=True)
                if ok: key("OK",w)
                return True
            k="D" if cy>f[3] else "U" if cy<f[1] else "R" if cx>f[2] else "L"
        else: k="D"
        if (k,f)==last: k={"D":"R","U":"R","R":"D","L":"U"}[k]
        last=(k,f); key(k,.5)
    print("  COULD NOT REACH",label); shot("lost"); texts(); return False
pkg=re.search(r"package:(tv\.oboy\S*)",sh("shell","pm","list","packages")).group(1); api=int(sh("shell","getprop","ro.build.version.sdk")); print("PKG",pkg,"API",api)
def launch(): sh("shell","monkey","-p",pkg,"-c","android.intent.category.LEANBACK_LAUNCHER","1")
def allow():
    if api<30: 
        if any(t=="Allow" for t,_,_ in nodes()): key("OK",3)
    else:
        shot("allfiles_page"); texts(); go("Oboy TV",w=2); shot("allfiles_after_ok"); texts(); key("B",3)

def focus():
    f=[(b,t) for t,b,fo in nodes() if fo]
    if not f: return "NOTHING"
    b=min(f,key=lambda x:(x[0][2]-x[0][0])*(x[0][3]-x[0][1]))[0]
    inside=[t for t,c,_ in nodes() if t and b[0]-3<=c[0] and b[1]-3<=c[1] and c[2]<=b[2]+3 and c[3]<=b[3]+3]
    return f"{inside[:2]} {b}"
def top(): return sh("shell","dumpsys","activity","activities").split("mResumedActivity")[-1][:120].split("\n")[0]
def has(*w): 
    n=[t for t,_,_ in nodes()]; return all(any(x.lower() in t.lower() for t in n) for x in w)
def check(name,ok): print(("  PASS " if ok else "  FAIL ")+name,flush=True); (None if ok else shot("FAIL_"+re.sub(r"\W+","_",name)[:30]))

def typ(label,text):
    for _ in range(3):
        go(label,w=3)
        if keyboard(): break
    sh("shell","input","text",text); time.sleep(3)
    if keyboard(): key("B",3)   # Back only closes a keyboard that is there; otherwise it leaves the page.
def keyboard(): return "mInputShown=true" in sh("shell","dumpsys","input_method")
def until(ok,do,tries=4):
    for _ in range(tries):
        if ok(): return True
        do()
    return ok()
def see(name): shot(name); print("  focus",focus()); texts()
launch(); time.sleep(25)
go("Continue Without Account",w=6)
if any("Who" in t for t,_,_ in nodes()): key("OK",6)
go("Set up Oboy TV",w=3)
for i in range(9):
    time.sleep(3)   # A slow machine shows the old page for a while, and a second press would skip one.
    if has("Your first source"): break
    tap("Back" if has("All set") else "Next",4)
see("source")
def press(label,w=6):
    for t,(a,b,c,d),_ in nodes():
        if t==label: sh("shell","input","tap",str((a+c)//2),str((b+d)//2)); time.sleep(w); return
    print("  no button",label)
for chip,field,url,name in (("M3U playlist","Playlist link","http://127.0.0.1:8099/tv.m3u","m3u"),("Addon link","Addon address","http://127.0.0.1:8099/manifest.json","addon")):
    check("form "+name,until(lambda: has(field),lambda: go(chip,w=4)))
    typ(field,url); shot("typed"); go("Add",exact=True,w=12); see("added_"+name)
print("REACH",sh("shell","curl -sI http://127.0.0.1:8099/tv.m3u | head -3; echo; toybox nc -z 127.0.0.1 8099 && echo open"))
for w in ("Next","Skip","Start watching"):
    if has(w): tap(w,4)
time.sleep(8); see("home_modern")
key("L L L",1); go("Profile",w=3,menu=True); see("settings")
go("Appearance",w=3); see("appearance"); go("TV interface",w=4,exact=True); see("appearance_tv"); key("B",1.5); key("B",2); see("back_from_settings")
key("L L",1); go("Home",w=8,menu=True); see("home"); key("D",1.5); see("home_2"); key("R R",1); key("D",1.5); see("home_3"); key("OK",5); see("details"); key("B",3); see("details_back")
key("L L L L",.8); go("Live TV",w=9,menu=True,exact=True); see("live"); key("D D D",.7); time.sleep(4); see("live_down"); key("R R",.7); see("live_right")
sh("shell","input","keyevent","--longpress","23"); time.sleep(2); see("live_hold")
key("L L",.7); key("OK",8); see("live_playing"); key("D",1); see("live_controls"); key("B",1.5)
if not has("Guide"): key("B",3)
see("live_after"); check("back to the guide",has("Guide"))
key("L L L L",.8); go("Sports",w=10,menu=True,exact=True); see("sports"); key("D D",1); see("sports_down"); key("R",1); see("sports_right"); key("B",3)
key("L L L L",.8); go("Music",w=8,menu=True,exact=True); see("music"); key("D D",1); see("music_down")
key("L L L L",.8); go("Library",w=4,menu=True,exact=True); see("library"); key("L L L L",.8); go("Search",w=4,menu=True,exact=True); see("search")
key("B",2); key("B",2); key("B",2); see("end"); print("  top",top()); crashes()
