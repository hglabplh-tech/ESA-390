;; C90-835.md
(require '[esa390.floating-point :as fp] '[clojure.string :as s])
(import '(esa390.c GuestC Heap Streams$Device))
(let [driver (reify Streams$Device (transfer [_ _ _ _] (byte-array 0)))
      cancel (reify java.util.function.BooleanSupplier (getAsBoolean [_] false))
      samples (concat ["0.0" "1.0" "-1.0" "0.5" "0.1" "-0.1" "3.14159265358979323846"
                       "1.000000476837158203125" "1.0000000000000002220446049250313080847263336181640625"]
                      (for [n (range -72 73 4) sign ["" "-"]] (str sign "1.125e" n)))]
  (doseq [[name kind width] [["float" :EH 4] ["double" :DH 8]]]
    (doseq [batch (partition-all 16 samples)]
      (let [checks (map-indexed
                    (fn [i x]
                      (let [bytes (fp/encode kind (str x "R4"))]
                        (str "u.x=" x (when (= 4 width) "f") ";if("
                             (s/join "||" (map-indexed #(str "u.b[" %1 "]!=" %2) bytes))
                             ")return " (inc i) ";"))) batch)
            src (str "union U{" name " x;unsigned char b[" width "];};int main(void){union U u;"
                     (s/join "\n" checks) "return 0;}")
            rc (.run (GuestC. src) (Heap. 4096 1048576) driver cancel)]
        (assert (zero? rc) (str name " mismatch: " (nth batch (dec rc))))))
    (println name (count samples) "guest encodings matched" kind "R4")))
(shutdown-agents)
