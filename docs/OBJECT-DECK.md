# Vom Quelltext zum Objektdeck

Diese Spezifikation beschreibt das im Projekt erzeugte klassische OBJ-Teilformat. Die Spaltennummern unten beginnen bei **1**. Clojure-Vektoren und die Offsets im Python-Prüfer beginnen bei **0**. Die Differenz ist beim Ändern der Kartenfelder entscheidend.

## Wo Änderungen hingehören

1. [assembly.clj](../src/esa390/assembly.clj) expandiert Makros und OPSYN. Der Parser liefert IR-Zeilen. Die Abschnittsverwaltung trennt ausführbare Abschnitte von DSECTs. Der Assembler sammelt Symbole, offene Adressen, Relokationen und den Eintrittspunkt.
2. [object_deck.clj](../src/esa390/object_deck.clj) prüft Mnemonic, Format und Opcode vor der Bytecodierung. Für LR 3,5 ergeben sich X'18' und X'35'. Das erste Register steht in den oberen vier Bits. Bei RX stehen Basisregister und zwölf Bit Verschiebung in den letzten zwei Bytes.
3. [linkage.clj](../src/esa390/linkage.clj) ordnet Abschnitten und externen Namen IDs zu. Erst nach Verkettung aller Karten erhalten sie durchgehende Sequenznummern. Der kürzere Pfad über object-deck/deck-bytes unterstützt nur einen Abschnitt ohne RLD.
4. [emit.clj](../src/esa390/emit.clj) gibt die Karten als byte[] oder Binärdatei aus. Keine Zeilenenden einfügen. Für einen Transfer den Binär- bzw. Deckmodus wählen.
5. [cms/module.clj](../src/esa390/cms/module.clj) liest die Karten und bindet Symbole. Die interne CMS-TEXT-Darstellung hat das Präfix ESATEXT1 gefolgt von Base64. Ein gebundenes MODULE trägt ESAMOD1, Einsprungadresse, Base64-Bild und Symbolzeilen. Diese beiden Container sind projektspezifisch.

## Kartenaufbau

80 Bytes je Karte, Füllbyte X'40', numerische Felder Big Endian. Textfelder verwenden Cp037. Die folgenden Felder hängen vom Kartentyp ab.

| Spalten | Länge | Verwendung |
|---|---:|---|
| 1 | 1 | X'02' |
| 2–4 | 3 | ESD, TXT, RLD oder END |
| 6–8 | 3 | TXT-Offset relativ zum Abschnitt oder END-Einsprungoffset |
| 11–12 | 2 | Nutzlänge von ESD, TXT oder RLD |
| 15–16 | 2 | ESD-ID, TXT-Abschnitt oder END-Einstiegsabschnitt. Bei einem ENTRY ohne eigene ID bleibt das Feld leer |
| 17–72 | 56 | Nutzdaten mit nachfolgender Füllung |
| 73–80 | 8 | Acht dezimale EBCDIC-Ziffern, beginnend bei 00000001 |

**ESD** enthält hier einen 16-Byte-Eintrag je Karte. Die Spalten 17–24 tragen den achtstelligen Namen. Spalte 25 enthält die Art (SD 0, ENTRY 1, EXTRN 2, COM 5, DXD 6, WXTRN 10). Danach folgen drei Adressbytes, ein Flagbyte und drei Bytes für Länge oder Bezug. ENTRY verweist auf den besitzenden Abschnitt.

**TXT** nimmt höchstens 56 Bytes auf. Ein 57-Byte-Abschnitt benötigt zwei Karten mit Offset 0 und 56 und Länge 56 und 1. Die letzte Karte darf keine Füllbytes in der Nutzlänge mitzählen. Ein Kartenwechsel ist keine Befehlsgrenze.

**RLD** enthält höchstens sieben acht Byte lange Einträge. Jeder Eintrag enthält Ziel-ID (2), Positions-ID (2), Flags (1) und Offset im zu ändernden Abschnitt (3). Das Flagbyte ergibt sich aus viermal der um eins verringerten Feldbreite, plus 16 für V oder 32 für Q und plus 2 bei Subtraktion. Siehe [relocations.clj](../src/esa390/relocations.clj). Eine falsche Positions-ID korrigiert den falschen Abschnitt, auch wenn der Symbolwert stimmt.

**END** bezeichnet den Abschnitt und den relativen Einsprung. Der Lader muss die Basis des bezeichneten Abschnitts berücksichtigen.

## Referenzfall und Fehlersuche

[examples/multi.asm](../examples/multi.asm) erzeugt sieben Karten mit zwei ESD-, zwei TXT-, zwei RLD- und einer END-Karte. MAIN enthält ab Offset 4 die Adresse von DATA. DATA enthält ab Offset 0 die Adresse MAIN+2. Der [unabhängige Prüfer](../examples/check_deck.py) platziert MAIN bei X'1000' und DATA bei X'2000'. Die korrigierten Vollworte müssen X'00002000' und X'00001002' enthalten.

Aus dem Projektverzeichnis mit dem mitgelieferten JAR prüfen. Das Referenzdeck bleibt dabei unverändert.

```sh
tmp=$(mktemp -d)
java -cp ESA390-0.32.0.jar:src clojure.main -m esa390.emit examples/multi.asm MAIN "$tmp/multi.obj"
cmp examples/multi.obj "$tmp/multi.obj"
cp examples/check_deck.py "$tmp/"
python3 "$tmp/check_deck.py"
```

Bei einer abweichenden Karte zunächst Sequenz und Länge, dann die Symbol-IDs und zuletzt den codierten Operanden prüfen. Die Tests unter [core_test.clj](../test/esa390/core_test.clj) decken auch die Übergänge zwischen IR und Maschinenbytes ab.
