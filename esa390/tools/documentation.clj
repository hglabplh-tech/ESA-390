;; Generate the offline reference described in DOCUMENTATION.md.
(ns documentation
  (:require [clojure.java.io :as io] [clojure.string :as str])
  (:import [clojure.lang LineNumberingPushbackReader]
           [java.util.spi ToolProvider]))


(def output "target/documentation")


(defn- ^{:static true :edit "2026-12-21"} sources
  "Collect project files in stable path order without traversing build output."
  [roots suffix]
  (sort-by str (for [dir roots f (file-seq (io/file dir))
                     :when (and (.isFile f) (str/ends-with? (.getName f) suffix))]
                 f)))


(defn- ^{:static true :edit "2026-12-21"} read-unit
  "Read top-level source forms without loading namespaces or evaluating reader expressions."
  [file]
  (with-open [r (LineNumberingPushbackReader. (io/reader file :encoding "UTF-8"))]
    (binding [*read-eval* false]
      (loop [unit {:path (str/replace (str file) "\\" "/") :functions []}]
        (let [form (read r false ::end)
              [kind sym doc & bodies] (when (seq? form) form)]
          (case kind
            ns (recur (assoc unit :name (str sym)
                             :uses (set (map str (filter symbol? (tree-seq coll? seq form))))))
            (defn defn- defmacro deftest)
            (let [test? (= kind 'deftest)
                  text (if test? (:doc (meta sym)) doc)
                  args (if (map? (first bodies)) (rest bodies) bodies)
                  arities (cond test? [[]] (vector? (first args)) [(first args)]
                                :else (map first args))]
              (when (or (not (string? text)) (str/blank? text))
                (throw (ex-info "Missing function documentation" {:file (str file) :name sym})))
              (recur (update unit :functions conj
                             {:sym (str sym) :doc text :kind kind :args arities
                              :line (:line (meta form)) :end (.getLineNumber r)})))
            (if (= form ::end) (update unit :name #(or % (:path unit))) (recur unit))))))))


(defn- ^{:static true :edit "2026-12-21"} esc
  "Escape source and docstrings for HTML text and quoted attributes."
  [value]
  (str/escape (str value) {\& "&amp;" \< "&lt;" \> "&gt;" \" "&quot;"}))


(defn- ^{:static true :edit "2026-12-21"} page
  "Write a self-contained HTML page with searchable entries and offline navigation."
  [filename title content]
  (let [file (io/file output filename)]
    (io/make-parents file)
    (spit file
          (str "<!doctype html><html lang='en'><meta charset='utf-8'><meta name='viewport' content='width=device-width, initial-scale=1'>"
               "<title>" (esc title) "</title><style>body{max-width:68rem;margin:auto;padding:2rem;color:#172e42;font:17px/1.55 system-ui}a{color:#006866}h1,code{overflow-wrap:anywhere}pre{padding:1rem;background:#eef5f7;overflow:auto}article{border-top:1px solid #afc8cf;padding:.6rem 0}article:target{background:#fff5d5}small{color:#466076}input{margin:1rem 0;padding:.6rem;width:85%}</style>"
               "<nav><a href='index.html'>ESA/390 API</a> · <a href='java/index.html'>JavaDoc</a> · <a href='functions.html'>Function index</a></nav>"
               "<h1>" (esc title) "</h1><input type='search' aria-label='Filter entries' placeholder='Filter entries on this page' oninput=\"for(const a of document.querySelectorAll('article'))a.hidden=!a.textContent.toLowerCase().includes(this.value.toLowerCase())\">"
               content "</html>") :encoding "UTF-8")))


(defn- ^{:static true :edit "2026-12-21"} link
  "Link a namespace or a specific numbered definition to its detail page."
  [unit entry]
  (str "<a href='" (:url unit) (when entry (str "#L" (:line entry))) "'>"
       (esc (:name unit)) (when entry (str "/" (esc (:sym entry)))) "</a>"))


(defn- ^{:static true :edit "2026-12-21"} reference
  "Render signatures, visibility, docstrings, source excerpts and required namespace links."
  [units {:keys [path name uses functions url] :as unit}]
  (let [lines (vec (str/split-lines (slurp path :encoding "UTF-8")))]
    (page url name
          (str "<p>" (esc path) "</p>"
               (str/join " · " (for [other units :when (and (not= unit other) (contains? uses (:name other)))]
                                 (link other nil)))
               (apply str
                      (for [{:keys [sym args doc kind line end]} (sort-by :sym functions)]
                        (str "<article id='L" line "'><h2><a href='#L" line "'>" (esc sym) "</a></h2>"
                             "<small>" (case kind defn- "Private" deftest "Test" defmacro "Macro" "Public")
                             " · line " line "</small><pre>"
                             (esc (str/join "\n" (for [a args] (str "(" sym " " (pr-str a) ")"))))
                             "</pre><p>" (esc doc) "</p><details><summary>Source</summary><pre>"
                             (esc (str/join "\n" (subvec lines (dec line) (min end (count lines)))))
                             "</pre></details></article>")))))))


(defn- ^{:static true :edit "2026-12-21"} javadoc!
  "Run the installed JDK documentation tool with private members and strict diagnostics."
  []
  (let [tool (.orElseThrow (ToolProvider/findFirst "javadoc")
                           (reify java.util.function.Supplier
                             (get [_] (IllegalStateException. "Install a full JDK with jdk.javadoc"))))
        args (concat ["-quiet" "-private" "-Werror" "-Xdoclint:all" "-encoding" "UTF-8"
                      "-docencoding" "UTF-8" "-notimestamp" "-top" "<a href='{@docRoot}/../index.html'>ESA/390 API</a>" "-d" (str output "/java")]
                     (map str (sources ["java" "examples"] ".java")))]
    (when-not (zero? (.run tool System/out System/err (into-array String args)))
      (throw (ex-info "JavaDoc validation failed" {})))))


(defn ^{:static true :edit "2026-12-21"} -main
  "Build both API references from the project root and print coverage totals."
  [& _]
  (let [files (sources ["src" "CICS/src" "test" "CICS/test" "tools" "examples"] ".clj")
        units (->> files (map read-unit) (filter #(seq (:functions %))) (sort-by :name)
                   (map-indexed #(assoc %2 :url (str "unit-" %1 ".html"))) vec)
        entries (for [u units f (:functions u)] [u f])]
    (when (empty? units) (throw (ex-info "No Clojure source files found" {})))
    (javadoc!)
    (doseq [unit units] (reference units unit))
    (page "functions.html" "Clojure function index"
          (apply str (for [[u f] (sort-by (comp :sym second) entries)]
                       (str "<article>" (link u f) " · " (esc (:doc f)) "</article>"))))
    (page "index.html" "ESA/390 · API reference"
          (str "<p>" (count entries) " Clojure definitions across " (count units)
               " source files. Select a namespace or open JavaDoc for the Java adapters.</p>"
               (apply str (for [u units] (str "<article>" (link u nil) " · " (count (:functions u))
                                              " <small>" (esc (:path u)) "</small></article>")))))
    (println (frequencies (map (comp :kind second) entries)) (str output "/index.html"))))
