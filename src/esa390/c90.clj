;; c90.clj — Optional cross GCC driver and integer GIMPLE adapter. See EXTENSIONS.md.
(ns esa390.c90
  (:require [esa390.cfront :as front] [esa390.cms :as cms] [esa390.cms.script :as script]
            [esa390.rexx.runtime :as rx] [clojure.string :as s] [clojure.java.io :as io] [esa390.host-io :as hio]
            [esa390.assembly :as asm])
  (:import [java.nio.file Files] [java.util.concurrent TimeUnit]))


(defn ^{:static true :edit "2026-12-21"} lower
  "Translate a deliberately small, checked subset of GCC GIMPLE. Reject any unrecognized statement."
  [text target]
  (let [data (atom {}) labels (atom {}) lines (atom []) params (atom [])
        fresh (fn [m prefix k] (or (get @m k) (let [v (str prefix (count @m))] (swap! m assoc k v) v)))
        cell #(fresh data "V" %) label #(fresh labels "L" %)
        emit #(swap! lines conj (str "         " %))
        load! (fn [reg x]
                (when-not (re-matches #"(?:-?[0-9]+|[A-Za-z_][A-Za-z0-9_]*|D\.[0-9]+)" x)
                  (throw (ex-info "Unsupported C operand" {:operand x})))
                (emit (str "L " reg "," (cell x))))
        code (vec (remove empty? (map s/trim (s/split-lines text))))]
    (when-not (and (= "int main ()" (first code)) (= 1 (count (filter #{"{"} code))) (= "}" (last code)))
      (throw (ex-info "Guest output requires one int main(void)" {})))
    (doseq [line (rest code)]
      (let [match #(re-matches % line)]
        (cond
          (or (s/starts-with? line "//") (#{"{" "}"} line) (match #"int [\w.]+;")) nil
          (match #"<D\.\d+>:") (swap! lines conj (str (label (subs line 0 (dec (count line)))) " DS 0H"))
          (match #"goto <D\.\d+>;") (emit (str "B " (label (subs line 5 (dec (count line))))))
          (match #"if .*") (let [[_ a op b y n] (match #"if \((\S+) (\S+) (\S+)\) goto (<D\.\d+>); else goto (<D\.\d+>);")
                                 branch ({"==" "BE" "!=" "BNE" "<" "BL" ">" "BH" "<=" "BNH" ">=" "BNL"} op)]
                              (when-not branch (throw (ex-info "Unsupported C comparison" {})))
                              (load! 2 a) (load! 3 b) (emit "CR 2,3")
                              (emit (str branch " " (label y))) (emit (str "B " (label n))))
          (match #"return \S+;") (do (load! 15 (subs line 7 (dec (count line)))) (emit (str "SVC " ({:cms 246 :mvs 3 :vse 14} target))))
          :else
          (let [[_ dest expr] (match #"(?:(\S+) = )?(.+);")
                rex (and expr (re-matches #"rexx \(\"([A-Za-z0-9@$# ]+)\"\)" expr))
                machine (and expr (re-matches #"(gpr|peek32|poke32) \((\S+?)(?:, (\S+))?\)" expr))
                svc (and expr (re-matches #"svc \((\d+), (.+)\)" expr))]
            (cond
              rex (let [k (str "P" (count @params)) words (s/split (s/upper-case (second rex)) #" +")]
                    (when-not (every? #(<= 1 (count %) 8) words) (throw (ex-info "CMS tokens must fit CL8" {})))
                    (emit (str "LA 1," k)) (emit (if (= target :cms) "SVC 202" "SVC 203"))
                    (swap! params into (concat [(str k " DC CL8'REXX'")] (map #(str "         DC CL8'" % "'") words)
                                               ["         DC X'FFFFFFFFFFFFFFFF'"])))
              machine (let [[_ op a b] machine]
                        (case op
                          "gpr" (do (when-not (<= 0 (or (parse-long a) -1) 15)
                                      (throw (ex-info "Register number must be a literal from 0 to 15" {})))
                                    (emit (str "LR 15," a)))
                          "peek32" (do (load! 2 a) (emit "L 15,0(2)"))
                          "poke32" (do (load! 2 a) (load! 15 b) (emit "ST 15,0(2)"))))
              svc (let [[_ n operands] svc regs (s/split operands #", ")]
                    (when-not (<= 0 (parse-long n) 255) (throw (ex-info "SVC out of range" {})))
                    (when-not (<= 2 (count regs) 12) (throw (ex-info "Expected R0 through at most R11" {})))
                    (doseq [[idx value] (map-indexed vector regs)] (load! idx value))
                    (emit (str "SVC " n)))
              dest (let [[_ a op b] (re-matches #"(\S+)(?: ([-+*&|^]) (\S+))?" expr)]
                     (when-not a (throw (ex-info (str "Unsupported expression " expr) {})))
                     (load! 15 a)
                     (when op (load! 3 b) (emit (str ({"+" "AR" "-" "SR" "*" "MSR" "&" "NR" "|" "OR" "^" "XR"} op) " 15,3"))))
              :else (throw (ex-info (str "Unsupported GIMPLE " line) {})))
            (when dest (emit (str "ST 15," (cell dest))))))))
    (let [src (s/join "\n" (concat ["CMAIN CSECT" "         USING CMAIN,12"] @lines
                                   (for [[k v] @data] (str v " DC F'" (or (parse-long k) 0) "'"))
                                   @params ["         END CMAIN"]))]
      (asm/assemble src) src)))


(defn ^{:static true :edit "2026-12-21"} gcc-source
  "Use a trusted operator-selected compiler, never a guest shell command. Limit compilation time and inputs."
  [source native? target]
  (let [cc (System/getProperty "esa390.cc")]
    (when-not (and cc (.isAbsolute (io/file cc)) (.canExecute (io/file cc)))
      (throw (ex-info "Set -Desa390.cc=/absolute/path/to/s390x-linux-gnu-gcc" {})))
    (when (or (> (count source) 65536) (re-find #"#|%:|\?\?|_Pragma|__asm|__attribute__" source))
      (throw (ex-info "Use plain C90 without preprocessing directives" {})))
    (hio/call!
     (fn []
       (let [dir (.toFile (Files/createTempDirectory "esa-cc-" (make-array java.nio.file.attribute.FileAttribute 0)))
             file #(io/file dir %)]
         (try
           (spit (file "guest.c") (str (when-not native? "extern int rexx(const char *); extern int svc(int,int,int);\n") source))
           (let [args (into [cc "-std=c90" "-pedantic-errors" "-m31" "-march=z900" "-nostdinc" "-S" "-o" "guest.s" "guest.c"]
                            (if native? ["-fexec-charset=IBM1047"] ["-fdump-tree-gimple=guest.ir"]))
                 proc (.start (doto (ProcessBuilder. ^java.util.List args) (.directory dir)
                                (.redirectErrorStream true) (.redirectOutput (file "log"))))]
             (when-not (.waitFor proc 15 TimeUnit/SECONDS)
               (doseq [child (.toList (.descendants proc))] (.destroyForcibly child))
               (.destroyForcibly proc) (throw (ex-info "Compiler timeout" {})))
             (when-not (zero? (.exitValue proc)) (throw (ex-info (s/join "\n" (take 5 (s/split-lines (slurp (file "log"))))) {})))
             (if native? (slurp (file "guest.s")) (lower (slurp (file "guest.ir")) target)))
           (finally (doseq [f (.listFiles dir)] (.delete f)) (.delete dir))))))))


(defn ^{:static true :edit "2026-12-21"} runtime-source
  "Validate C and emit an executable SVC stub followed by an inline length-prefixed UTF-8 payload."
  [source target]
  (esa390.c.GuestC. source)
  (let [data (esa390.c.CImage/encode source)
        _ (when (> (alength data) 2097152) (throw (ex-info "C payload limit" {})))
        hex (.formatHex (java.util.HexFormat/of) data)
        listing (s/join "\n"
                  (concat ["CMAIN CSECT" "         USING CMAIN,12" "         AMODE 31"
                           (if (re-find #"(?i)#\s*pragma\s+rmode\s*\(\s*any\s*\)" source) "         RMODE ANY" "         RMODE 24")
                           "         LA 1,CSOURCE" "         SVC 254"
                           (str "         SVC " ({:cms 246 :mvs 3 :vse 14} target))
                           (str "CSOURCE DC F'" (alength data) "'")]
                          (for [part (partition-all 52 hex)] (str "         DC X'" (apply str part) "'"))
                          ["         END CMAIN"]))]
    (asm/assemble listing)
    listing))


(defn ^{:static true :edit "2026-12-30"} preprocess
  "Expand macro directives with an explicit, read-only guest header resolver."
  [source reader]
  (esa390.c.CPreprocessor/expand source
    (reify java.util.function.Function
      (apply [_ member] (reader member)))))


(defn ^{:static true :edit "2026-12-30"} needs-cpp?
  "Keep legacy pragmas and simple headers on the original path."
  [source]
  (boolean (re-find #"(?m)^\s*#\s*(?:define|undef|if|else|endif|error|include\s*(?:[^<\s]|<(?:unistd|fcntl|limits|float|math|errno|stdarg|setjmp|signal|time|stdint|inttypes|ctype|assert)\.h>))" source)))


(defn ^{:static true :edit "2026-12-30"} assembler-unit
  "Bind an explicitly requested CMS assembler member to a fullword C function."
  [member arity source]
  (when-not (and (re-matches #"[A-Z][A-Z0-9]{0,7}" member) (<= 0 arity 16)
                 (< (count source) 32768) (not (s/includes? source "\u0000")))
    (throw (ex-info "Use ASM=NAME:0 through ASM=NAME:16" {})))
  (asm/assemble source)
  (let [args (mapv #(str "p" %) (range arity))
        body (str "int " member "("
                  (if (seq args) (s/join "," (map #(str "int " %) args)) "void")
                  "){int result;int words[" (max 1 arity) "]={"
                  (if (seq args) (s/join "," args) "0") "};"
                  "if(asm_call(" (pr-str source) ",words," arity ",&result))abort();return result;}")]
    (esa390.c.GuestC/object member body)))


(defn ^{:static true :edit "2026-12-30"} link-objects
  "Resolve checked relocatable units before a CMS destination is written."
  [units]
  (when-not (and (seq units) (every? #(s/starts-with? % "/*ESA-C1 ") units))
    (throw (ex-info "CLINK expects COBJ members" {})))
  (when (> (reduce + (map count units)) 2097152)
    (throw (ex-info "CLINK payload exceeds 2 MiB" {})))
  (runtime-source (s/join "\n" units) :cms))


(defn ^{:static true :edit "2026-12-30"} compile-source
  "Use the same checked backend on all guests. Select a native supervisor exit for the target."
  ([source native?] (compile-source source native? :cms))
  ([source native? target]
   (when-not (and (#{:cms :mvs :vse} target) (string? source) (<= 1 (count source) 2097152))
     (throw (ex-info "Invalid C program or target" {})))
   (cond
     (re-find #"(?i)\bEXEC\s+SQL\b" source) (runtime-source (if (needs-cpp? source) (preprocess source (constantly nil)) source) target)
     native? (gcc-source source true target)
     (needs-cpp? source) (runtime-source (preprocess source (constantly nil)) target)
     (or (> (count source) 65536) (re-find #"\b(?:float|double|unsigned|long|short|goto|switch|do|typedef|extern|static)\b" source))
     (runtime-source source target)
     (re-find #"#\s*(?:include|pragma|define)|\b(?:FILE|char|struct|malloc|memalloc|calloc|free|realloc|fprintf|printf|fopen|memset|malloc31|malloc24|size_t|system|guest_command|lstopen|lstput|lstget|webreq|rxregister|rxenv|rxset|rxword|return_count|asm_call|pli_call|pthread_[A-Za-z0-9_]+|sem_[A-Za-z0-9_]+|mvs_[A-Za-z0-9_]+)\b" source)
     (runtime-source source target)
     (System/getProperty "esa390.cc") (gcc-source source false target)
     :else (try (lower (front/parse source) target)
                (catch Exception _ (runtime-source source target))))))


(defn ^{:static true :edit "2026-12-21"} rexx-service
  "Private SVC 203 resolves a local EXEC. Batch scripts can return a code and write SAY lines, without CP access."
  [lookup output]
  (fn [cpu _]
    (let [[op name & args] (cms/tokens cpu (cms/reg cpu 1))]
      (when-not (and (= op "REXX") (re-matches #"[A-Z0-9@$#]{1,8}" (or name "")))
        (throw (ex-info "Invalid C REXX parameter list" {})))
      (let [source (lookup name)
            r (binding [rx/*io* {:input (constantly nil) :source-id (str "BATCH EXEC " name)}]
                (script/execute :rexx source args (constantly {:rc -3})))]
        (doseq [line (:output r)] (output (str line)))
        (assoc-in cpu [:gpr 15] (:rc r))))))
