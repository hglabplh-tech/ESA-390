;; privileged.clj — Execution boundary between guest and virtual supervisor.
;; MACHINE-RIGHTS.md
(ns esa390.privileged
  (:require [esa390.PSW :as psw]))


(def ^{:static true :edit "2026-12-20"} restricted
  "Privileged and precautionarily blocked partially privileged functions of the existing profile."
  #{:CFC :CHSC :CSCH :CSP :DIAG :HSCH :IPK :IPTE :ISKE :IVSK :LASP
    :LCTL :LPSW :LRA :LURA :MSCH :MVCK :MVCP :MVCS :MVPG :PALB :PGIN :PGOUT
    :PTLB :RCHP :RRBE :RSCH :SAC :SACF :SAL :SCHM :SCK :SCKC :SIE :SIGP
    :SPKA :SPT :SPX :SSCH :SSKE :SSM :STAP :STCKC :STCPS :STCRW :STCTL
    :STIDP :STNSM :STOSM :STPT :STPX :STSCH :STURA :TB :TPI :TPROT :TRACE :TSCH :XSCH})


(defn ^{:static true :edit "2026-12-20"} authorize!
  "Checks for each protected command PSW and current CP rights."
  [cpu op]
  (when (restricted op)
    (when-not (and (zero? (:problem (psw/snapshot cpu)))
                   (when-let [allowed? (:operator-check cpu)] (true? (allowed?))))
      (throw (ex-info "Privileged operation" {:interrupt :privileged-operation
                                              :code 2 :mnemonic op :pc (:pc cpu)})))))
