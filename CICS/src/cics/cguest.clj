;; C transactions share the assembler translator and kernel. See CICS-C.md.
(ns cics.cguest
  (:require [cics.compiler :as compiler] [cics.tables :as tables :refer [check]]
            [clojure.string :as s] [esa390.cdevices :as cd] [esa390.cc :as cc]
            [esa390.interpreter :as vm] [esa390.svc :as svc])
  (:import [esa390.c GuestC Heap]))


(defn- ^{:static true :edit "2026-12-21"} statement
  "Validate a C statement and bind its operands to fixed kernel buffers. Never splice C expressions into assembly."
  [body sites]
  (let [raw (-> body s/trim (s/replace #"(?i)\s+END-EXEC$" "") (s/replace #"\s+" " "))
        pattern #"(?i)\b([A-Z]+)\s*\(\s*([A-Z0-9_@$#]+|'[A-Z0-9@$#]{1,8}'|\"[A-Z0-9@$#]{1,8}\")\s*\)"
        pairs (mapv (fn [[_ k v]] [(s/upper-case k) v]) (re-seq pattern raw))
        opts (into {} pairs)
        verb (-> raw (s/replace pattern " ") s/trim s/upper-case (s/replace #"\s+" " "))
        verb (case verb "COMMIT" "SYNCPOINT" "ROLLBACK" "SYNCPOINT ROLLBACK" verb)
        resp (opts "RESP") data (or (opts "FROM") (opts "INTO")) key (opts "RIDFLD")
        n (or (parse-long (or (opts "LENGTH") "0")) -1)
        id (count @sites)]
    (check (and (= (count pairs) (count opts)) (< id 64)
                (re-matches #"[A-Z ]+" verb)
                (every? #(re-matches #"[A-Za-z_][A-Za-z0-9_]*" %) (remove nil? [resp data key]))
                (not (and (opts "FROM") (opts "INTO")))
                (if data (<= 1 n 256) (nil? (opts "LENGTH")))) "Invalid CICS operands")
    (case verb
      ("RETURN" "ABEND") (do (check (empty? pairs) "Unexpected end operands")
                             (if (= verb "RETURN") "exit(0);" "exit(12);"))
      (let [send? (#{"SEND" "SEND TEXT"} verb)
            _ (check (or (and send? (opts "FROM") (every? #{"FROM" "LENGTH" "RESP"} (keys opts)))
                         (re-matches #"(?:READ(?: UPDATE)?|WRITE|REWRITE|DELETE|(?:READQ|WRITEQ) (?:TS|TD)|(?:PUT|GET) (?:TWA|CWA|COMMAREA)|ENQ|DEQ|SYNC(?:H)?POINT(?: COMMIT| ROLLBACK)?)" verb))
                     (str "Unsupported CICS command " verb))
            args (for [[k v] pairs :when (not= k "RESP")]
                   (str k "(" (case k
                                ("FROM" "INTO") "CGBUF"
                                "RIDFLD" "CGKEY"
                                "LENGTH" n
                                ("QUEUE" "FILE" "RESOURCE")
                                (do (check (re-matches #"['\"][A-Za-z0-9@$#]{1,8}['\"]" v) "Expected resource literal")
                                    (s/replace (s/upper-case v) "\"" "'"))
                                (throw (ex-info "Unsupported CICS option" {:name k}))) ")"))
            call (str "cics_call(" id "," (or data 0) "," n "," (or key 0) "," (if (opts "INTO") 1 0) ")")]
        (swap! sites conj {:verb verb :length n :key? (boolean key) :input? (boolean (opts "INTO")) :send? send?
                           :code (when-not send? (str "CG" id " EXEC CICS " verb " " (s/join " " args)
                                                      " NOHANDLE END-EXEC\n SVC 253"))})
        (if resp (str resp " = " call ";") (str "{int cg_status=" call "; if(cg_status) exit(cg_status);}"))))))


(defn ^{:static true :edit "2026-12-21"} preprocess
  "Skip C comments and literals. Return executable C plus the matching assembler call sites."
  [source]
  (check (<= 1 (count source) 65536) "CICS source size")
  (let [sites (atom [])
        pattern #"(?is)/\*.*?\*/|//[^\n]*|\"(?:\\.|[^\"\\])*\"|'(?:\\.|[^'\\])*'|\bEXEC\s+CICS\s+([^;]*);"
        code (s/replace source pattern (fn [[whole body]] (if body (statement body sites) whole)))]
    {:source code :sites @sites}))


(defn ^{:static true :edit "2026-12-21"} image
  "Link a private transaction and interrupt at each C boundary using a reserved SVC."
  [sites tx]
  (let [member (s/join "\n" (concat ["CGSTART SVC 253"] (keep :code sites)
                                      ["CGDONE EXEC CICS RETURN END-EXEC" "CGBUF DS CL256" "CGKEY DS CL4"]))
        phase (compiler/application "CUSER" "CMAIN" member nil)]
    (compiler/bind-transaction (:image phase) tx)))


(defn- ^{:static true :edit "2026-12-21"} resume
  "Continue at a compiler-generated label until the next boundary or task end."
  [{:keys [locations symbols instructions]} cpu label]
  (let [pc (.indexOf locations (symbols label))]
    (check (>= pc 0) "Invalid CICS entry")
    (vm/run instructions {:cpu (assoc cpu :pc pc :halted? false :boundary false) :max-steps 50000})))


(defn- ^{:static true :edit "2026-12-21"} boot
  "Create a private region for one job step. Shared and private pages remain in the same CPU across calls."
  [program tx]
  (let [eib (tables/pack :EIB {:trnid tx :trmid "T001" :user "CUSER" :calen 0 :aid [0]})
        cpu (-> (vm/initial-state)
                (assoc :memory (into (:bytes program) (repeat (- 16384 (count (:bytes program))) 0))
                       :strict-svc? true :program-locations (conj (:locations program) (count (:bytes program))))
                (cc/write-b 12288 eib)
                (svc/install 238 (fn [c _] c))
                (svc/install 239 (fn [c _] c))
                (svc/install 253 (fn [c _] (assoc c :halted? true :boundary true)))
                (svc/install 246 (fn [c _] (assoc c :halted? true))))]
    (resume program cpu :BOOT)))


(defn- ^{:static true :edit "2026-12-21"} encode
  "Convert a fixed-length guest character buffer to unsigned EBCDIC octets."
  [data]
  (mapv #(bit-and 255 %) (.getBytes (String. ^bytes data (esa390.CodePage/cText)) "Cp037")))


(defn ^{:static true :edit "2026-12-21"} validate!
  "Compile both halves of a CICS program before making the member visible in the directory."
  [text]
  (let [{:keys [source sites]} (preprocess text)]
    (GuestC. source)
    (image sites "CTRN")
    text))


(defn ^{:static true :edit "2026-12-21"} execute-sites
  "Run one translated guest in a fresh assembler service context."
  [sites tx runner & [linked]]
  (with-open [sql (esa390.sql.Sql/task)]
   (let [program (or linked (image sites tx)) state (atom (boot program tx)) out (atom [])
        emit (fn [line] (check (< (count @out) 4000) "CICS output limit") (swap! out conj line))
        {:keys [CGBUF CGKEY]} (:symbols program)
        service (fn [i data key]
                  (let [{:keys [length key? send? input?]} (get sites i)]
                    (check (and (:boundary @state) (= length (alength ^bytes data))
                                (= (if key? 4 0) (alength ^bytes key))) "Invalid CICS buffers")
                    (if send? (do (emit (String. ^bytes data (esa390.CodePage/cText))) 0)
                      (let [cpu (cond-> @state
                                  (pos? length) (cc/write-b CGBUF (encode data))
                                  key? (cc/write-b CGKEY (encode key)))
                            end (reset! state (resume program cpu (keyword (str "CG" i))))
                            rc (cc/reg end 15)]
                        (check (:boundary end) (str "CICS task stopped RC " rc))
                        (when (and (zero? rc) (s/starts-with? (get-in sites [i :verb] "") "SYNC"))
                          (.sync sql (not (s/ends-with? (get-in sites [i :verb]) "ROLLBACK"))))
                        (when (and input? (zero? rc))
                          (let [raw (byte-array (map unchecked-byte (cc/read-b end CGBUF length)))]
                            (System/arraycopy (.getBytes (String. raw "Cp037") (esa390.CodePage/cText)) 0 data 0 length)))
                        rc))))]
    (check (:boundary @state) "CICS task rejected")
    (let [rc (runner emit service)
          end (resume program @state (if (zero? rc) :CGDONE :ABORT))]
      (check (:halted? end) "CICS task failed to terminate")
      (let [status (if (zero? rc) (cc/reg end 15) rc)]
        (.sync sql (zero? status))
        {:rc status :spool @out})))))


(defn ^{:static true :edit "2026-12-21"} -main
  "Print translated C followed by the assembler service listing for a local development source."
  [file]
  (let [{:keys [source sites]} (preprocess (slurp file :encoding "UTF-8"))]
    (println source)
    (doseq [line (keep :code sites)] (println (str "/*\n" line "\n*/")))))


(defn ^{:static true :edit "2026-12-24"} execute
  "Run the C90 guest with the common transaction service."
  [source storage & [tx panel]]
  (let [{:keys [source sites]} (preprocess source) c (GuestC. source)]
    (execute-sites sites (or tx "CTRN") (fn [emit service] (.run c (Heap. 4096 storage) (cd/device {:emit emit :cics service :panel panel}))))))


(defn ^{:static true :edit "2026-12-24"} translate!
  "Append a checked service descriptor or return a termination command."
  [body sites]
  (let [i (count @sites)]
    (case (statement body sites)
      "exit(0);" :return
      "exit(12);" :abort
      i)))
