(ns esa390.jdbc
  "JDBC bindings shared by Clojure handlers and REXX. Connections belong to a guest invocation."
  (:require [esa390.rexx.parse :as p])
  (:import [esa390.sql Sql Connections$Endpoint]))

(defn connect
  "Open an authenticated host connection. The caller must close it with with-open."
  [url user password]
  (.connect (Connections$Endpoint/parse url) user password))

(defn statement!
  "Execute one prepared statement and materialize its rows before closing JDBC resources."
  [^java.sql.Connection conn sql args]
  (with-open [stmt (.prepareStatement conn sql)]
    (doseq [[idx value] (map-indexed vector args)] (.setObject stmt (inc idx) value))
    (if (.execute stmt)
      (with-open [rs (.getResultSet stmt)] (vec (resultset-seq rs)))
      {:count (.getUpdateCount stmt)})))

(defn rexx!
  "Expose SQLCA fields and host variables without substituting values into SQL syntax."
  [vars text]
  (let [db (Sql/current)
        code (.execute db text
               (reify java.util.function.Function
                 (apply [_ id] (get @vars (p/resolve-name vars id))))
               (reify java.util.function.BiConsumer
                 (accept [_ id value] (p/assign vars id value))))]
    (doseq [[name value] {"SQLCODE" code "SQLSTATE" (.state db)
                          "SQLERRD.3" (.count db) "SQLERRMC" (.message db)}]
      (p/assign vars name (str value)))
    {:rc (cond (neg? code) 8 (pos? code) 4 :else 0)}))
