"""Build the client from the same terminal source as the server. No network downloads."""
import os, subprocess, tempfile, zipfile, re
from pathlib import Path
os.chdir(Path(__file__).resolve().parents[1])
name=re.search(r':uberjar-name "([^"]+)"',Path('project.clj').read_text())[1]
base=Path('target')/name
if not base.exists():base=Path(name)
if not base.exists():raise SystemExit('Run sh build.sh --build first')
dest=Path('lan/ESA3270.jar')
def read(n):return Path('src/esa390/'+n+'.clj').read_text()
def before(src,name):
    return src[:src.rindex('(defn',0,src.index(' '+name+'\n'))]
with tempfile.TemporaryDirectory() as d:
    root=Path(d)
    src=root/'source/esa390'
    src.mkdir(parents=True)
    classes=root/'classes'
    classes.mkdir()
    with zipfile.ZipFile(base) as jar:
        for n in ['esa390/CodePage.class','esa390/GuestClock.class','icons/es9000.png']:
            jar.extract(n,classes)
    for n in ['app_icon','keyboard','attributes3270','graphics']:
        (src/(n+'.clj')).write_text(read(n))
    s=before(read('subsystem3270'),'require-buffer!').replace('[esa390.cms :as cms] [esa390.svc :as svc]','')
    (src/'subsystem3270.clj').write_text(s)
    s=before(read('display'),'submit')
    s=s[:s.index('(:require')]+'''(:require [esa390.graphics :as graphics] [esa390.attributes3270 :as xa]
            [esa390.subsystem3270 :as t])
  '''+s[s.index('(:import'):]
    (src/'display.clj').write_text(s)
    s=before(read('controller3270'),'local-connection!')
    # Retain transport reporting, worker thread, TLS dialer, renderer and keyboard.
    s=before(s,'stream')+s[s.rindex('(defn',0,s.index(' daemon\n')):s.rindex('(defn',0,s.index(' serve\n'))]+s[s.rindex('(defn',0,s.index(' dial\n')):]
    (src/'controller3270.clj').write_text(s)
    (src/'client.clj').write_text(Path('lan/client.clj').read_text())
    cp=os.pathsep.join(map(str,[classes,src.parent,'runtime/clojure.jar']))
    subprocess.run(['java','-Dclojure.compile.path='+str(classes),'-cp',cp,'clojure.main','-e',"(compile 'esa390.client)"],check=True)
    out=root/'client.jar'
    with zipfile.ZipFile(out,'w',8) as z,zipfile.ZipFile('runtime/clojure.jar') as rt:
        z.writestr('META-INF/MANIFEST.MF','Manifest-Version: 1.0\r\nMain-Class: esa390.client\r\n\r\n')
        for n in rt.namelist():
            if n.startswith('clojure/') and not n.endswith('/'):z.writestr(n,rt.read(n))
        for p in classes.rglob('*'):
            if p.is_file():z.write(p,p.relative_to(classes).as_posix())
    with zipfile.ZipFile(out) as z:
        assert not z.testzip() and 'esa390/client.class' in z.namelist()
        assert not any(n.startswith(('esa390/cp','esa390/es9000','esa390/sql/','esa390/controller3270$listen','CMS/')) for n in z.namelist())
    dest.write_bytes(out.read_bytes())
    print(dest,dest.stat().st_size)
