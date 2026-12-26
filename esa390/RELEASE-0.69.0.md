# ESA/390 0.69.0 — TCP/IP

Cumulative release from 0.68.0.

* Real outbound TCP socket device, with explicit operator endpoint allowlist, limits and invocation cleanup.
* REXX ADDRESS TCPIP, text/hex sends and receives, named return stems and independent RC.
* C stdio TCPIP:IPv4:port device in r+ or r+b mode.
* TCPIP pipeline stage with LF record framing and response collection.
* TCPDEMO C/EXEC, TCPIP.md and local echo integration tests.

Disabled by default; IPv4 TCP client only. See [TCPIP.md](TCPIP.md) before enabling. No native IBM TCP/IP stack, TLS or inbound server is provided.

Build with `sh build.sh --offline`. Fresh JAR and SHA256SUMS included.
