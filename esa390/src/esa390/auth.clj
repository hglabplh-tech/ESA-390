;; auth.clj — Password check and stored check values.
;; MAINTENANCE.md
(ns esa390.auth
  (:import [java.security SecureRandom MessageDigest] [javax.crypto SecretKeyFactory]
           [javax.crypto.spec PBEKeySpec] [java.util Base64 Arrays]))


(defn- ^{:static true :edit "2026-12-20"} derive-key
  "Derives the comparison value from password sign and salt."
  [chars salt]
  (let [spec (PBEKeySpec. chars salt 600000 256)]
    (try (.getEncoded (.generateSecret (SecretKeyFactory/getInstance "PBKDF2WithHmacSHA256") spec))
         (finally (.clearPassword spec)))))


(defn ^{:static true :edit "2026-12-20"} credential
  "Generates the check value to be stored for a password."
  [chars]
  (when-not (<= 12 (alength ^chars chars) 512) (throw (ex-info "Use 12 to 512 characters" {})))
  (let [salt (byte-array 16) enc (Base64/getEncoder)]
    (.nextBytes (SecureRandom.) salt)
    {:salt (.encodeToString enc salt) :hash (.encodeToString enc (derive-key chars salt))}))


(defn ^{:static true :edit "2026-12-20"} valid?
  "Checks the validity of the input."
  [c chars]
  (let [dec (Base64/getDecoder)]
    (and c chars (<= 1 (alength ^chars chars) 512)
         (MessageDigest/isEqual (.decode dec ^String (:hash c))
                                (derive-key chars (.decode dec ^String (:salt c)))))))
