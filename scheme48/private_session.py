"""Private, single-use Scheme 48 worker. See SCHEME48-AUTO.md."""
import runpy
import socket
import struct
import subprocess
import sys
import tempfile
from pathlib import Path

read_prompt = runpy.run_path(str(Path(__file__).with_name("session.py")))["read_prompt"]


def incomplete(text):
    """Recognize common multiline lists and strings. Scheme parses the form."""
    depth = 0
    quoted = False
    i = 0
    while i < len(text):
        c = text[i]
        if quoted and c == 92:
            i += 2
            continue
        if c == 34:
            quoted = not quoted
        elif not quoted:
            if text[i:i+2] == b"#\\":
                i += 3
                continue
            if c == 59:
                end = text.find(b"\n", i)
                if end < 0:
                    break
                i = end
            elif c == 40:
                depth += 1
            elif c == 41:
                depth -= 1
                if depth < 0:
                    return False
        i += 1
    return depth > 0 or quoted


def load_file(child, source):
    """Let the Scheme reader handle comments, multiline forms and errors."""
    with tempfile.TemporaryDirectory(prefix="s48-", dir="/tmp") as work:
        path = Path(work) / "program.scm"
        path.write_bytes(source)
        child.stdin.write(f",batch\n,load {path}\n,exit\n".encode("ascii"))
        child.stdin.close()
        # Drain incrementally to bound memory, including accidental output loops.
        import os
        import select
        import time
        deadline = time.monotonic() + 120
        result = bytearray()
        while True:
            left = deadline - time.monotonic()
            if left <= 0 or not select.select([child.stdout], [], [], left)[0]:
                return True, b"Scheme batch timed out"
            block = os.read(child.stdout.fileno(), 8192)
            if not block:
                break
            result.extend(block)
            if len(result) > 262144:
                return True, b"Scheme batch output exceeds 256 KiB"
        status = child.wait(timeout=2)
        data = bytes(result).removeprefix(b"will not prompt and will exit on errors\n")
        return status != 0, data or (b"Scheme load failed" if status else b"")


def main(vm, image, port):
    """Authenticate to the parent after the Scheme command processor starts."""
    key = sys.stdin.buffer.read(32)
    if len(key) != 32:
        raise ValueError("Missing handshake")
    with socket.create_connection(("127.0.0.1", int(port)), timeout=5) as conn:
        child = subprocess.Popen([vm, "-i", image], stdin=subprocess.PIPE,
                                 stdout=subprocess.PIPE, stderr=subprocess.STDOUT)
        try:
            read_prompt(child)
            conn.sendall(key)
            del key
            conn.settimeout(None)  # Interactive sessions can wait indefinitely for input.
            pending = b""
            with conn.makefile("rb") as stream:
                while True:
                    head = stream.read(4)
                    if len(head) != 4:
                        return
                    size, = struct.unpack("!i", head)
                    batch = size < 0
                    if batch:
                        size = ~size
                    if size > (4194304 if batch else 8192):
                        return
                    text = stream.read(size)
                    if len(text) != size:
                        return
                    if batch:
                        failed, data = load_file(child, text)
                        conn.sendall(struct.pack("!i", ~len(data) if failed else len(data)) + data)
                        return
                    if text.strip() == b";abort":
                        pending = b""
                        data = b"Input cleared."
                        conn.sendall(struct.pack("!I", len(data)) + data)
                        continue
                    if not pending and text.lstrip().startswith(b";"):
                        conn.sendall(struct.pack("!i", 0))
                        continue
                    text = pending + text
                    pending = b""
                    if len(text) > 65536:
                        data = b"Form too long. Input cleared."
                        conn.sendall(struct.pack("!I", len(data)) + data)
                        continue
                    if incomplete(text):
                        pending = text + b"\n"
                        data = b"Incomplete Scheme form. Continue typing or enter ;abort to clear."
                        conn.sendall(struct.pack("!I", len(data)) + data)
                        continue
                    child.stdin.write(text + b"\n")
                    child.stdin.flush()
                    answer, debug = read_prompt(child)
                    if debug:
                        child.stdin.write(b",reset\n")
                        child.stdin.flush()
                        read_prompt(child)
                    data = answer.encode("utf-8")
                    conn.sendall(struct.pack("!I", len(data)) + data)
        finally:
            child.terminate()
            try:
                child.wait(timeout=2)
            except subprocess.TimeoutExpired:
                child.kill()
                child.wait()


if __name__ == "__main__":
    try:
        main(*sys.argv[1:])
    except (TimeoutError, ConnectionError, EOFError):
        pass
