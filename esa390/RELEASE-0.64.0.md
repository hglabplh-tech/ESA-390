# ESA/390 VM 0.64.0 — Full-screen FILELIST and CP user controls

Based on the complete [0.63.0 release](RELEASE-0.63.0.md), including the
user-supplied PANELS.md unchanged, named MVS IPC, C APIs, REXX stems and
the prior multi-session foreground routing correction.

- Interactive CMS FILELIST (FILE LIST/FL/FLST) opens the 3270 grid, with
  scrolling rows, protected filenames, prefix commands, command line,
  configurable PF keys and dynamic footer.
- PF5 opens the exact selected file in XEDIT and exit returns to FILELIST.
  PF7 erases the selected row subject to existing disk access rules.
  PageUp/PageDown scroll without invoking PF7. Prefix commands receive
  FN FT FM automatically; EXEC runs the exact selected EXEC disk member.
- CP LIST USERS, QUERY ONLINE and QUERY LOGGEDON/LOGGED ON aliases resolve
  to the existing privileged directory/online queries. FORCE USER retains
  the existing operator/scoped privilege checks and session cancellation.
- No changes to the persistent CP state or DASD formats. Programmatic
  FILELIST retains the existing plain-vector return to protect programs.

See [FILELIST.md](FILELIST.md), [CP.md](CP.md), [BUILD.md](BUILD.md) and
[documentation index](DOCUMENTATION.md).

## Verification

- Offline Java/Clojure AOT build succeeded (OpenJDK 21, existing Java 17
  bytecode-target compiler fallback). The updated FILELIST EXEC and FLINIT
  XEDIT resources match the executable JAR byte for byte.
- **135 tests discovered, 8,622 assertions, 0 failures, 0 errors** against the
  final executable. New tests exercise the full-screen grid, 42 rows across
  page boundaries, saved prefix drafts, PF reassignment and live footer,
  selected-row XEDIT/save/exit and ERASE, read-only and blank-row protection,
  exact EXEC mode and argument passing, program input/output with an
  independent active CP session, and CP directory/online/force authorization.
- Five physical TCP sessions and five local controller connections passed
  their existing regression checks, including XEDIT insert/overwrite,
  input isolation, background messages and password protection. The
  graphical five-window Robot test is explicitly skipped in headless mode.
  The controller and existing focus test source files remain unchanged.
  The grid publishes the next editor screen only when the pending editor
  key operation finishes, avoiding a race with input to the next screen.
- POWER ON, IPL 249, STATUS and POWER OFF succeeded from a fresh lab.
- Documentation audit: 158 source headers, 1,017 links across 68 guides,
  1,675 functions, 0 discrepancies. JavaDoc/API reference generation
  succeeded; HTML audit checked 198 pages and 9,355 local references,
  0 errors.
- All source files from the verified 0.63 distribution are retained,
  including byte-identical PANELS.md and the named MVS IPC implementation.
  Only the old executable JAR is replaced. SHA256SUMS regenerated.
