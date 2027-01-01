# ESA3270 client for macOS and Linux

Install a Java 21 JDK (java and keytool) and openssl. Run commands in the directory containing ESA3270.jar. This terminal uses the ESA/390 project protocol over TCP. It is not a TN3270E client. Use a distinct private identity for each workstation.

1. Run once, choosing your own workstation name.

       sh identity.sh client workstation01

2. Send only ~/.esa3270/identity.cer to the emulator operator. Do not send the password or either .p12 file. Receive the operator's public server certificate, compare the SHA-256 fingerprint independently, and approve the import if it matches.

       sh identity.sh trust emulator /absolute/path/server.cer

3. After the operator trusts your certificate, connect. Replace the sample address with the exact server address or DNS name in its certificate.

       sh connect.sh 192.168.1.20 3270

4. Use your normal guest login. The workstation requires neither a VM disk nor database credentials. Save work and log off before closing the terminal. The operator must allow TCP 3270 and the assigned session ports (default 5001–5061).

The installer does not contain user credentials. The key store, password and trust store are created locally in ~/.esa3270. Renew certificates before the 365-day expiry. The server-side instructions are in LAN-START.md in the full distribution. Client source and the offline rebuild recipe are in lan/ in that distribution.
