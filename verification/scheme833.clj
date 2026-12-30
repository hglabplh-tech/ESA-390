;; SCHEME48-833.md
(require '[esa390.c90 :as c])
(doseq [[label source] [["control" "int main(void){return 0;}"]
                        ["goto" "#include <stdio.h>\nint main(void){goto done;done:return 0;}"]
                        ["switch" "#include <stdio.h>\nint main(void){int i=0;switch(i){case 0:return 0;}return 1;}"]
                        ["header" "#include \"prescheme.h\"\nint main(void){return 0;}"]
                        ["vm32" (slurp (first *command-line-args*))]]]
  (println label (count source)
           (try (c/compile-source source false :cms) "accepted"
                (catch Exception e (.getMessage e)))))
(shutdown-agents)
