# Verification • ESA/390 0.84.5 LAN supplement

Baseline ESA845-RACF-Full.zip. Rebuilt with sh build.sh --build on Linux, JDK 21. Same guest format. No user state, credentials or private keys in the distribution.

- Port 5001 closing test held a real controller reply until after Swing disposal. The original JAR reported four SocketExceptions in four attempts. The fixed JAR drained all four. An ordinary baseline Robot run alone did not reproduce the intermittent fault. No controller exception filter was added.
- The socket owner now completes a pending exchange before closing. A three-second watchdog releases stalled connections. Unexpected I/O errors can still be logged.
- 59 test namespaces in five JVMs with graphical desktops. Shards passed 45/950, 32/982, 60/7031, 65/1331 and 70/744 tests/assertions. Total 272 tests and 11,038 assertions, no failures or errors.
- regression837.sh graphics, compiler and tape passed. FILELIST Robot passed six assertions on three separate runs. No SocketException or EOFException in the regression logs. Five foreground windows passed 21 assertions. Concurrent logon passed 30 assertions.
- Built upstream Scheme 48 and ran regression837.sh scheme48 with that build. Independent MAIN and HGLABPLH sessions, denial of OTHER, 93 restored members, compiled module and 42/120 results passed.
- Separate terminal JAR launched against the real Java controller with two disposable TLS identities, forced TLS on loopback, ticket handoff, screen polling and Robot PF7. An independent no-database text startup reached CP READY and started, queried and stopped the TLS listener.
- Verified fresh local database bootstrap against an isolated MariaDB server on port 33920. The automatic environment loaded WORK and scoped administration. CMS DBALL, DBTEST, transactions, HGLABPLH grant/revocation and host index verification passed.
- The LAN and database launchers were tested separately from the main regression. No physical LAN, Homebrew installation, personal VM disks or real customer database tested. The separate Lisp teaching example passed all ten CMS expressions, including a recursive LABEL example.
