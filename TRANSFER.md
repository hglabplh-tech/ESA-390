# ESA/390 0.82.3 • Local file transfer

See [ADDRESS HOST](HOST.md) for the separate, restricted CMS REXX interface added in 0.82.0.

[CP code pages and UTF-8 file storage](CODEPAGE.md)

Use Java 17+ on the Mac that runs the emulator. These commands connect the local filesystem to the logged-in CMS user's accessed CPFS disks. This feature does not connect to a remote mainframe or implement IND$FILE.

## Desktop

1. Launch ESA390-0.82.3.jar, POWER ON, IPL 249 and LOGIN MAIN. Set PASSWORD MAIN first on a new lab.
2. Select UPLOAD and choose a Mac file. Review the suggested CMS name, type and mode. Names and types have up to eight characters. The suggested name may be shortened. Use A for the default 191 disk. Choose the transfer format and confirm. Existing CMS targets require confirmation.
3. For DOWNLOAD, choose a CMS member and transfer format, then a **new** Mac filename. Existing local files are never replaced.
4. Save an open XEDIT buffer before downloading. The transfer reads the saved file. Reopen after replacing an open member. Use RELOAD to refresh preloaded XEDIT macros.

## Console

Use the local ES/9000 console or the trusted operator console. Start in text mode with java -jar ESA390-0.82.3.jar --text. Enter the commands after login. The 3270 guest command line, REXX and guest SVCs have no access to these Mac path commands.

~~~text
FILELIST A
UPLOAD SAMPLE EXEC A TEXT "~/Documents/Sample program.rexx"
EXEC SAMPLE
DOWNLOAD SAMPLE EXEC A TEXT ~/Downloads/Sample-copy.rexx
UPLOAD CLIENT PANEL A TEXT REPLACE ~/Documents/Client.panel
PANELC CLIENT A
UPLOAD NAMES DATA A TEXT273 ~/Documents/Namen.txt
DOWNLOAD NAMES DATA A TEXT ~/Downloads/Namen.txt
UPLOAD SOURCE ASSEMBLE A ASCII ~/Documents/source.asm
DOWNLOAD SOURCE ASSEMBLE A ASCII ~/Downloads/source.asm
DOWNLOAD SOURCE ASSEMBLE A RAW ~/Downloads/source.ebc
UPLOAD OBJ TEXT A DECK ~/Documents/OBJ.TEXT
UPLOAD PHOTO BIN A BINARY ~/Pictures/example.png
DOWNLOAD PHOTO BIN A AUTO ~/Downloads/example.png
~~~

Syntax is UPLOAD or DOWNLOAD followed by CMS name, type, accessed mode, optional transfer format and local path. REPLACE is an optional upload-only argument after the format. The path is the rest of the line. Use double quotes or an absolute path for ambiguous names. Leading ~/ expands to the Java user's home. No shell is invoked.

## Encoding

| Mode | Upload | Download |
|---|---|---|
| AUTO | Default. Valid UTF-8 without NUL becomes CP037. A TEXT file starting with 02 hex is treated as an object deck. Other input is binary | Host text to UTF-8. Binary and deck data to original bytes |
| UTF8 or UTF-8 | Explicit UTF-8 storage with strict guest page validation | Tagged text to UTF-8 |
| TEXT | UTF-8 to EBCDIC CP037 | Recorded EBCDIC code page to UTF-8 |
| TEXT273 | UTF-8 to German EBCDIC CP273 | Same as TEXT |
| ASCII | Strict US-ASCII to CP037 | Strict US-ASCII from the recorded code page |
| ASCII273 | Strict US-ASCII to CP273 | Same as ASCII |
| RAW | Unavailable | Exact stored bytes of a transferred text member |
| BINARY | Preserve all bytes | Restore binary payload |
| DECK | Validate FB80 object cards and store as CMS TEXT | Restore the raw object deck |

Use BINARY explicitly for arbitrary binary formats. Automatic detection cannot identify all byte sequences. The transfer preserves whitespace, CR and LF. There is no implicit normalization or padding. Unrepresentable text fails instead of substituting characters. ASCII is a strict seven-bit encoding. Choose TEXT for German umlauts, TEXT273 for German host encoding, or BINARY to archive other character sets. UTF-8 text with a BOM should be saved without the BOM before conversion.

## Implementation and limits

Uploaded text is stored in the project's CPFS container as Base64 of the EBCDIC or explicitly requested UTF-8 bytes plus a code-page tag. CMS reads decode the payload and subsequent text writes, including XEDIT SAVE, preserve the storage encoding. Existing plain string members remain readable. Their UTF-8 and ASCII exports work, but they have no raw EBCDIC representation until re-uploaded in text mode. Older emulator releases do not understand these new tagged members. Back up your VM directory before going back to an older version.

The transfer limit is 4 MiB before encoding. CPFS disk capacity is generally lower, particularly on the example 191 disk. Base64 requires about one third extra space. The disk uses two generations. A failed capacity check leaves the previous generation readable. Downloads use a temporary file in the destination directory and a move without replacement.

The regression suite in test/esa390/transfer_test.clj covers exact CP037 byte values before and after XEDIT SAVE, CP273, strict ASCII, invalid input, Unicode filenames, binary data, empty files, decks, overwrite protection, capacity and guest isolation.

[Documentation index](DOCUMENTATION.md) · [Source index](SOURCES.md)
