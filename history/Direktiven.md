Aktuelle Funktionen und Grenzen stehen in [Host-Erweiterungen.md](Host-Erweiterungen.md).

# ESA/390 – Direktiven und Befehlsverzeichnis

## Einstieg

Im Projektordner mit Leiningen ausführen.

```sh
lein test
lein run -m esa390.emit examples/fields.asm DEMO examples/fields.obj
```

Der folgende REPL-Ausschnitt zeigt alle drei Darstellungen eines Befehls und die Aufteilung eines gemischten Programms.

```clojure
(require '[esa390.Instructions :as i] '[esa390.directives :as d]
         '[esa390.assembly :as a] '[esa390.parser :as p]
         '[esa390.emit :as e] '[esa390.interpreter :as vm]
         '[esa390.PSW :as psw])
(take 5 i/instructions)
(i/lookup "ap") ; :format :SS, :variant :SS2
(i/lookup :BNE) ; :base :BC, :mask 7
(d/directives :DSECT) ; 10
(:cc psw/initial-psw)
(def source (slurp "examples/fields.asm"))
(def rows (p/parse-source source))
(def result (a/assemble rows))
(select-keys result [:dsects :symbols :bases :bytes])
(vm/run (:instructions result))
(e/emit! "demo.obj" "DEMO" rows)
```

Instructions.clj enthält 503 explizite Tripel [String Keyword Formatfamilie]. Die 432 Einträge mit Opcode und 71 Kurzformen stammen aus dem Projekt. Das Profil esa93 bleibt unverändert. Die Tests vergleichen alle Namen mit der Sprungtabelle und die Formate mit formats.clj. Der Katalog umfasst auch jüngere Befehle. PSW.clj verwendet bereits Keywords für alle Felder.

## Verarbeitung

Der Parser liefert für Maschinenbefehle die bisherigen IR-Vektoren und für Direktiven Maps mit :directive, :id, :label, :args und gegebenenfalls :data. Beispiel für ein Feld mit zwei Halbworten ist COUNT DC 2H'7'. Der Wert von :data ist ein Vektor mit einer Spezifikation für :type :H, :repeat 2, :align 2 und :value "7". Die IDs 0x0A bis 0x3F sind projektintern. Sie gelangen nie ins Deck.


Im Beispiel hat RECORD 16 Bytes. TEXT beginnt bei Offset 4 innerhalb von RECORD. Im Codeabschnitt beginnt MSG bei 4, NUM bei 12 und PRICE bei 18. DS 0F richtet den folgenden Puffer bei 24 aus. Insgesamt entstehen 32 Nutzbytes und 3 Karten. Der an emit übergebene Name bestimmt den ESD-Namen.

## Eigene Hooks

```clojure
(def options
  {:data-hooks
   {:C (fn [{:keys [value]}]
         (mapv #(bit-and 255 %) (.getBytes ^String value "UTF-8")))
    [:DS :F] (fn [_] [0 0 0 0])}
   :directive-hooks
   {:COPY (fn [state row] (update state :copies (fnil conj []) (:args row)))}})
(a/assemble "COPY TEST\nDC C'Grüße'" options)
(e/emit! "utf.obj" "UTFTEST" "DC C'Grüße'" options)
```

Ein Daten-Hook liefert für **eine** Einheit Bytes von 0 bis 255. Ausrichtung und Wiederholung übernimmt assembly. Ein spezifischer Schlüssel wie [:DC :C] hat Vorrang vor :C. Für DS gilt der spezifische Schlüssel [:DS :F]. Eigene Hooks bestimmen die Länge ihrer Ausgabe und müssen explizite Längen selbst berücksichtigen. Ein Direktiven-Hook erhält Zustand und Zeilenmap und liefert die neue Zustandsmap. Das COPY-Beispiel protokolliert nur den Namen. Die Tabellen heißen d/data-hooks und a/directive-hooks.

## Unterstützter Umfang

| Gruppe | Verhalten |
|---|---|
| DC | C in Cp037, X hexadezimal, B binär, H/F/FD vorzeichenbehaftet, P gepackt, Z gezont. P und Z nehmen ganze Dezimalzahlen an |
| DS | Speicher mit Nullbytes im kompakten Deck. Auch Längen für D, E, A, AD, Y und V. 0F und 0D richten aus |
| EQU, ORG, CNOP | Ganze Zahl, bekanntes Symbol oder Stern. ORG nur vorwärts. CNOP ergänzt NOPR 0 |
| AMODE, RMODE | Prüfung auf 31 und 24 |


Grundlage für die Syntax ist die [IBM HLASM Language Reference](https://publibz.boulder.ibm.com/epubs/pdf/asmr1022.pdf#page=185), insbesondere DC, DS und Ausrichtung. Die numerischen IDs, Datenstrukturen und Hook-Verträge sind eigene Projektentscheidungen.
