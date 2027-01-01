;; project.clj — Leiningen build with Java sources, AOT and launchable Uberjar.
;; MAINTENANCE.md
(defproject esa390 "0.84.5"
  :author "Harald Glab-Plhak"
  :license {:name "Eclipse Public License 2.0" :url "https://www.eclipse.org/legal/epl-2.0/"}
  :description "ESA 9000 mainframe emulator with ESA/390 assembler, VM/CMS, REXX, XEDIT, 3270 panels, CICS, DOS/VSE and MVS."
  :url "https://github.com/hglabplh-tech/ESA-390"
  :scm {:name "git"
        :url "https://github.com/hglabplh-tech/ESA-390"
        :connection "scm:git:https://github.com/hglabplh-tech/ESA-390.git"}

  :dependencies [[org.clojure/clojure "1.11.1"] [org.mariadb.jdbc/mariadb-java-client "3.5.7"]]
  :source-paths ["src" "CICS/src"]
  :resource-paths ["runtime/cpp/jcpp-1.4.14.jar" "runtime/cpp/slf4j-api-1.7.36.jar" "runtime/cpp/slf4j-nop-1.7.36.jar" "runtime/http/kwik-0.13.jar" "CMS" "native" "examples" "CICS" "VSE" "MVS"]
  :test-paths ["test" "CICS/test"]
  :java-source-paths ["java"]
  :javac-options ["--release" "17" "-encoding" "UTF-8"]

  ;; Build with lein uberjar. Keep the filename compatible with start.sh.
  :main esa390.es9000
  :prep-tasks ["javac" "compile"]
  :target-path "target"
  :aliases {"documentation" ["with-profile" "+documentation" "run"]}
  :profiles {:uberjar {:aot [esa390.es9000]}
             :documentation {:main documentation
                             :prep-tasks ^:replace []
                             :source-paths ^:replace ["tools"]
                             :resource-paths ^:replace ["runtime/clojure.jar"]
                             :dependencies ^:replace []}}
  :jar-name "esa390-thin.jar"
  :uberjar-name "ESA390-0.84.5.jar"
  :manifest {"Implementation-Title" "ESA 390"
             "Implementation-Version" "0.84.5"
             "Implementation-Vendor" "Harald Glab-Plhak"
             "Author" "Harald Glab-Plhak"
             "Description" "ESA/390 assembler, VM/CMS, REXX, XEDIT, 3270 panels, CICS, DOS/VSE and MVS"
             "Repository-URL" "https://github.com/hglabplh-tech/ESA-390"})
