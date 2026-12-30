# ESA390 0.32.0 · CMS tape drive 181

Mount a local unwrapped HET file in a logged-in CMS console. The path is the rest of the line, with spaces allowed and without quotes. On macOS use an absolute path. The file stays on the host. Mounting reads the first block for validation and leaves the drive at beginning of tape.

    TAPE MOUNT /Users/harry/Downloads/demo.het
    TAPE STATUS
    TAPE READ
    TAPE FSF
    TAPE READ ZBLOCK BIN A
    DOWNLOAD ZBLOCK BIN A BINARY /Users/harry/Downloads/zblock.bin
    TAPE REWIND
    TAPE UNLOAD

The included examples/demo.het is a synthetic fixture. The first record consists of two chunks forming ABCD. FSF crosses the first mark. ZBLOCK receives 100 Z bytes. The third file contains 128 B bytes compressed with BZIP2. Two marks follow.

| Command | Effect |
|---|---|
| TAPE MOUNT path | Replace this session's drive after checking the first record. Only a local console may supply a path. |
| TAPE STATUS | Show device, file number starting at 1, blocks consumed in this file and next byte offset. |
| TAPE READ | Consume a block, report its length and preview the first 64 bytes in hexadecimal. |
| TAPE READ name type mode | Copy one complete block into a new CMS binary file. Existing targets are protected. |
| TAPE FSR | Skip one record or mark. |
| TAPE FSF | Move past the next mark or stop at physical end of tape. |
| TAPE REWIND | Set file 1, block 0, byte offset 0. |
| TAPE UNLOAD | Remove the session mount. Logoff also clears it. |

RC 0 indicates success. RC 4 means a mark was crossed, including by FSF. RC 8 indicates physical end of tape. Marks and end of tape create no disk file. A read or CMS write failure preserves the previous position. READ preserves binary records including EBCDIC and labels. It does not interpret CMS TAPE DUMP archives, merge files or convert labels. REXX can issue ADDRESS CMS 'TAPE READ DATA BIN A' after mounting.

The host I/O controller opens the image read-only for each operation and checks size and timestamp. Keep the image unchanged until unload. Six-byte headers carry little-endian lengths. The reader assembles segments and supports plain and zlib data, including the Bus-Tech compression flag. BZIP2 requires /usr/bin/bzip2. Both compressed and expanded records are limited to 2 MiB. No tape writes or physical channel emulation are provided.

Format reference: Hercules hetlib.h, https://fossies.org/linux/hyperion/hetlib.h

## HETUNZIP EXEC (0.33.0)

After TAPE MOUNT run EXEC HETUNZIP A. The EXEC rewinds and calls TAPE EXTRACT T1 BIN A, then T2, T3 and so on. EXTRACT concatenates the raw blocks up to the next mark. A second consecutive mark or physical end without data returns RC 4 to the EXEC, which exits successfully. Labels remain separate tape files. The EXEC does not parse CMS DUMP metadata or restore record boundaries. Existing files are protected. On error earlier files remain, and the drive stays at the start of the failed file. Use TAPE EXTRACT NEW BIN B to retry. The per-file upper bound is 3145719 bytes before Base64 and available disk capacity may be smaller.

[Documentation index](DOCUMENTATION.md) · [Source index](SOURCES.md)

## Named CMS members in 0.83.7

The [CMSHET1 installer](SCHEME48-837.md) adds TAPE UNPACK for an archive prepared by [compress.py](scheme48/compress.py). It does not interpret IBM TAPE DUMP or unrelated tapes. All other tape commands keep their previous meaning.

    TAPE MOUNT /absolute/path/ESA837-Scheme48.het
    TAPE UNPACK A (CHECK
    TAPE UNPACK A
    TAPE UNLOAD

Use a new empty disk for the test. CHECK validates the directory, every SHA-256, UTF-8 text, binary lengths, the final tape mark, free capacity, write access and name conflicts. It reports remaining serialized bytes. It does not change the tape position or write to disk. The install rereads the tape from its beginning, repeats validation, and commits all selected files in one alternate CPFS generation. A conflict with even one existing target rejects the selection. Text records become directly usable CMS members. Binary data stays in an ESABIN1 envelope. CMS creates timestamps on installation. Tape archives do not preserve old timestamps or record attributes.

The optional TEXT and BINARY selectors can distribute the archive across disks. CHECK goes last. The tape is read from the beginning for every call.

    TAPE UNPACK A (TEXT CHECK
    TAPE UNPACK B (BINARY CHECK
    TAPE UNPACK A (TEXT
    TAPE UNPACK B (BINARY

CMSHET1 uses a UTF-8-compatible ASCII first tape file with a magic line and one FN FT TEXT-or-BINARY length sha256 record per member. Each member is one tape file in directory order, terminated by a mark. A final mark ends the archive. Expansion is limited to 512 members, 16 MiB total, and 3145719 bytes per member. CPFS still has its own capacity. Checksums detect corruption. Only mount trusted releases.
