"""Start VM/370 in a dedicated local Hercules process using disposable copies."""
import argparse, hashlib, os, pathlib, shutil, subprocess, tempfile, urllib.request, zipfile
P = pathlib.Path
here = P(__file__).resolve().parent
ap = argparse.ArgumentParser()
ap.add_argument("archives",type=P,help="Directory for four verified VM/370 zip archives")
ap.add_argument("--fetch",action="store_true",help="Fetch missing originals from ibiblio")
ap.add_argument("--test",action="store_true",help="Cold start a disposable copy using s3270")
ap.add_argument("--modules",help="Hercules module directory")
args=ap.parse_args()
args.archives.mkdir(exist_ok=True,parents=True)
with tempfile.TemporaryDirectory(prefix="vm370-") as work:
    root=P(work)
    for line in (here/"volumes.sha256").read_text().splitlines():
        digest,name=line.split()
        path=args.archives/name
        if not path.exists() and args.fetch:
            data=urllib.request.urlopen("https://www.ibiblio.org/jmaynard/"+name,timeout=120).read()
            if hashlib.sha256(data).hexdigest()!=digest: raise ValueError(name)
            with path.open("xb") as f: f.write(data)
        if hashlib.sha256(path.read_bytes()).hexdigest()!=digest: raise ValueError(name)
        with zipfile.ZipFile(path) as z: (root/path.stem).write_bytes(z.read(path.stem))
    shutil.copy(here/"vm.cnf",root)
    (root/"dummy").touch()
    (root/"hercules.rc").write_text("pause 4\nipl 249\n")
    cmd=["hercules","-d"]+(["-p",args.modules] if args.modules else [])+["-f","vm.cnf"]
    import time
    proc=subprocess.Popen(cmd,cwd=root,stdin=subprocess.DEVNULL,stdout=(root/"log").open("w"),stderr=subprocess.STDOUT)
    term=None
    try:
        time.sleep(1)
        if proc.poll() is not None or "Waiting for console" not in (root/"log").read_text(errors="replace"):
            raise RuntimeError("Hercules startup failed or port unavailable")
        target="127.0.0.1:33270"
        if args.test:
            term=subprocess.Popen(["s3270","-model","3278-2","-script",target],stdin=-1,stdout=-1,text=True)
            def action(command):
                print(command,file=term.stdin,flush=True)
                lines=[]
                for l in term.stdout:
                    if l.strip()=="ok": return "\n".join(lines)
                    if l.strip()=="error": raise RuntimeError(command)
                    if l.startswith("data: ") and l[6:].strip(): lines.append(l[6:].rstrip())
                raise RuntimeError("Disconnected")
            def waitfor(token):
                for _ in range(120):
                    text=action("Ascii()")
                    if token in text:
                        print(text,flush=True)
                        return
                    time.sleep(.25)
                raise RuntimeError("Missing "+token+"\n"+text)
            def send(msg):
                action('String("'+msg+'")')
                action('Enter()')
            waitfor("CHANGE TOD CLOCK")
            send("no")
            waitfor("COLD|WARM")
            send("cold")
            waitfor("HOLDING")
            action("Clear()")
            waitfor("LOGGING OFF")
            send("query users")
            waitfor("DIALED")
            send("shutdown")
            waitfor("SHUTDOWN COMPLETE")
        else:
            subprocess.run(["x3270","-model","3278-2",target],check=True)
    except Exception:
        print((root/"log").read_text(errors="replace")[-1400:])
        raise
    finally:
        if term: term.terminate(); term.wait()
        proc.terminate()
        try: proc.wait(timeout=6)
        except subprocess.TimeoutExpired: proc.kill(); proc.wait()
