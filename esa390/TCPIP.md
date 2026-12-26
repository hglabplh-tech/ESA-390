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

## IBM REXX SOCKET API compatibility (0.71.0)

The z/VM REXX/VM Reference, chapter 15, describes SOCKET as a function
returning a blank-delimited result whose first token is the operation return
code. This is separate from the REXX host-command RC. ESA390 now implements
an outbound subset of that interface in CMS and TSO, sharing the existing
operator allowlist and real TCP driver. Existing ADDRESS TCPIP programs are
unchanged. Use the function return value, not RC, to check a SOCKET call.

| Subfunction | Accepted operands | Successful result |
| --- | --- | --- |
| INITIALIZE | name [, maxdesc [, TCPIP]] | 0 name maxdesc TCPIP |
| SOCKET | [AF_INET [, SOCK_STREAM [, IPPROTO_TCP]]] | 0 descriptor |
| CONNECT | descriptor, 'AF_INET port IPv4' | 0 |
| SETSOCKOPT | descriptor, SOL_SOCKET, SO_ASCII, ON or OFF | 0 |
| GETSOCKOPT | descriptor, SOL_SOCKET, SO_ASCII | 0 ON or 0 OFF |
| SEND / WRITE | descriptor, data [, flags] | 0 bytes-sent |
| RECV / READ | descriptor [, maxlength [, flags]] | 0 byte-count data |
| SHUTDOWN | descriptor, 1 | 0 |
| CLOSE | descriptor | 0 |
| TERMINATE | none | 0 |

STREAM and TCP are aliases for SOCK_STREAM and IPPROTO_TCP. Flags are
restricted to the empty string or zero, maxdesc 1–8 (default 8), default
receive size 4096. One socket set per EXEC; descriptors are private.
SO_ASCII ON translates guest text to ISO-8859-1; OFF (default) represents
raw Cp037 guest bytes. A receive count of zero means peer EOF, not failure.
For binary data use explicit length handling: PARSE VALUE can remove
separator whitespace; use SUBSTR of the returned string after its
first two tokens if leading/trailing whitespace is significant.
Unauthorized endpoints return 13 EACCES; invalid operands return 22
EINVAL; timeouts return 60 ETIMEDOUT. The error strings are a limited
mapping, not the whole IBM error table. Closing or terminating releases
resources; EXEC exit cleans up even on failure.

Examples (full loop and error checks in [SOCKDEMO EXEC](CMS/SOCKDEMO.EXEC)):

```rexx
parse value socket('INITIALIZE','CLIENT',4) with r set limit stack
if r <> 0 then exit r
parse value socket('SOCKET','AF_INET','SOCK_STREAM','TCP') with r fd
if r <> 0 then exit r
r = socket('SETSOCKOPT',fd,'SOL_SOCKET','SO_ASCII','ON')
r = socket('CONNECT',fd,'AF_INET 7000 127.0.0.1')
if word(r,1) <> 0 then exit word(r,1)
parse value socket('SEND',fd,'hello') with r size
if r <> 0 then exit r
r = socket('SHUTDOWN',fd,1)
parse value socket('RECV',fd,4096) with r size data
say data
r = socket('CLOSE',fd)
r = socket('TERMINATE')
```

The example shows one receive for clarity; applications must loop
until their protocol is complete. IBM TCPCLIENT uses a host and port
operand; ESA390 accepts the numeric IPv4 form:

```text
PIPE LITERAL hello | TCPCLIENT 127.0.0.1 7000 TCPIP TCP | CONSOLE
```

This stage uses ESA390's existing LF-record/half-close exchange, not the
full IBM streaming TCPCLIENT dispatcher. It does not expose server
TCPLISTEN/TCPDATA, DNS, IPv6, UDP, TLS or socket set switching. Those
are later compatibility work, not simulated success. The C FILE device
above is an ESA390 extension; the IBM descriptor-based C sockets API
is a separate interface and is not yet implemented.

### IBM references

- [z/VM 7.2 REXX/VM Reference, SC24-6314, chapter 15 and chapter 16](https://www.ibm.com/support/pages/zvm/library/720pdfs/72631401.pdf#page=246)
- [z/OS REXX socket function format and return values](https://www.ibm.com/docs/en/zos/3.1.0?topic=overview-format-rexx-socket-function-return-values)
- [IBM REXX and pipeline socket training, slides 23–24](https://www.ibm.com/support/pages/zvm/events/2006-v28.pdf#page=12)
- [IBM TCP/IP Programmer's Reference, C Sockets API](https://publibfp.boulder.ibm.com/epubs/pdf/hcsk6b30.pdf)
- [IBM CMS Pipelines publications](https://www.ibm.com/support/pages/zvm/pipelines/index.html)
