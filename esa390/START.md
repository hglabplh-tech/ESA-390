# ES/9000 local lab · 0.65.0

## Starting installed guests at CP IPL

Install the reviewed [SYSPROF sample](CMS/SYSPROF.EXEC) on MAIN D.
The profile can issue `ADDRESS CP 'AUTOLOG MVSG TSO'` and
`ADDRESS CP 'AUTOLOG VSE'`. See the [0.82.4 command guide](README-0.82.4.md) before restarting CP.

[CMS, CP and MVS command lines](COMMAND-LINES.md) · [Command index](COMMAND-INDEX.md)

[Editor, session ports and portable images](RELEASE-0.51.md)

[Swing terminal, sign-on, commands and full-screen editing](CMS-GRID.md)

[Build and launch](BUILD.md) · [MVS installation, IPL, jobs and SVCs](MVS/README.md)
[MVS user administration and TSO logon](MVS/TSO.md)


[EPROP, SMSG and MSG ALL](EPROP.md) · [Permissions](PRIVILEGES.md) · [I/O-Threads](IO-SYSLOG.md)


[Operator and windows](WINDOWS.md) · [I/O and SYSLOG](IO-SYSLOG.md) · [CP privileges](PRIVILEGES.md)

See [maintenance guide](MAINTENANCE.md) and [CICS commands](CICS/COMMANDS.md). Recompile existing CICS phases.
Start with [the 0.23.0 installation and CICS walkthrough](QUICKSTART-0.23.md).
Read [TRANSFER.md](TRANSFER.md) for UPLOAD and DOWNLOAD between your Mac and CMS.
Read [PANEL and STREAM](PANEL-STREAM.md) for the panel compiler, decoder and examples.
See [Launcher and REXX panels](REXX-3270.md) for java -jar startup and A-disk macros.
See [XEDIT.md](XEDIT.md) for the full-screen editor, prefix commands and REXX macros.

Run from the extracted esa390 folder with JDK 17+ and Clojure CLI. With Leiningen, use lein test and lein run -m esa390.es9000 cp-home. The Complete ZIP includes the historical corpus. Both ZIPs have identical runtime sources, local IPL disk and samples.

```sh
sh build-java.sh
clojure -M -m esa390.core-test
clojure -M -m esa390.es9000 cp-home
```

For a text console append --text. Use a real terminal for hidden password prompts. The Swing console is an original local operator interface, not a reconstruction of a specific IBM panel. POWER OFF and SYSTEM RESET close running sessions and discard volatile state. Use an isolated directory for the walkthrough. First run requires an initial password for each account, 12 to 512 characters. No password is distributed. On an existing older directory run INSTALL DEFAULTS once in the trusted esa390.console if neither account exists. Names already present are never silently promoted.

```text
POWER ON
SYSTEM RESET
IPL 249
STATUS
PASSWORD OPERATOR
PASSWORD MAIN
LOGIN MAIN
CP MSG OPERATOR QUERY NAMES
EXEC TOTAL 2 3 4
REXX COUNT 5
RUNASM FORTRAN
PANEL
```

In PANEL enter a name and press Enter. Press PF3 and enter RESULT at the console. SCREEN opens a CMS command panel. SCREEN GUEST reattaches to a running guest screen. Then try the transactions on a new directory.

```text
CICSDEMO SAVE
CICSDEMO SHOW
CICSDEMO AREA
CICSDEMO FAIL
CICSDEMO STATUS
CICSDEMO DEMO
```

Finish DEMO with PF3 before starting another transaction on that terminal. Use RESULT for its outcome. SHOW opens a display containing 0001HARRY GLAB. The KSDS is in cp-home/cics.img. Repeating SAVE after a successful insert returns 14. FAIL deliberately returns 12. See [CICS/README.md](CICS/README.md) for all statements and limits. End the session with LOGOFF then POWER OFF.

## IPL path

native/cp249.ckd is a small local CKD volume. Cylinder zero, head zero, record one has key IPL1, an eight-byte EC-mode PSW, a chained READ DATA to X'400' and a NOP. The second record has key IPL2 and 144 bytes containing the assembled native/ipl.asm bootstrap. esa390.ipl validates the keys, CCW chain, length, entry and instructions. It decodes absolute LA and private SVC 243 from the loaded bytes and calls the existing interpreter. A valid startup request activates the local CP. Use (esa390.ipl/build! "new.ckd") to create another disk at a new path. This is a fixed bootstrap for this VM. It cannot load arbitrary IBM systems or emulate the physical microcode console. SYSTEM.md describes the independent VM/370 Hercules path. It requires separate disk downloads. No historical IBM OS is bundled.

## CMS languages and binary programs

Read [CMS-0.14.md](CMS-0.14.md) for the new lab, scripts, language selection, supported PARSE templates, file commands, address environments, profile startup and module loader. After LOGIN the LOAD command belongs to CMS. Before LOGIN, LOAD 249 is the local IPL operation.

The EXEC 2 and REXX implementations are original project code. The shared assembler engine is src/esa390/cms/interpreter.asm. The EXEC 2 path uses the older record compiler and arithmetic dispatch. The REXX path dispatches a clause through private SVC 236 to the Clojure runtime. Neither engine includes a historical IBM interpreter.

Further reading: [IBM EXEC 2 reference, April 1982](https://ftp3.us.freebsd.org/pub/misc/bitsavers/pdf/ibm/370/VM_SP/Release_2_Jun82/SC24-5219-1_VM_SP_EXEC_2_Rel_2_Reference_Apr82.pdf), [REXX history](https://www.ibm.com/support/pages/zvm/history/timeline.html), [CMS-370-BREXX](https://github.com/adesutherland/CMS-370-BREXX) and [IPL records](https://bitsavers.org/pdf/ibm/370/DSF/GC35-0033-5_Device_Support_Facilities_Users_Guide_and_Reference_4.0_May81.pdf#page=93).

## 3270 and assembler

The implementation lives in esa390.subsystem3270. esa390.terminal preserves older entry points. The CP and CICS paths share the same SVC implementation. See PANELS.md for macros, buffer layout and enabled commands. An application can construct a panel from field descriptions, write its stream, then decode a reply by logical field name.

```clojure
(require '[esa390.subsystem3270 :as t])
(def form (t/build-panel [{:row 1 :col 2 :width 24 :text "CUSTOMER"}
                          {:row 4 :col 2 :width 16 :id :name :input true :cursor true}]))
(def screen (-> (t/blank) (t/write-stream (:stream form))
                (t/type-text "HARRY") (t/press :enter)))
(t/panel-result form (:reply screen))
```

Use examples/panel.asm for COPY PANEL, PWRITE and PWAIT. CICS/programs/panel.asm uses EXEC CICS SEND and RECEIVE. The local 3278-2 model is suitable for panel programs. It does not cover every extended order, partition, color or TN3270E function. The images native/Console.png and native/Panel.png were rendered from the actual Swing components offscreen using examples/console_preview.clj.

[Documentation index](DOCUMENTATION.md) · [Source index](SOURCES.md)
