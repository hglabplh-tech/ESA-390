Current functions and limits are in [Host-Erweiterungen.md](Host-Erweiterungen.md).

# ESA/390 – Directives and Command Directories

## Entry

In the project folder with Leiningen execute.

```sh
lein test
lein run -m esa390.emit examples/fields.asm DEMO examples/fields.obj
```

The following REPL clip shows all three representations of a command and the splitting of a mixed program.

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

Instructions.clj contains 503 explicit triples [String Keyword format family]. The 432 entries with opcode and 71 short forms come from the project. The profile esa93 remains unchanged. The tests compare all names with the jump table and the formats with formats.clj. The catalogue also includes younger commands. PSW.clj already uses keywords for all fields.

## Processing

The parser supplies the previous IR vectors for machine commands and maps for directives with :directive, :id, :label, :args and, if applicable, :data. An example of a field with two half words is COUNT DC 2H'7'. The value of :data is a vector with a specification for :type :H, :repeat 2, :align 2 and :value "7". The IDs 0x0A to 0x3F are internal to the project. They never get to the deck.


In the example, RECORD has 16 bytes. TEXT starts at offset 4 within RECORD. In the code section, MSG starts at 4, NUM at 12 and PRICE at 18. DS 0F aligns the following buffer at 24 . In total, 32 useful bytes and 3 cards are created. The name given to emit determines the ESD name.

## Own Hooks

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

A data hook provides bytes from 0 to 255 for **a** unit. Alignment and repetition takes over assembly. A specific key such as [:DC :C] takes precedence over :C. For DS, the specific key [:DS :F] applies. Own hooks determine the length of their output and must take explicit lengths into account themselves. A directive hook gets state and line map and delivers the new state map. The COPY example only logs the name. The tables are called d/data-hooks and a/directive-hooks.

## Supported scope

| Group | Behaviour |
|---|---|
| DC | C in Cp037, X hexadecimal, B binary, H/F/FD sign-bearing, P packed, Z zoned. P and Z take whole decimals |
| DS | Memory with zero bytes in the compact deck. Also lengths for D, E, A, AD, Y and V. 0F and 0D are oriented |
| EQU, ORG, CNOP | Integer, known symbol or star. Org forwards only. CNOP adds NOPR 0 |
| AMODE, RMODE | Testing of 31 and 24 |


The basis for syntax is [IBM HLASM Language Reference](https://publibz.boulder.ibm.com/epubs/pdf/asmr1022.pdf#page=185), in particular DC, DS and alignment. The numerical IDs, data structures and hook contracts are separate project decisions.

[Documentation index](../DOCUMENTATION.md) · [Source index](../SOURCES.md)
