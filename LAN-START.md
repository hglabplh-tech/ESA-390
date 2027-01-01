# ESA/390 0.84.5 • LAN and MariaDB supplement

Install the full archive in a new application folder or overlay the patch on ESA845-RACF-Full.zip at the directory containing build.sh. Stop the old emulator normally and back up your state and external disks separately. Rebuild if you have an older target JAR. The target JAR takes priority.

    sh build.sh --build
    STATE="/absolute/path/to/your/existing/state"
    test -s "$STATE/cp.edn" && sh start.sh --state-dir "$STATE"

Use JDK 21. Stop this example instance before starting another against the same state. The VM format and EBCDIC default are unchanged.

## No database installed

The existing system works without MariaDB. No database or credentials are provisioned by ordinary startup. The same applies to the TLS launcher below. Install the database only on the emulator host when ready. An installed server alone does not grant SQL rights.

## One-time setup on the emulator Mac

On a fresh Homebrew installation run the following from the project directory. This step may install MariaDB, register its local service at login, create two database accounts and save private credentials in ~/.esa390/esawork-direct. The host account must be able to administer the local server. If MariaDB is already installed outside Homebrew, start that instance yourself and use the explicit bootstrap command below.

    sh guestdb-direct/setup-mac.sh

For an existing running local server requiring a DBA login, use this **instead**. Enter the password at the prompt.

    sh guestdb-direct/bootstrap.sh --protocol=socket -u root -p

Use the socket for the intended host instance. The bootstrap checks port 3306 and refuses existing esawork or esa_work/esa_ddl accounts. For another port set ESA_WORK_PORT for bootstrap. Keep ~/.esa390 private. Never distribute it. Do not expose port 3306 to clients. Restrict the database listener to loopback in the server configuration.

On the next normal start, start.sh finds WORK, loads LAB too if available, and makes the scoped administrator connection available to MAIN and previously permitted RACF users. Explicit ESA390_SQL_CONFIG or ESA390_MARIA_ADMIN settings take priority. ESA390_AUTO_DB=0 skips discovery. JDBC connections are opened on demand. A stopped server prevents SQL, not CP startup. The initial Homebrew service registration handles subsequent service launches. The scripts do not start an unidentified database or try default passwords.

After IPL, as MAIN at CMS complete the initial database creation and verify it.

    EXEC DBALL
    EXEC DBTEST
    MARIA
    SELECT CURRENT_USER(), VERSION()
    SHOW TABLES FROM esawork
    ;QUIT

The WORK application alias permits MAIN, HGLABPLH, ABBY, S48DEV and TOLL. Each needs its own VM account. The separate esa_ddl account manages esawork only. See [RACF delegation](ADMIN-GUIDE.md) and [MariaDB details](guestdb-direct/README.md). Full server administration needs a suitable separately supplied account. LAN terminal → guest login → guest REXX or application → emulator JDBC → 127.0.0.1 on the emulator host. No MariaDB driver, port or database password is needed on users' computers.

## LAN terminals

The separate client uses the project's 3270 screen and keyboard protocol over TCP with mutual TLS. Generic TN3270/TN3270E programs cannot use this broker. A 24×80 screen, colors, keyboard mapping and status information use the same terminal code as the host. A client certificate authenticates the workstation. Each user still logs in to the guest.

Use one private identity per workstation and a separate server identity. Install a JDK 21 with java and keytool and provide openssl. Commands assume macOS or Linux. Use a stable LAN IPv4 address or a DNS name resolving to it. Replace 192.168.1.20 everywhere with your actual host address. Use the same name on the client as in the certificate. If testing both roles on one machine set ESA3270_HOME to a different absolute directory for each role.

1. On the host, from the project root:

       sh lan/identity.sh server 192.168.1.20

2. On each workstation, from the unpacked client ZIP:

       sh identity.sh client workstation01

3. Exchange only the two public identity.cer files from ~/.esa3270, renaming them to distinguish the owners. Verify the SHA-256 fingerprints through a separate trusted channel before accepting. Keep identity.p12, peers.p12 and store.pass private. On the server:

       sh lan/identity.sh trust workstation01 /absolute/path/workstation01.cer

   On the client:

       sh identity.sh trust emulator /absolute/path/server.cer

4. Start the server once. If it is already running with the correct TLS stores, go directly to the operator command. Otherwise shut it down normally first.

       sh start-lan.sh "$STATE"

5. At the operator console, power on and IPL as usual. While logged out of all guest accounts on this operator console, issue:

       POWER ON
       IPL 249
       NET3270 START 3270 192.168.1.20
       NET3270 STATUS

   Bind a real LAN interface. Restrict incoming TCP 3270 and 5001–5061 to the intended LAN. The broker assigns a free session port and a one-use ticket. NET3270 STOP disconnects network terminals. Save guest work first. Reopen the listener after each IPL as needed. Restart the Java process after trust-store changes. Remove an untrusted client with keytool -delete -alias workstation01 -keystore "$HOME/.esa3270/peers.p12" -storepass:file "$HOME/.esa3270/store.pass" and restart. Renew certificates before their 365-day expiry.

6. On each workstation:

       sh connect.sh 192.168.1.20 3270

The program needs no VM state or full emulator JAR. Rebuild the client from the full source distribution with python3 lan/build.py after rebuilding the host. The client JAR includes the Clojure runtime, UI and transport. To run locally against an explicitly started plaintext loopback broker, java -jar lan/ESA3270.jar 127.0.0.1 3270 suffices. Use the TLS launcher for LAN use.
