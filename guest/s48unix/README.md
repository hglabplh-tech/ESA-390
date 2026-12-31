# Scheme 48 guest compatibility headers

This optional CMS overlay targets the ESA390 C compiler. It leaves the original
Scheme 48 distribution, source decks and tape unchanged. The existing SCHEME48
command still uses the configured Scheme 48 service. This overlay does not
produce a standalone native Scheme 48 virtual machine.

## Run the example

Use a fresh development disk under MAIN. Transfer all H members in this folder,
CHEADERS.MAP and UXCHECK.C as text, using the extension as the CMS file type.
Do not replace an existing customized CHEADERS MAP. This copy includes the
original Scheme 48 mappings plus the new aliases and per-unit definitions.

    CC UXCHECK A (OBJECT MAP
    CLINK UXAPP A UXCHECK
    CRUN UXAPP A

Expect an epoch timestamp, S48 UNIX OK, and a guest log line. The test checks
the name MAIN. For another account change that expectation in your test copy.

For your own small program include "uxextra.h" once at the top of one C unit.
It contains guest code and includes its own declarations. Use OBJECT MAP
as above. Keep the calls using shared structures in that unit because this
linker can reject duplicate struct definitions across objects. Other standard
include paths are translated by CHEADERS MAP. For the Scheme 48 source probe,
also stage the original H members and C units from scheme48/deck. Keep the
separate file-port IO H off this disk. Scheme 48 already owns that name.

## Supported behavior

* UXEXTRA.H includes UXSYS.H and adds inet_pton and inet_ntop for AF_INET.
  Invalid dotted decimal input leaves the destination unchanged. IPv6 is
  unsupported. getgroups exposes the CMS group. getcwd uses the fixed A
  default of this example, independent of active disk assignments.
* gettimeofday with a null zone and time read CP QUERY TIME in UTC. Signed
  32-bit seconds limit the range to 1970 through January 2038.
* getlogin reports the current guest. User and group lookup expose one
  synthetic user and group with IDs 1000. These values confer no privileges.
* uname provides guest identification. fstat measures a seekable guest
  stream. It cannot reproduce a host inode or native permissions.
* opendir takes one uppercase CMS mode letter. readdir returns up to 128
  FILELIST rows truncated to 31 characters. Its entry is reused on the
  next call. Use rewinddir and closedir on the returned handle.
* openlog, setlogmask, syslog and closelog provide simple guest logging.
  Use syslog(LOG_INFO,"%s",message). This is a fixed three-argument function.
* The locale subset supports C. The headers include descriptor-set macros,
  wait status macros and byte-order helpers. Definitions for network structures,
  signals, polling, dynamic loading and regular expressions do not provide
  a Unix kernel, process control, socket stack, dynamic loader or regex engine.

## Reproduce from the full project root

    java -cp ESA390-0.83.8.jar:test:CICS/test clojure.main verification/s48unix838.clj
    java -cp ESA390-0.83.8.jar:test:CICS/test clojure.main verification/s48headers838.clj

The first command asserts successful execution and compares the clock against
the host. The second is a diagnostic probe. Read each compiler result and
the partial CLINK message even when the Java process exits successfully.

## Compile unix/fd-io.c on CMS

Use the complete overlay from this package, including CHEADERS MAP, UXTIME H
and UXPOLL H. The original Scheme 48 member is S48O002 C. With all original
headers and the overlay on a clean A disk, issue

    CC S48O002 A (OBJECT MAP

For a repeatable isolated check from the installation directory run

    java -cp ESA390-0.83.8.jar:test:CICS/test clojure.main verification/s48headers838.clj S48O002

The source uses alternate conditional branches to open a loop. With neither
poll nor select configured, the preprocessor removed the loop opening and
kept its closing brace. The original configuration template also undefines
HAVE_POLL and HAVE_POLL_H. CHEADERS MAP sets ESA_FD_POLL only for S48O002.
The sys/time.h adapter then selects the poll branch after configuration.
UXPOLL H supplies pollfd and event flags. The map provides EINTR, EAGAIN,
ENOMEM, O_NONBLOCK and F_GETFL for this unit.

S48O002 returned :ok in the isolated CMS test. A standalone CLINK reports
Missing main because this file is a library unit. The check requires successful object generation for every named unit. It
also prints a diagnostic link attempt. This object depends on other Scheme
48 objects and operating-system services. Guest descriptors do not implement
asynchronous poll or fcntl. Nonblocking open remains unsupported. A complete
event loop requires an additional runtime implementation.

## 0.83.8 GuestIO result

CMS produced 36 objects from 38 unmodified C files with the overlay. The
remaining diagnostics identify positions in the expanded token stream.

| CMS member | Upstream source | Diagnostic |
|---|---|---|
| S48V004 | free.c | Expected ; near Bigit (token 101) |
| S48O000 | unix/misc.c | Expected ) near ( (token 702) |

The Bigit declaration needs unsigned long long. Replacing it with a 32-bit
long would change arithmetic. CLINK on the 36 successful objects reported
a duplicate function near void at token 293439. No standalone module was
produced. Some upstream files represent alternative build choices. Linking
every successful object is a diagnostic, not a reconstruction of the Unix
Makefile. Use SCHEME48 EXEC for interactive work and CMS source files.
