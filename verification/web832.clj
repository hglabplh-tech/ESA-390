;; HTTP.md
(require '[esa390.cp :as cp] '[esa390.accounts :as a] '[esa390.lab :as lab]
         '[esa390.cp-test :refer [sandbox]] '[clojure.java.io :as io] '[clojure.string :as s])


(def protocol (first *command-line-args*))
(sandbox
 (fn [root]
  (with-open [h (cp/open! (lab/create! (str root "/state")))]
    (let [t (a/login h "MAIN") cmd #(cp/command! h t %)]
      (assert (= "QUIC OK\nhello1" (cmd "PIPE QUIC echo 127.0.0.1:17444 hello1 | CONSOLE")))
      (assert (= "QUIC OK\n0001ff" (cmd "PIPE QUICHEX echo 127.0.0.1:17444 0001ff | CONSOLE")))
      (println "QUIC text and hexadecimal PIPE passed")
      (doseq [f (.listFiles (io/file "guest/http"))]
        (#'cp/cms-command h t (str "WRITE " (s/replace (.getName f) "." " ") " A") (if (= "quic" (first *command-line-args*))
          (-> (slurp f)
              (s/replace "HTTP 1.1 GET http://127.0.0.1:17441/" "QUIC echo 127.0.0.1:17444 hello1")
              (s/replace "1.1 GET http://127.0.0.1:17441/" "QUIC echo 127.0.0.1:17444 hello1")
              (s/replace "HTTP/1.1 200" "QUIC OK")
              (s/replace "REPLY(12)" "REPLY(7)")) (if (#{"2" "3"} protocol)
          (-> (slurp f)
              (s/replace "1.1 GET http://127.0.0.1:17441/" (str protocol " GET https://127.0.0.1:1744" protocol "/"))
              (s/replace "HTTP/1.1 200" (str "HTTP/" protocol " 200"))
              (s/replace "REPLY(12)" "REPLY(10)")) (slurp f)))))
      (doseq [line ["PIPE HTTP 1.1 GET http://127.0.0.1:17441/ | CONSOLE"
                    "PIPE HTTP 2 GET https://127.0.0.1:17442/ | CONSOLE"
                    "PIPE HTTP 3 GET https://127.0.0.1:17443/ | CONSOLE"
                    "EXEC WEBRX" "CC WEBC A" "CRUN WEBC A" "PLI WEBPLI A (BOTH" "RUN WEBPLI"
                    "FORTVS WEBF A" "RUN WEBF" "COBOL WEBCOB A" "RUN WEBCOB"
                    "ASSEMBLE WEBASM" "RUN WEBASM"]]
        (let [r (cmd line)]
          (println line (if (map? r) (select-keys r [:rc :output :response :result]) r))
          (cond
            (s/starts-with? line "PIPE")
            (assert (= (case (last (first (s/split line #"/ ")))
                         \1 "HTTP/1.1 200\nhello1" \2 "HTTP/2 200\nhello2" \3 "HTTP/3 200\nhello3") r))
            (= :ok r) (assert (= line "CC WEBC A"))
            :else (do (assert (= 0 (:rc r)))
                      (when (and (re-find #"^(EXEC|CRUN|RUN) " line) (not= line "RUN WEBASM"))
                        (assert (s/includes? (str (or (:response r) (:output r))) (case protocol "2" "hello2" "3" "hello3" "hello1"))))))))))))
(assert (s/starts-with? (esa390.c.WebRequest/call "1.1 GET http://127.0.0.1:1/") "ERROR"))
(assert (= "ERROR QUIC DENIED" (esa390.c.WebRequest/call "3 GET https://127.0.0.1:17442/")))
(assert (= "ERROR URL" (esa390.c.WebRequest/call "1.1 GET http://user@127.0.0.1:17441/")))
(println "HTTP regression passed")
(shutdown-agents)
