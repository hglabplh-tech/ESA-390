# HTTP client for ESA/390 0.83.2

[Installation](README-0.83.2.md) · [TCP/IP policy](TCPIP.md)

All six languages and the CMS PIPE source use esa390.c.WebRequest. Java
HttpClient provides HTTP/1.1 and HTTP/2. Flupke provides HTTP/3 using Kwik
over QUIC and UDP. The adapters share numeric IPv4 endpoint admission with
the TCP device. They do not consume guest socket handles. This is an outbound
HTTP text client. Direct single-stream QUIC is also available. An HTTP server, browser features and
arbitrary binary downloads are outside this interface.

## Operator configuration

Set the environment before launching the machine. The following endpoints
are for the local test peers. Replace them with your own approved addresses.
Both allowlists apply to HTTP/3. Neither permits wildcards, DNS names or
implicit access to other ports. The permissions apply to the entire VM.

    export ESA390_TCPIP_ALLOWED=127.0.0.1:17441,127.0.0.1:17442,127.0.0.1:17443,127.0.0.1:17444
    export ESA390_QUIC_ALLOWED=127.0.0.1:17443,127.0.0.1:17444
    java -jar ESA390-0.83.2.jar --state-dir "$STATE"

JVM properties esa390.tcpip.allow and esa390.quic.allow take precedence.
Use HTTPS for confidential data. Certificates must chain to a trusted issuer.
For the numeric local test peer, Kwik required a matching DNS SAN in addition
to the IP SAN. The regression creates a temporary certificate with both names
and a private trust store. Certificate verification remains enabled.

## Request format

    version method absolute-URL [UTF-8-text]

Versions are 1.1, 2 or 2.0, and 3 or 3.0. Use https for version 3.
The HTTP/2 client negotiates ALPN for HTTPS or requests an upgrade for
cleartext HTTP. A response on another version returns ERROR VERSION. A server
might already have processed the request, so avoid automatic retries of writes.
Supported methods are GET, HEAD, PUT, POST, PATCH, DELETE and OPTIONS.
Methods are uppercase. Percent-encode spaces in URLs. A request body is a
single text argument after the URL. Outer whitespace is stripped.
The maximum URL is 4096 characters. The request and response bodies each
have a 65536-byte ceiling. Eight operations can run concurrently in the
shared pool. The caller waits at most 12 seconds. Transport work can take
longer to clean up. Redirects are not followed. No custom header API is provided.

Success returns a line such as HTTP/3 200 and the response text. A server
status of 404 or 500 is a valid response. Check it explicitly. A client error
starts with ERROR. Fixed-size guest fields can truncate results. Java reads
strict UTF-8. Use characters representable by the selected guest code page.
The 3270 and guest code page defaults are unchanged.

## Language interfaces

| Caller | Interface |
|---|---|
| C90 | int webreq(const char *request, char *reply, int capacity) |
| PL/I | reply = WEBREQ(request) |
| FORTRAN | CALL WEBREQ(REQUEST,REPLY) |
| COBOL | CALL 'WEBREQ' USING REQUEST REPLY |
| Assembler | SVC 202 WEBREQ with an extended argument list |
| REXX | ADDRESS TCPIP 'HTTP version method url' |
| CMS PIPE | PIPE HTTP version method url followed by a consumer |

C returns 16 on invalid call arguments and 34 for a short buffer.
A C or assembler RC of zero means the response string was delivered.
Inspect that string for transport errors. REXX sets RC 8 for client errors.
The PIPE stage rejects upstream data. All working examples are under guest/http.
Compile and run after copying them to a scratch A disk with unused file IDs.

    CC WEBC A
    CRUN WEBC A
    FORTVS WEBF A
    RUN WEBF
    PLI WEBPLI A (BOTH
    RUN WEBPLI
    COBOL WEBCOB A
    RUN WEBCOB
    ASSEMBLE WEBASM
    RUN WEBASM
    EXEC WEBRX
    PIPE HTTP 3 GET https://127.0.0.1:17443/ | CONSOLE

For assembler, R0 points to the extended list, R1 to the token list with
the high byte set to 01, R2 to the output area and R3 to its byte capacity
(1 through 65536). R15 receives the service RC. RC 28 indicates a size or
range error. Use a valid writable area. The response is EBCDIC and padded
with blanks. WEBASM.ASSEMBLE compares the initial HTTP status.

## Direct QUIC exchanges

The same WEBREQ adapters accept these alternative request strings.

    QUIC echo 127.0.0.1:17444 hello1
    QUICHEX echo 127.0.0.1:17444 0001ff

The first operand after QUIC or QUICHEX is the ALPN identifier agreed with
the remote application. The echo test protocol is private to the lab. Each
call opens one verified Kwik connection and one bidirectional stream. It sends
the payload, finishes the sending side, reads through the peer's FIN, then
closes the connection. A successful response begins with QUIC OK. The next
line contains UTF-8 text or hexadecimal bytes. Use QUICHEX to preserve
leading and trailing whitespace, null bytes or arbitrary binary data. The
65536-byte ceiling applies to decoded bytes. Allow room for twice that length
in hex mode. Guest language and terminal field limits may be smaller.
Persistent streams, datagrams and listening sockets are outside this interface.

    /* REXX */
    address TCPIP 'QUIC echo 127.0.0.1:17444 hello1'
    say 'RC =' rc

    PIPE QUICHEX echo 127.0.0.1:17444 0001ff | CONSOLE

The standalone WEBREQ examples under guest/http use the same call signatures
for both transports. For Assembler update ARGS, the expected status and the
comparison length together. The regression does this for the second pass.

## Reproduce the checks

Use a Python environment containing h2 and aioquic. The run used h2 4.4.1
and aioquic 1.10.0. Install OpenSSL and a JDK with keytool. Leave loopback
ports 17441 and 17442 TCP and 17443 and 17444 UDP free.

    sh verification/web832.sh

The six languages and PIPE run HTTP/1.1 GET, direct QUIC echo and HTTPS GET with
HTTP/2 and HTTP/3. The tests check disabled endpoints and invalid URLs.
Other methods and large streaming workloads were not covered.

## Third-party components

runtime/http contains separate Maven Central binaries, source JARs, POMs,
checksums and license files. Keep them together when redistributing.
Kwik 0.13, Flupke 0.9.6, Agent15 4.0 and QPack 2.1 use LGPL v3. HKDF
2.0.0 uses Apache 2.0 and the SipHash repackaging 2.0.1 uses MIT.
The Java libraries can be replaced independently. The application's
offline builder copies the provider binaries into target/runtime/http.
Flupke declares Kwik 0.12.3. This release tested it with 0.13.
