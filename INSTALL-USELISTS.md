# ESA390 0.82.4 cumulative HOST and panel package

[Assembler panels and REXX via CMS SVC 202](SVC202.md) includes the register table, LSTPUT, LSTOPEN, LSTGET and the LSTASM and LSTCALL examples.

Use one archive only. The full source archive includes a runnable root JAR. The cumulative patch overlays the project root containing Build.java and project.clj. It includes the directory query, list controls, HOST aliases, language interfaces and LSTPUT. It targets the FILELIST Verified v2 baseline on the 0.82.4 regression release. Back up local source changes before extracting. Never unpack into VM state.

On macOS or Linux, from the extracted project root, run one command with the existing state directory containing cp.edn.

```sh
sh start.sh --offline --state-dir "/absolute/path/to/your/vm-state"
```

This rebuilds once and launches the resulting target JAR. Keep the existing state arguments if previously configured. To skip building use java -jar ESA390-0.82.7.jar with the same arguments. No disk format conversion is needed. See [HOST.md](HOST.md) for automatic configuration adoption and alias permissions.

New labs include the samples. For an existing installation, log on to MAIN with a writable A disk and enter PANELDEMO LIST in the local ES/9000 console. This copies only missing examples from the JAR. Existing local edits are preserved. Check existing files separately when upgrading a customized sample. Then run the [LSTPUT examples](LIST-GUEST.md). EXEC USERDIR opens the directory browser. EXEC HOSTUSE requires configured SOURCES and BACKUP aliases. See [REXX-LISTS.md](REXX-LISTS.md) for the panel-only variants.
