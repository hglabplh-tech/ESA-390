;; See RELEASE-0.80.0.md for examples and guest conventions.
(ns cics.languages
  (:require [cics.cguest :as cg] [clojure.string :as s] [cics.tables :refer [check]])
  (:import [esa390.fortran Fortran77 Fortran77$Devices] [esa390.cobol Cobol72 Cobol72$Devices]))


(defn- ^{:static true :edit "2026-12-24"} translate
  "Bind named host variables separately from assembly operands."
  [sites body f77?]
  (let [names (atom {})
        raw (s/replace body #"(?i)\b(FROM|INTO|RIDFLD|RESP)\s*\(\s*([A-Z][A-Z0-9_-]*)\s*\)"
              (fn [[_ opt id]] (swap! names assoc (s/upper-case opt) (s/upper-case id)) (str opt "(VAR)")))
        i (cg/translate! raw sites)]
    (when (integer? i) (swap! sites assoc-in [i :names] @names))
    (case i :return (if f77? "STOP" "MOVE 0 TO RETURN-CODE STOP RUN") :abort (if f77? "STOP 12" "MOVE 12 TO RETURN-CODE STOP RUN") (str "CICSCALL " i))))


(defn ^{:static true :edit "2026-12-24"} preprocess
  "Remove sequence columns and translate commands outside quoted COBOL literals."
  [text]
  (let [sites (atom [])
        code (s/join "\n" (map s/triml (s/split-lines (Cobol72/normalize text))))
        src (s/replace code #"(?is)'(?:''|[^'])*'|\"(?:\"\"|[^\"])*\"|\bEXEC\s+CICS\s+(.*?)\s+END-EXEC\b"
              (fn [[whole body]] (if body (translate sites body false) whole)))]
    {:source src :sites @sites}))


(defn ^{:static true :edit "2026-12-24"} invoke
  "Validate guest fields before dispatch and preserve bytes beyond LENGTH."
  [sites service i getter setter]
  (let [{:keys [names length]} (check (get sites i) "Unknown CICS site")
        field (fn [k] (when-let [id (names k)] (.apply getter id)))
        buf (or (field "INTO") (field "FROM") "") key (or (field "RIDFLD") "")
        _ (field "RESP")
        _ (check (and (>= (count buf) length) (or (nil? (names "RIDFLD")) (= 4 (count key)))) "Invalid field size")
        data (.getBytes (subs buf 0 length) "ISO-8859-1")
        rc (service i data (.getBytes key "ISO-8859-1"))]
    (when (and (zero? rc) (names "INTO"))
      (.accept setter (names "INTO") (str (String. data "ISO-8859-1") (subs buf length))))
    (if-let [resp (names "RESP")] (do (.accept setter resp (str rc)) 0) rc)))


(defn ^{:static true :edit "2026-12-24"} execute
  "Run translated COBOL through the shared CICS bridge."
  [text]
  (let [{:keys [source sites]} (preprocess text) deck (Cobol72/compile source)]
    (cg/execute-sites sites "CBTX"
      (fn [emit service]
        (Cobol72/run deck (reify Cobol72$Devices
                            (input [_] nil)
                            (print [_ line] (emit line))
                            (cics [_ i g p] (invoke sites service i g p))))))))


(defn ^{:static true :edit "2026-12-24"} preprocess-fortran
  "Translate one EXEC per logical card, retaining labels and splitting long statements."
  [text]
  (let [sites (atom [])
        lines (for [card (remove s/blank? (rest (s/split-lines (Fortran77/cards text))))
                    :let [[_ label code] (s/split card #":" 3)
                          body (second (re-matches #"(?i)\s*EXEC\s+CICS\s+(.+)" code))
                          stmt (if body (translate sites body true) code)]]
                (str (format "%5s " label)
                     (s/join "\n     +" (map #(apply str %) (partition-all 66 stmt)))))]
    {:source (s/join "\n" lines) :sites @sites}))


(defn ^{:static true :edit "2026-12-24"} execute-fortran
  "Dispatch FORTRAN character fields through the same assembler services as COBOL and C."
  [text]
  (let [{:keys [source sites]} (preprocess-fortran text) deck (Fortran77/compile source)]
    (cg/execute-sites sites "FTTX"
      (fn [emit service]
        (Fortran77/run deck (reify Fortran77$Devices
                              (input [_] nil)
                              (read [_ _] nil)
                              (write [_ _ _] (throw (ex-info "No file assignment in transaction" {})))
                              (print [_ line] (emit line))
                              (cics [_ i g p] (invoke sites service i g p))))))))


(defn ^{:static true :edit "2026-12-24"} -main
  "Print translated source and its call table for COBOL or FORTRAN."
  [path]
  (prn ((if (re-find #"(?i)\.(fortran|f|f77)$" path) preprocess-fortran preprocess) (slurp path))))

(defn preprocess-pli
  "Run PL/I SQL tasks through the same syncpoint, return and abend services as the other languages."
  [text]
  (let [sites (atom [])
        code (s/replace text #"(?is)/\*.*?\*/|'(?:''|[^'])*'|\bEXEC\s+CICS\s+([^;]+);"
               (fn [[whole body]]
                 (if-not body whole
                   (let [op (s/upper-case (s/trim body))]
                     (check (re-matches #"RETURN|ABEND|COMMIT|ROLLBACK|SYNCH?POINT(?: COMMIT| ROLLBACK)?" op)
                            "PL/I transaction supports syncpoint, return and abend")
                     (case (cg/translate! op sites)
                       :return "RETURN(0);" :abort "RETURN(12);"
                       (str "CALL CICSSYNC(" (dec (count @sites)) ");"))))))
        result {:source code :sites @sites}]
    result))

(defn execute-pli
  "Run the integrated PL/I transaction using the separate translator."
  [text]
  (let [{:keys [source sites]} (preprocess-pli text)
        program (esa390.pli.Pli. source)]
    (cg/execute-sites sites "PLTX"
      (fn [emit service]
        (.run program (esa390.cdevices/device {:emit emit :cics service})
              (reify java.util.function.BooleanSupplier (getAsBoolean [_] false)) 1048576)))))
