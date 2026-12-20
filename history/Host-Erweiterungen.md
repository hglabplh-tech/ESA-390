# ESA/390 – Hostdaten, Adressen und Object Decks

## Einstieg

Unter Clojure 1.11.1 im Projektverzeichnis ausführen.

```sh
lein test
lein run -m esa390.emit examples/host.asm DEMO examples/host.obj
```

Der Assembler verarbeitet Makros vor dem Parser. Dieser liefert für noch offene Befehle Maps mit :op und :operands. Der Literalpool ersetzt Literale durch interne Symbole. Der erste Durchlauf reserviert Platz und merkt sich die jeweils gültigen Basisregister. Der zweite löst diese Stellen und die Adresskonstanten auf. Erst danach schreibt der Emitter das Deck. Für Makros den Quelltext direkt an assemble oder emit übergeben.

| Namespace unter esa390 | Aufgabe |
|---|---|
| floating-point | Dezimaltext, IBM-HFP-Bytes und numerische Clojure-Werte |
| address-resolution | Symbole, Basiswahl, Vorwärtsziele und relative Sprünge |
| literal-pools | Literale sammeln, pro Pool zusammenfassen und ausgeben |
| relocations | Adressfelder reservieren, korrigieren und RLD-Einträge bestimmen |
| linkage | SD, ER, WX, LD, TXT, RLD und END als 80-Byte-Karten |
| macros | Makros, Parameter, bedingte Expansion und COPY |
| controls | Kanalbefehlswörter, PUSH/POP, PRINT und MNOTE |
| assembly | Zusammenführung der Durchläufe und austauschbare Hooks |

## Gleitkomma im Speicher und in der VM

```clojure
(require '[esa390.floating-point :as fp] '[esa390.assembly :as a]
         '[esa390.interpreter :as vm] '[esa390.object-deck :as obj])
(def program (a/assemble (slurp "examples/host.asm")))
(def cpu (assoc (vm/initial-state) :memory (:bytes program)))
(obj/hex (fp/encode :E "1.5"))            ; "41 18 00 00"
(fp/decode [0x41 0x18 0 0])                ; 1.5M
(vm/read-floating cpu 16 :E)               ; Float 1.5
(vm/read-floating cpu (get-in program [:symbols :VALUE]) :D) ; Double -2.5
```

Für den Host gilt die hexadezimale IBM-Darstellung. E/EH belegen 4, D/DH 8 und L/LH 16 Bytes. Das erste Byte enthält das Vorzeichen und den um 64 verschobenen Exponenten. Die Mantisse hat 24, 56 oder 112 Bits. L speichert zwei Hälften mit je 56 Mantissenbits. Bei normalisierten Werten entspricht der Betrag dem ganzzahligen Mantissenwert geteilt durch 2 hoch Mantissenbreite, multipliziert mit 16 hoch Exponent. Für 1,5 ist das 0,18 hexadezimal mal 16 hoch 1.

Der Encoder normalisiert mit BigDecimal und rundet den Betrag bei halben Schritten auf (HALF_UP). Er unterstützt natürliche Längen ohne explizite HLASM-Rundungs- oder Skalierungsmodifikatoren. Null wird als Nullbytes geschrieben. Die Rückwandlung erwartet reguläre HFP-Werte und validiert bei L den zweiten Exponenten nicht. Für exakte Weiterverarbeitung fp/decode verwenden. Float und Double können Präzision verlieren. Bei E kann auch ein Überlauf nach Unendlich oder ein Unterlauf zu null auftreten. Das Laden ins Gleitkommaregister und die Rechenbefehle bleiben in den offenen Handlern.

### Eigene Funktionen einhängen

```clojure
(defn mein-encoder [{:keys [type value]}]
  (fp/encode type value)) ; hier eigene Umwandlung für einen einzelnen Wert
(a/assemble "DC E'1.5'" {:data-hooks {:E mein-encoder}})

(defn exakt [memory address type]
  (fp/decode (subvec memory address (+ address (fp/sizes type)))))
(vm/read-floating (assoc cpu :read-hfp exakt) 16 :E) ; BigDecimal
```

Das Beispiel examples/float_macro.asm definiert FLOAT als eigenes Makro. Die IBM-Datendefinition erfolgt mit DC. DS reserviert Platz.

## Adressierung, Pools und Linkage

USING und DROP verwalten Basisannahmen. Bei mehreren passenden Registern gewinnt die kleinste nichtnegative Distanz bis 4095, bei Gleichstand die höhere Registernummer. Die Annahmen laden kein CPU-Register. DSECT-Felder sind an ihre eigene Basis gebunden. Die VM verwendet weiterhin IR-Indizes. :locations enthält die zugehörigen Byteadressen. Code und Daten können durch Ausrichtung und Pools getrennt sein.

Gleiche Literaltexte werden bis LTORG oder END einmal gespeichert. Ohne END wird am Quelltextende abgeschlossen. Die vereinfachte Sortierung erfolgt nach natürlicher Ausrichtung, der Pool beginnt auf einer Doppelwortgrenze. Ein Sprung über eingebettete Daten muss im Quelltext stehen.

| Offset in host.asm | Inhalt |
|---|---|
| 0, 4, 8 | LE, LD und B mit R12 als Basis |
| 16 | E-Literal 1,5 |
| 24 | VALUE als D-Konstante −2,5 |
| 32 | A(VALUE) mit lokalem RLD-Verweis |
| 36 | V(OTHER) mit externem RLD-Verweis |
| 40 | DONE und BR 14 |

Das Beispieldeck umfasst drei ESD-Karten, TXT, RLD und END. OTHER muss beim Binden bereitgestellt werden. EXTRN und WXTRN deklarieren externe Namen. ENTRY veröffentlicht lokale Codeabschnittssymbole. END kann einen geraden Einstieg im Abschnitt angeben. A, Y und V erzeugen Adressfelder. Für absolute Zahlen entfällt die Relokation. Die aktuelle Ausgabe unterstützt positive Relokationen von 1 bis 4 Bytes und eine ladbare CSECT. Kein Binder oder Loader ist enthalten.

## Weitere Direktiven und Grenzen

- MACRO/MEND, MEXIT, Positions- und Schlüsselparameter, AIF mit einem Vergleich, AGO, ANOP, lokale und globale skalare Variablen. SETA unterstützt Summen und Differenzen, SETB 0 oder 1, SETC Text. Globale Werte gelten je Assemblierung. COPY erhält Texte über die Option `{:copies {"NAME" "DC F'1'"}}`. Keine vollständige HLASM-Makrosprache.
- CCW und CCW0 schreiben Format 0, CCW1 Format 1. PUSH und POP sichern USING oder PRINT. MNOTE bricht ab Stufe 8 ab. Druckoptionen sind Metadaten.
- Symbolische Maschinenoperanden dürfen vorwärts verweisen. EQU, ORG und USING benötigen bereits bekannte Werte. Ausdrücke sind auf Symbol, Stern oder Dezimalzahl mit optionalem numerischen Offset beschränkt. Keine allgemeine Ausdrucksalgebra oder rückwärts gerichtetes ORG.
- RSECT, LOCTR, COM, DXD, OPSYN, ICTL, ISEQ, REPRO, ALIAS, CNTRL und PUNCH bleiben registrierte Erweiterungspunkte. Ohne eigenen Handler melden sie einen Fehler. Keine zertifizierte HLASM-Kompatibilität. Kein Test mit IBM-Binder oder realem Host.

## Nachweise

Die Tests in test/esa390/core_test.clj prüfen unter anderem bekannte HFP-Bytefolgen, die Exponenten −64 bis 63 mit einer Testmantisse je Breite, beide Arten von RLD-Verweisen, Poolgrenzen, DSECT, Makros und CCW. Sie bilden keine vollständige Prüfung aller Rundungsfälle.

- [IBM HLASM Language Reference – Gleitkomma](https://publibz.boulder.ibm.com/epubs/pdf/asmr1022.pdf#page=171)
- [IBM – HFP-Darstellung](https://www.ibm.com/docs/en/hla-and-tf/1.6.0?topic=lq-representation-hexadecimal-floating-point)
- [IBM – LTORG und Literalpools](https://publibz.boulder.ibm.com/epubs/pdf/asmr1022.pdf#page=84)
- [IBM – CCW0 und CCW1](https://publib.boulder.ibm.com/epubs/pdf/asmr1010.pdf#page=136)
- [IBM – Object Module Input Records](https://publibz.boulder.ibm.com/epubs/pdf/iea2b221.pdf)
