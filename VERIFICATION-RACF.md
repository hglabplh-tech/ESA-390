# ESA/390 0.84.5 • RACF, recovery and system settings

Base archive ESA845-MariaDB-Full.zip. This is a supplemental build. The state version and disk formats are unchanged. Install using [the administration guide](ADMIN-GUIDE.md). Keep your own cp.edn and all disk files outside the distribution. No live user privileges were modified.

## Release checks

JDK 21 on Linux, sh build.sh --build from a clean application tree. AOT and JAR verification passed. The root JAR matches the build output. An earlier development run was invalidated when its JAR was replaced during testing. The results here come from a separate final tree with an unchanged JAR.

| Check | Result |
|---|---|
| 59 Clojure test namespaces across 5 JVMs with graphical desktops | 272 tests, 11,037 assertions, 0 failures, 0 errors |
| Shard totals (tests / assertions) | 45 / 950, 32 / 982, 60 / 7031, 65 / 1330, 70 / 744 |
| regression837.sh graphics | GUI release/help, FILELIST Robot, five foreground windows and concurrent logons passed |
| regression837.sh compiler and tape | Both returned zero |
| labs/845/check.clj and labs/845/cics.clj | Existing RACF persistence and MVS/VSE CICS installation passed |
| labs/delegation/cics.clj | Linked HIUSER from both jobs, exercised CMS and local grants, CEDA denial, revoke, separate HELO execution |
| labs/delegation/reset.clj | CMS password replacement, sole TSO SPECIAL recovery, preservation of identity, old sessions denied, VSE password reset and restart checks passed |
| labs/delegation/maria.clj | Live disposable MariaDB on loopback. DBALL denied before grant, successful after grant, next SQL statement blocked after revoke with SQLSTATE 42501. MAIN remained authorized |
| labs/delegation/clock.clj | SET and QUERY aliases, denied changes, invalid zone, Berlin winter/summer offsets, status clock, HOST and persistence passed |
| labs/delegation/world.clj | 604 Java IDs validated and 31 representative cities set via CP |
| Website | 107 internal link and image references checked under es-390. Root project link checked separately |

The graphical FILELIST test emitted a controller port 5001 SocketException during the run, with all five FILELIST assertions successful. The stale-login test deliberately supplies an invalid panel. Tests used disposable states, Linux virtual displays and Java Robot. No macOS hardware, personal disks, live MariaDB installation or deployed GitHub Pages site was tested. The emulator implements selected RACF and VSE concepts. It does not provide complete SAF, BSM or per-terminal CICS security.
