# ESA390 0.31.0 · CMS and DOS/VSE

[OS macros and the ALGOL F compiler](OS-829.md) · [Conditional assembly](MACRO-828.md)

[Card layout and CDABS example](CARDS.md)

## CMS

Run PANELDEMO in a fresh lab to install ANSWER ASSEMBLE A. This command also refreshes other demo files. To keep your own versions, use a separate lab.

    ASSEMBLE ANSWER (BOTH OUTPUT TEST A
    LOAD TEST (IR START
    LOAD TEST (TEXT
    GENMOD MYANS
    MYANS

The sample returns 42 in R2 and zero in R15. GENMOD saves the currently loaded image. Entering MYANS starts it. Pick a name distinct from built-ins and EXEC files.

    ASSEMBLE name [ASSEMBLE mode] [(TEXT|TXT|IR|INTERPRETER|BOTH [OUTPUT name [mode]]]

The final parenthesis is optional. The default destination is A. The response lists the output file IDs. TEXT is the default relocatable deck. TXT produces the same format with file type TXT. BOTH writes TEXT and IR sequentially. The two writes are separate operations. IR and INTERPRETER write ESAIR1, an EDN vector containing a deck, offsets and instruction vectors for one self-contained section. LOAD validates IR against the binary decoder. Execution uses the saved vectors and decodes changed bytes on demand. GENMOD saves a binary MODULE even after LOAD with IR.

    ASSEMBLE FIRST
    ASSEMBLE OTHER
    LOAD FIRST OTHER
    GENMOD COMBINED
    START *
    COMBINED

Put the main deck first. Its END defines the default entry. START symbol selects an exported symbol for that invocation. LOAD resolves references and applies relocation before GENMOD. File lookup prefers TEXT over TXT per input. Select a type explicitly via (TXT or (TEXT. LOAD name (IR selects one IR file. Append START within the same option list for immediate execution. See docs/OBJECT-DECK.md for FB80 and ESATEXT1.

## VSE batch

    // JOB BUILD
    // EXEC ASSEMBLY,SOURCE=HELLOV
    // EXEC LNKEDT,PHASE=GREET
    // EXEC GREET
    /&

The SOURCE and PHASE operands are emulator syntax. ASSEMBLY reads a CMS ASSEMBLE member and queues its object deck in job memory. Multiple ASSEMBLY steps can precede LNKEDT. LNKEDT binds them in order, validates the entry, installs the phase in the job library and clears the queue. Without PHASE it uses the first member name. A job publishes the library only on RC 0. Unlinked decks expire at job end. EXEC cannot start a pending member. The older combined ASSEMBLY,SOURCE=name,PHASE=name runs both steps internally. Direct source fallback also links before execution. CICS retains its separate translator and runtime.

Use VSEDEMO and SUBMIT COMPILE JCL A TO VSE with an installed VSE service. The included VSE/COMPILE.JCL builds HELLOV and VCOPY. SUBMIT RUNV JCL A TO VSE runs HELLOV later.

[Documentation index](DOCUMENTATION.md) · [Source index](SOURCES.md)
