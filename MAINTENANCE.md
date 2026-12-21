# ESA390 0.31.0 · Guide to further development

[EPROP, SMSG and MSG ALL](EPROP.md) · [Permissions](PRIVILEGES.md) · [I/O-Threads](IO-SYSLOG.md)


[Operator and windows](WINDOWS.md) · [I/O and SYSLOG](IO-SYSLOG.md) · [CP privileges](PRIVILEGES.md)


Version 0.24 introduces the new CICS services. 0.25 also contains source comments, function descriptions and verifiable documentation rules. Save the CP directory turned off before an update. Retranslate all installed CICS phases because each phase contains its own kernel. Die [initial setup](QUICKSTART-0.23.md) It is still valid with the new JAR name.

## Which file do I need to change?

| Task | Entry | Important borderline |
|---|---|---|
| New Mnemonic | [Instructions](src/esa390/Instructions.clj), [Opcodes](src/esa390/opcodes.clj), [Formats](src/esa390/formats.clj) | Pars recognition alone does not yet provide binary coding. The way back in [CMS-Decoder](src/esa390/cms/decode.clj) check. |
| Object maps and linkers | [Specification and example](docs/OBJECT-DECK.md) | The machine format, the cards and the CMS module are three separate layers. |
| Executing machine command | [Dispatch](src/esa390/dispatch.clj), [Handler](src/esa390/handlers.clj), [CC](src/esa390/cc.clj), [PSW](src/esa390/PSW.clj) | A trader gets CPU and IR. Machine/step requires a machine adapter. CC over the PSW atom. |
| Supervisor call | [SVC](src/esa390/svc.clj), [VSE-Supervisor](src/esa390/vse/supervisor.clj) | The table installed for the guest has priority. An entry in the standard catalog can be a stub. |
| New CP or CMS commands | [Startup console](src/esa390/es9000.clj), [CP](src/esa390/cp.clj), [CMS disks](src/esa390/cms/disks.clj) | Authentication and write protection are maintained even during REXX calls. Publish changes to the CP directory via commit!. |
| REXX and XEDIT | [Runtime](src/esa390/rexx/runtime.clj), [Editor](src/esa390/xedit/host.clj), [File list](src/esa390/xedit/filelist.clj) | FILELIST.EXEC loads FLINIT.XEDIT. FLACT.XEDIT processes the specified line. Macros that have already been installed are spared when they are installed again. |
| Panel and keyboard | [Panel-Stream](src/esa390/panel_stream.clj), [3270](src/esa390/subsystem3270.clj) | Translate changes to CLIENT.PANEL with PANELC CLIENT A. Subsequently, the affected CICS phases are re-binded. |
| Disk access | [Java-DASD](java/esa390/dasd), [Clojure-Adapter](src/esa390/dasd.clj), [VSAM](src/esa390/vsam.clj) | Use open volumes with-open. The formats used by the emulator are different. |
| CICS | [Commands and memory layout](CICS/COMMANDS.md), [Translator](CICS/src/cics/translate.clj), [Kernel](CICS/kernel), [Session](CICS/src/cics/session.clj) | The regional blockade protects common sides. Do not wait for terminal input under held lock. |

## Complete own EXEC-CICS statement

1. In the translator, explicitly specify the permitted operands. Reject unknown, duplicate and missing operands, and incorrect lengths.
2. In [resources.asm](CICS/kernel/resources.asm) branch by resource class. Check the resource name against the table before accessing it and prove the authorization via AUTH.
3. For synchronized changes, use the private side. [sync.asm](CICS/kernel/sync.asm) publishes it at COMMIT or discards it at BACKOUT. The administrative file buttons, on the other hand, apply immediately to the region.
4. When a layout change is made [layout.py](CICS/layout.py) edit and run it again with Python 3. Take over the generated copybooks and layout.edn together. The absolute offsets in the assembler and in [region.clj](CICS/src/cics/region.clj) Check separately.
5. Positive case, wrong permission, locked resource, rollback and shared tasks in [region_test.clj](CICS/test/cics/region_test.clj) check. Covers the installation path [cics_install_test.clj](test/esa390/cics_install_test.clj) ab.

## Source conventions

Between two blocks of definition, two empty lines remain. An introductory comment belongs to the following block. The first line describes the file. The description of a function follows behind its name and before the first list of parameters. The metadata belongs to the symbol. An example of a pure auxiliary function follows.

```clojure
(defn ^{:static true :edit "2026-12-20"} card-offset
  "Convert a one-based card number to a byte offset."
  [n]
  (* 80 (dec n)))
```

The :edit field contains the date of the last editorial edit. :static is a project feature for fixed vars. This does not mean purity or a guarantee of direct JVM calls. Dynamic bonds such as *io* remain overwritten with :dynamic true and :static false. For documentation in the REPL, use clojure.repl/doc and the keys :doc, :arglists, :static and :edit of meta on the var.

## Executable examples and fixed data formats

The card formats and panel data are documented separately so that no additional comment lines end up as input in the guest.

| Example | Purpose |
|---|---|
| [CICBUILD](VSE/CICBUILD.JCL) | Translates CICPAN with CICS option and stores the linked panel stream. |
| [COMPILE](VSE/COMPILE.JCL) and [RUNV](VSE/RUNV.JCL) | Install HELLOV and invoke the saved phase. |
| [COPYJOB](VSE/COPYJOB.JCL) and [FETCH](VSE/FETCH.JCL) | Create DEMO.OUTPUT and deliver the file to OUTPUT DATA A. RETURN is immediately behind JOB. |
| [VSJOB](VSE/VSJOB.JCL) | Set up the KSDS and run the sample access. Only use the plant once. |
| [CLIENT](CMS/CLIENT.PANEL) | NUMBER is numeric, CUSTOMER is the name field, STATUS is an output. The KEY lines assign AID keys to commands. |
| [JCL examples](examples) | mvs.jcl and vse.jcl show the two syntax variants. bind.jcl is intended for an external binder. |

## After a change

Working in the project directory with JDK 17 or newer and Leiningen.

```sh
python3 tools/check_docs.py
sh build-java.sh
lein test
lein uberjar
sh start.sh --text
```

For the isolated test of the delivered JAR without an existing CP directory, the following call is suitable.

```sh
java -Duser.home="$(mktemp -d)" -jar ESA390-0.50.0.jar --text
```

The examination of the documentation conventions records the top defn and defn forms as well as the distances of the definition blocks. It does not assess the technical correctness of the texts. Historical third-party sources and build editions are excluded from editing.

## Amendments 0.29 and 0.30

[HostIO.java](java/esa390/dasd/HostIO.java) sets the order per open device channel. The completion of an order releases the next work. The [I/O-Test](test/esa390/host_io_test.clj) Checks separate thread identities, Java 21 support, error forwarding, and FIFO.

When changing the permissions, the direct route, MSG OPERATOR and [EPROP](EPROP.md) separately checked. The [EPROP-Test](test/esa390/eprop_test.clj) contains a self-written WHO EXEC and a rejected attempt to grant full rights. The [documentation checker](tools/check_docs.py) In addition, it controls the local markdown file references and the Javadoc comments of public methods of the I/O controller. Technical statements and external URLs must still be checked manually.
