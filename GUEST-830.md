# Build an independent guest in assembler and C90

[Release guide](README-0.83.0.md)

The unit of installation is a separate 512-byte-block FBA image. A user logs on
to CP, boots a mapped image and runs the guest code in that user's VM.
The example requires no CMS files on that disk. The instruction decoder, device
backend, login and virtual memory remain emulator services. The interface below
is specific to the ESA390 teaching VM. It does not implement a hardware IPL
channel program, a real SVC interruption PSW or a full channel subsystem.

## First boot

Work in the application directory, using a fresh test state. The guest ZIP
includes images in images/. Alternatively build a new image from source.
The output path must be unused. Set STATE to your test VM state directory.

    java -cp ESA390-0.83.0.jar clojure.main tools/guest/boot.clj \
      "$STATE/SHELL.fba" guest/boot/CONSOLE.ASSEMBLE guest/boot/SHELL.C

With the VM stopped, register the new volume and enter the trusted CP console.
Choose a new volume ID, a new user and a free virtual address. Never format
a volume that already contains data. The example grants read access only.

    sh cli.sh REGISTER "$STATE" SHELL FBA "$STATE/SHELL.fba"
    sh cli.sh CONSOLE "$STATE"

Enter the following commands at the local console before logging on.

    CREATE USER IVORY 1M
    ASSIGN DISK IVORY 280 SHELL 2 4094 R
    LOGON IVORY

Complete the initial password prompts. Open a guest screen on a graphical
desktop and boot from the command console.

    SCREEN GUEST
    CP IPL 280

The screen displays EDU OS. Press Enter to redraw or PF3 to exit with RC 0.
The regression injects real terminal events through the VM terminal model.
The desktop Robot tests separately exercise the existing window system.
Use a dedicated user. IPL replaces the current virtual CPU and loaded program.
A missing signature or invalid length is rejected before that replacement.
An invalid instruction during execution can still stop the guest.

## How a guest defines SVC 202

Read guest/boot/CONSOLE.ASSEMBLE alongside guest/boot/SHELL.C. The entry
sets R11 to the assembler base and R12 to CMAIN. It installs a table with
a pointer at slot 202. The C program issues svc(202,0,0) for output and
svc(202,1,0) to wait for input. The assembler handler calls SVC 248 or 245.
It loads the first byte of the reply into R15 and executes SVC 236. The C
caller sees 243 for PF3 and 125 for Enter. This private 202 overrides the
CMS convention only inside this booted program.

| Service | Input | Effect |
|---|---|---|
| 235 | R1 points to 256 aligned big-endian fullwords | Install a live table. R1 zero disables it. |
| Guest SVC n | Table word at R1_table + 4*n | Zero selects the existing VM service. An even nonzero address branches into the loaded image. |
| 236 | R15 conventionally holds the result | Pop one continuation, restore the caller condition code and resume after the SVC. |
| 246 | R15 holds the exit status | Halt the program when this slot is unbound. |

Only 235 and 236 are reserved by the dispatch mechanism. A handler can
call other services up to 64 nested guest frames. It must preserve every
register promised by its own ABI. The VM saves the continuation and condition
code, not the general or floating-point registers. There is no implicit
privilege elevation. Bad vectors, excessive nesting and a return without a
caller stop execution. Each run starts with a fresh table binding.

For a second exercise build START.ASSEMBLE and SERVICE.C together. Slot 42
enters C, which calls the assembler handler at slot 43 to double 21. Both
handlers execute SVC 236. This demonstration deliberately terminates with
**RC 42**. The C handler returns its value in R0 by private convention.

## Device interface

All SVC numbers below are decimal. R0 is the byte count or buffer capacity
and R1 is a guest address. Use EBCDIC bytes for text. Device addresses
00C, 00D, 00E and 280 are hexadecimal. In the integer C backend write their
decimal equivalents 12, 13, 14 and 640.

| SVC | Registers and operation |
|---|---|
| 233 RDR | R2=12, R3=zero-based record number, R4=spool ID or 0 for the first available file. Returns size in R0 and selected ID in R4. Keep that ID on subsequent reads. |
| 233 PUN | R2=13, R3=0 appends 1–80 bytes. R3=1 closes and publishes the file. R3=2 discards unpublished records. |
| 233 PRT | R2=14 with the same operations, up to 132 bytes per record. |
| 244 | Read the current 3270 buffer. Provide ample capacity, e.g. 8192 bytes. |
| 245 | Wait for terminal input. The reply starts with the AID byte. |
| 248 | Write a 3270 command, WCC and orders directly from guest memory. |
| 249 | Poll and consume a pending reply. R15=4 means no reply. |
| 250 / 251 | Read / write a mapped disk. R2=device, R3=relative FBA block or cylinder, R4=head and R5=record for CKD. Use 512 bytes for FBA. Raw writes require RW and can destroy data. |
| 253 | Send a 3270 print stream to the virtual printer. |

SVC 233 returns R15=0 on success, 4 for no eligible record, 8 for a
short reader buffer with required size in R0, and 12 on device or record
errors. Successful close returns the record count in R0. Files follow
current routing, class, hold and copies. Up to 10,000 records may be staged
per device. Unclosed output is lost at exit. Reader access is a peek.
Held files and another user's reader are excluded. This spool service
converts through the existing text queues. It is not a binary card archive.
Device errors outside SVC 233 can raise a VM exception.

To test DEVICES.ASSEMBLE or DEVICES.C build each separately with the
packager above. Use a fresh private user with that image at 280 and no
pending input. Replace IVORY with the actual test ID.

    CP SPOOL PUN TO IVORY
    CP PUNCH ABC
    CP SPOOL PUN TO OFF
    CP IPL 280
    CP QUERY RDR
    CP QUERY PUN
    CP QUERY PRT

The reader retains ABC. The other queues receive one copy each.
The C example also reads its boot header and writes and reads the 3270.

## C90 machine operations and image format

The bootstrap compiler supports the project's integer subset of C90.
svc(n,r0,r1,...) accepts two through twelve register inputs, in order
through R11. Its expression value is R15. gpr(n) reads a literal register
number. peek32(address) and poke32(address,value) load and store one
guest fullword. Use aligned workspace outside the code and parameter list.
The compiler uses R2, R3 and R15 as temporaries. Read live registers before
other expressions can overwrite them. A C entry linked after assembler
requires R12 to point to CMAIN. The tool links one C main with zero or
more assembler decks. It does not supply a freestanding libc.

The packager writes a new 4096-block volume. The assigned extent begins
at physical block 2. Relative block 0 holds eight ASCII signature bytes
ESABOOT1, a four-byte unsigned big-endian image length and a four-byte
entry offset. Relative block 1 begins the absolute image loaded at zero.
R15 starts at the entry offset, R14 at the end and R1 at the CL8 parameter
list containing BOOT and the address. The binary execution limit is 100,000
instructions. Blocking input does not advance this counter. The snapshot
is suitable for short teaching systems. There is no guest scheduling,
asynchronous channel interruption or indefinite execution guarantee.

Run the four disposable tests with sh verification/boot830.sh.
