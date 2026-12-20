;; project.clj — Leiningen-Build mit Java-Quellen, AOT und startbarem Uberjar.
;; MAINTENANCE.md
(defproject esa390 "0.32.0"
  :author "Harry Glab"
  :description "ESA 9000 mainframe emulator with ESA/390 assembler, VM/CMS, REXX, XEDIT, 3270 panels, CICS and DOS/VSE."
  :url "https://github.com/hglabplh-tech/ESA-390"
  :scm {:name "git"
        :url "https://github.com/hglabplh-tech/ESA-390"
        :connection "scm:git:https://github.com/hglabplh-tech/ESA-390.git"}

  :dependencies [[org.clojure/clojure "1.11.1"]]
  :source-paths ["src" "CICS/src"]
  :resource-paths ["CMS" "native" "examples" "CICS" "VSE"]
  :test-paths ["test" "CICS/test"]
  :java-source-paths ["java"]
  :javac-options ["--release" "17" "-encoding" "UTF-8"]

  ;; Build with lein uberjar. Keep the filename compatible with start.sh.
  :main esa390.es9000
  :aot [esa390.es9000]
  :uberjar-name "ESA390-0.32.0.jar"
  :manifest {"Implementation-Title" "ESA 390"
             "Implementation-Version" "0.32.0"
             "Implementation-Vendor" "Harry Glab"
             "Author" "Harry Glab"
             "Description" "ESA/390 assembler, VM/CMS, REXX, XEDIT, 3270 panels, CICS and DOS/VSE"
             "Repository-URL" "https://github.com/hglabplh-tech/ESA-390"})
