"""Read the same KSDS from a non-JVM language. Run from the project root."""
import subprocess
import sys
key = "0001".encode("cp037").hex()
line = subprocess.check_output(["java", "-cp", "target/classes", "esa390.dasd.VsamCli",
                                sys.argv[1], "DEMO.CLIENTS", "get", key], text=True)
address, key_hex, record_hex = line.strip().split("\t")
assert key_hex == key
print(bytes.fromhex(record_hex).decode("cp037").rstrip())
