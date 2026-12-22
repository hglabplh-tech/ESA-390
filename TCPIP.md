# TCP/IP guest devices (0.69.0)

[CMS Pipelines](PIPE.md) · [C device guide](C-DEVICES.md) · [REXX return stems](REXX-RETURN.md)

This release implements real outbound TCP, not a TCP/IP stack emulation or raw IP. All guest interfaces share the host operator's allowlist. It is empty by default. Allow only endpoints that guests should be authorized to access.

## Operator configuration

```sh
ESA390_TCPIP_ALLOWED=127.0.0.1:7000,192.0.2.10:9000 sh start.sh
```

Alternatively use JVM property `-Desa390.tcpip.allow=127.0.0.1:7000` on the Java command line. The property overrides the environment. Numeric canonical IPv4 addresses and ports only; no DNS names, wildcard, IPv6, UDP, inbound listening or TLS. No guest can change the host allowlist. The example uses an existing local echo server on port 7000. The documentation-only 192.0.2.10 address is a placeholder for your actual service.

## CMS / TSO REXX

```rexx
address TCPIP 'CONNECT 127.0.0.1:7000' WITH OUTPUT STEM socket.
if rc <> 0 then exit rc
h = socket.1
address TCPIP 'SEND' h 'hello' WITH OUTPUT STEM amount.
address TCPIP 'RECV' h '5' WITH OUTPUT STEM reply.
say reply.1
address TCPIP 'CLOSE' h
```

| Command | Result |
| --- | --- |
| CONNECT IPv4:port | Local handle |
| SEND handle text | Number of bytes transmitted (no implicit newline) |
| SENDHEX handle hex | Binary send as hex |
| RECV handle [count] | Up to count bytes, default 4096 |
| RECVHEX handle [count] | Up to count bytes in hex |
| SHUTDOWN handle | Half-close output |
| CLOSE handle | Release socket |
| XFER IPv4:port [text] | Send one LF-terminated text record; half-close; read response records until EOF |

RC=0 success, RC=4 remote EOF on RECV, RC=8 error, RC=-3 unknown command. Normal REXX WITH OUTPUT STEM or SET RETURN DATA conventions apply. An operation's result is independent of RC. Text output follows the normal REXX line capture convention. Prefer HEX for arbitrary binary data, including newline and nulls. TCP is a byte stream, so callers must handle partial receives. All handles are closed upon EXEC exit even on error.

## C as a device

```c
#include <stdio.h>
int main(void) {
    FILE *net = fopen("TCPIP:127.0.0.1:7000", "r+b");
    char b[5];
    if (!net) return 8;
    if (fwrite("hello", 1, 5, net) != 5) { fclose(net); return 8; }
    if (fread(b, 1, 5, net) != 5) { fclose(net); return 8; }
    fclose(net);
    return 0;
}
```

The same `FILE` interface is available to guest C device drivers in CMS, MVS and VSE. Use r+ or r+b. Writes transmit immediately; fread, fgets, fgetc, fprintf and fwrite operate on the connection. No seek, ftell or fscanf. EOF and ferror are distinct. Do not rely on a remote peer to close after receiving data; design an application protocol with lengths or terminators. On an error check return values and ferror; use fclose. Invocation cleanup closes leftover sockets. TCP does not share the buffered CMS FILE backing store.

## CMS PIPE

```text
PIPE LITERAL hello | TCPIP 127.0.0.1:7000 | UPPER | CONSOLE
```

TCPIP sends each incoming record with LF, half-closes output and reads response lines until EOF. It can also be the first stage (empty request). The peer must close its sending side; a timeout aborts the pipeline otherwise.

## Limits and tests

64 concurrent host connections, 8 handles per REXX EXEC, 65,536 bytes per read/write call, 4 MiB each direction per connection, 3-second connect and I/O operation deadlines; PIPE exchange has a 10-second overall response budget (an outstanding read may add up to 3 seconds). Socket failure is reported rather than silently simulated. No raw sockets, host shell or guest access to Java socket instances.

`PANELDEMO` installs TCPDEMO C and TCPDEMO EXEC. Test against a controlled echo endpoint; edit their port and operator allowlist as needed. [TCP integration tests](test/esa390/tcpip_test.clj) create a real temporary loopback server and exercise CMS C, REXX, PIPE and admission denial.
