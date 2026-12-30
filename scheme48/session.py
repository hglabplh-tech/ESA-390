#!/usr/bin/env python3
"""Local single-user bridge to a real Scheme 48 interpreter. Trusted users only."""
import os, re, secrets, select, socket, subprocess, sys, time
from pathlib import Path

def read_prompt(child):
    end=time.monotonic()+7
    buf=bytearray()
    while len(buf)<60000:
        if not select.select([child.stdout],[],[],max(0,end-time.monotonic()))[0]:
            raise TimeoutError('Incomplete expression or session timeout')
        block=os.read(child.stdout.fileno(),4096)
        if not block:raise EOFError('Scheme 48 stopped')
        buf.extend(block)
        match=re.search(rb'(?:^|\n)([0-9]*)> $',buf)
        if match:
            return bytes(buf[:match.start()]).decode('utf-8','replace'),bool(match[1])
    raise ValueError('Result too large')

def serve(vm,image):
    key=secrets.token_hex(16).upper().encode('ascii')
    with socket.socket() as listener:
        listener.setsockopt(socket.SOL_SOCKET,socket.SO_REUSEADDR,1)
        listener.bind(('127.0.0.1',7048))
        listener.listen(1)
        listener.settimeout(300)
        child=subprocess.Popen([str(vm),'-i',str(image)],stdin=subprocess.PIPE,stdout=subprocess.PIPE,stderr=subprocess.STDOUT)
        try:
            read_prompt(child)
            print('Session key',key.decode(),flush=True)
            while True:
                conn,_=listener.accept()
                with conn:
                    conn.settimeout(5)
                    with conn.makefile('rb') as stream:
                        line=stream.readline(8193)
                    supplied,_,expr=line.rstrip(b'\r\n').partition(b' ')
                    if not secrets.compare_digest(key,supplied) or len(line)>8192 or not expr or expr.lstrip().startswith(b','):
                        conn.sendall(b'SESSION CLOSED\n')
                        return
                    if expr.strip()==b';quit':
                        conn.sendall(b'OK\n')
                        return
                    child.stdin.write(expr.decode('latin1').encode('utf-8')+b'\n')
                    child.stdin.flush()
                    answer,debug=read_prompt(child)
                    if debug:
                        child.stdin.write(b',reset\n')
                        child.stdin.flush()
                        read_prompt(child)
                    conn.sendall((answer+'\n').encode('latin1','backslashreplace'))
        finally:
            child.terminate()
            try:child.wait(timeout=2)
            except subprocess.TimeoutExpired:
                child.kill()
                child.wait()

if __name__=='__main__':
    if len(sys.argv)!=3:sys.exit('Usage: session.py /path/to/scheme48vm /path/to/scheme48.image')
    serve(*(Path(s).resolve(strict=True) for s in sys.argv[1:]))
