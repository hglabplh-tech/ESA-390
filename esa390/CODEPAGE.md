# CP code pages and UTF-8 files • 0.81.3

## First start

CP037 is the default when the CP directory has no code page setting.
The operating system locale never selects the guest code page.
The terminal accepts only single-byte EBCDIC. UTF-8 is a host and file
encoding. There is no UTF-8 terminal mode.

As MAIN or an account with the operator role, enter these commands.

    CP QUERY CODEPAGE LIST
    CP QUERY CODEPAGE
    CP SET CODEPAGE CP1141
    CP QUERY CODEPAGE

The last command shows CODEPAGE CP037 ACTIVE - NEXT START CP1141 on a fresh
installation. Shut down the emulator normally and reopen the same state
directory. Logging off one user does not restart CP. Check again with
CP Q CODEPAGE. The response should now be CODEPAGE CP1141 ACTIVE.

Any logged-on CP user may query the setting. CP persists a validated
selection in cp.edn. An invalid or unauthorized request leaves it unchanged.
Use CP SET CODEPAGE CP037 to cancel a pending change on a CP037 host or to
return to the default on the next boot. Each JVM uses one active page.
Use separate JVMs for concurrent machines with different active pages.

Names are case insensitive. Numeric operands remain valid.

| Operand | Intended use | Hex bytes of Ä and [ |
|---|---|---|
| CP037 (037 or 37) | Default US/Canada EBCDIC | 63 BA |
| CP273 (273) | German EBCDIC | 4A 63 |
| CP1141 (1141) | German EBCDIC with euro | 4A 63 |
| CP1047 (1047) | Open Systems EBCDIC | 63 AD |

## Follow one record through XEDIT

With page 1141 active, create a file on a writable CMS disk.

    XEDIT EURO DATA A (UTF8
    I Ä€
    FILE
    TYPE EURO DATA A

A new file without the UTF8 option uses EBCDIC. Existing files retain
their encoding. Open an existing UTF-8 file with XEDIT EURO DATA A.
Use UTF8 or UTF-8 only when creating a file. The option does not change
the CP default. Record lengths in the editor count guest positions.

The two characters occupy two 3270 cells. Their guest bytes are 4A 9F.
The CMS file payload contains five UTF-8 bytes, C3 84 E2 82 AC. The CPFS
container holds the payload as Base64 with a UTF-8 tag. Loading decodes the
payload and checks the result through the active EBCDIC page. Saving
validates that page before encoding the guest text in UTF-8. Java strings
are the internal bridge. A failed conversion stops before publication.

## Host file transfer

Use the host transfer console, with a writable CMS disk A and unused
destination names. Replace the sample paths with paths on your computer.

    UPLOAD SOURCE DATA A UTF8 "/tmp/source.txt"
    DOWNLOAD SOURCE DATA A UTF-8 "/tmp/copy.txt"
    DOWNLOAD SOURCE DATA A RAW "/tmp/payload.bin"

UTF8 and UTF-8 are aliases. The upload expects valid UTF-8 without a BOM
and rejects characters outside the active page. A file containing a euro
sign saved under 1141 cannot be opened through a CP037 guest. You can
still download the original bytes with RAW or download the text as UTF8.
The transfer path reads the tagged member independently of guest display.
Never use a text mode for a binary program or object deck.

AUTO and TEXT keep their original CP037 text conversion. TEXT273 uses
CP273. Host text consoles use UTF-8. The GUI accepts Unicode key events
and converts input into EBCDIC cells. Use matching 0.81.3 clients and
servers for non-default displays.

## Compatibility and scope

- Existing tagged CMS files keep their code page. Untagged legacy strings
  remain readable. New CMS WRITE and XEDIT text uses the active EBCDIC
  page unless UTF8 storage was explicitly requested.
- Existing compiled panel streams and untagged hex streams use CP037.
  New streams compiled on other pages identify their page in the header.
- REXX character conversions, assembler character constants, CMS service
  text, MVS and VSE console output, and FORTRAN character codes use the
  active page. The C runtime retains a single-byte text interface, using
  Latin-9 for the euro on 1141 and Latin-1 otherwise. C binary I/O is
  independent of the terminal.
- UTF8 file creation applies to CMS CPFS. MVS and VSE disk formats, VSAM,
  object decks, tape, TCP and existing binary layouts are unchanged.
  Reassemble programs with page-sensitive literals after changing pages.
- Preserve a backup of the stopped state directory before upgrading.
  Earlier releases cannot interpret all new member and panel tags.
  Returning to CP037 alone does not transcode previously stored files.

See [file transfer](TRANSFER.md), [XEDIT](XEDIT.md) and
[building the emulator](BUILD.md). The regression examples are in
[test/esa390/codepage_test.clj](test/esa390/codepage_test.clj).

## Brackets in XEDIT

All four EBCDIC pages contain square brackets and braces. The terminal
uses the character produced by the operating system. On a German Mac
keyboard, Option+5, Option+6, Option+8 and Option+9 normally produce
`[`, `]`, `{` and `}`. A German Windows layout uses AltGr+8, AltGr+9,
AltGr+7 and AltGr+0 respectively. Select the matching keyboard layout
in the operating system. Changing CP CODEPAGE never remaps physical keys.

Test the sequence `{]}[` in a plain text editor first. Then type it in
an XEDIT data row, press Enter, issue FILE and check the result with TYPE.
If the character does not appear in the host editor, check the host layout.
If it disappears only in XEDIT, check which JAR both terminals are running.
If the text changes only after import, check the source encoding and file tag.

The regression test sends synthetic key events through terminal-key and
XEDIT. A physical keyboard and the window manager still need a local check.

## Convert an existing CMS text file

Use two complete file IDs. Choose a new output name or another writable
disk. The following commands create a German EBCDIC copy and then a UTF-8 copy.

    ICONV TEST C A GERMAN C A (FROMCODE IBM-037 TOCODE IBM-273
    ICONV GERMAN C A EXPORT C A (FROMCODE CP273 TOCODE UTF-8

Both options are mandatory. Either order works. When an option is repeated,
the last value wins. Use IBM-037, IBM-273, IBM-1047, IBM-1141, their CP or
numeric equivalents, or UTF-8 (UTF8). The terminal page stays unchanged.
The UTF-8 option applies only to file storage.

Each ID needs a name, type and single disk letter. Substitution (=),
wildcards, in-place conversion and replacing an existing target are disabled.
For tagged files FROMCODE must match the saved encoding. For legacy text
the emulator checks that the original characters fit FROMCODE, because
the original bytes are unavailable. A failed conversion creates no output.
The new file uses RECFM V. LRECL counts the longest logical line in guest
positions, with a minimum of one. Blank records and final newlines survive.

To check the conversion, run TYPE GERMAN C A and compare it with TYPE TEST C A.
For a negative test repeat the first command. Expect Target exists.
The automated iconv-files test also compares actual bytes.

Reference: [IBM z/VM iconv utility](https://www.ibm.com/docs/en/zvm/7.3.0?topic=utilities-iconv-utility).
