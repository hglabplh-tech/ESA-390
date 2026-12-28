;; lab.clj — Setting up of the sample installation.
;; MAINTENANCE.md
(ns esa390.lab
  (:require [esa390.host-io :as hio] [esa390.panel-stream :as ps] [esa390.cp :as cp] [esa390.classic :as disk] [esa390.cmsfs :as fs]
            [esa390.assets :as assets] [esa390.cms.module :as module] [clojure.java.io :as io])
  (:import [java.nio.file Files]))


(defn ^{:static true :edit "2026-12-20"} demo-files
  "Collects the supplied sample files."
  []
  (let [source (assets/text "CMS/CLIENT.PANEL")]
    (into {"COLORS PANEL" (assets/text "CMS/COLORS.PANEL")
     "COLORS EXEC" (assets/text "CMS/COLORS.EXEC")
     "COLORS STREAM" (ps/encode (ps/parse-source (assets/text "CMS/COLORS.PANEL")))
     "CLIENT PANEL" source "CLIENT STREAM" (ps/encode (ps/parse-source source))
     "LSTDEMO EXEC" (assets/text "CMS/LSTDEMO.EXEC")
     "LSTCOL EXEC" (assets/text "CMS/LSTCOL.EXEC")
     "LSTTEST EXEC" (assets/text "CMS/LSTTEST.EXEC")
     "LSTPANEL EXEC" (assets/text "CMS/LSTPANEL.EXEC")
     "LSTDYN EXEC" (assets/text "CMS/LSTDYN.EXEC")
     "LSTCALL ASSEMBLE" (assets/text "CMS/LSTCALL.ASSEMBLE")
     "LSTCODE EXEC" (assets/text "CMS/LSTCODE.EXEC")
     "LSTASM ASSEMBLE" (assets/text "CMS/LSTASM.ASSEMBLE")
     "LSTRX EXEC" (assets/text "CMS/LSTRX.EXEC")
     "PUTLIST PANEL" (assets/text "CMS/PUTLIST.PANEL")
     "PUTC90 C" (assets/text "CMS/PUTC90.C")
     "PUTPLI PLI" (assets/text "CMS/PUTPLI.PLI")
     "PUTF77 FORTRAN" (assets/text "CMS/PUTF77.FORTRAN")
     "PUTCOB COBOL" (assets/text "CMS/PUTCOB.COBOL")
     "USERDIR EXEC" (assets/text "CMS/USERDIR.EXEC")
     "USERDIR PANEL" (assets/text "CMS/USERDIR.PANEL")
     "USERINFO PANEL" (assets/text "CMS/USERINFO.PANEL")
     "HOSTBULK EXEC" (assets/text "CMS/HOSTBULK.EXEC")
     "LSTGUEST PANEL" (assets/text "CMS/LSTGUEST.PANEL")
     "HOSTUSE EXEC" (assets/text "CMS/HOSTUSE.EXEC")
     "LSTFILL EXEC" (assets/text "CMS/LSTFILL.EXEC")
     "LSTC C" (assets/text "CMS/LSTC.C")
     "LSTPLI PLI" (assets/text "CMS/LSTPLI.PLI")
     "LSTF77 FORTRAN" (assets/text "CMS/LSTF77.FORTRAN")
     "LSTCOB COBOL" (assets/text "CMS/LSTCOB.COBOL")
     "LSTPANEL PANEL" (assets/text "CMS/LSTPANEL.PANEL")
     "LSTTEST PANEL" (assets/text "CMS/LSTTEST.PANEL")
     "CLIENT EXEC" (assets/text "CMS/CLIENT.EXEC")
     "CLIENT ASSEMBLE" (assets/text "examples/client.asm")}
          (for [member ["RXMEMC.C" "RXMEMP.PLI" "RXMEMA.ASSEMBLE" "RXMEMR.EXEC" "RXREG.EXEC" "RXSRV.EXEC" "RXSYS.EXEC" "RXSYS.ASSEMBLE" "RXSELF.C"
                        "RXCTL.C" "RXSTART.C" "RXCHAND.C" "RXTEST.EXEC" "RXBEGIN.PLI" "RXPHAND.PLI"
                        "RXCHECK.EXEC" "RXAREG.ASSEMBLE" "RXAHAND.ASSEMBLE" "RXASM.EXEC"
                        "HOSTPLI.EXEC" "PLPROC.PLI" "PLMAIN.PLI" "PLUS.PLI" "PLMIX.PLI" "PLF77.FORTRAN" "PLASM.ASSEMBLE" "PLFROMC.C" "PLLOOP.PLI" "PLNUM.PLI" "PLMEM.PLI" "PLKEY.PLI" "PLPANEL.PLI" "PLDEMO.PLI" "PLBATCH.PLI" "PLLIB.PLI" "PLSTR.PLI" "PLSOCK.PLI" "PLVSAM.PLI" "PLMVS.JCL" "PLVSE.JCL" "CBTX.COBOL" "CBTXM.JCL" "CBTXV.JCL" "C90BATCH.C" "COBMVS.JCL" "COBVSE.JCL" "COBCALL.COBOL" "COBSUB.COBOL" "COBARGS.COPY" "COBITEM.COPY" "COBNUM.COBOL" "COBTABLE.COBOL" "COBFILE.COBOL" "COBDEMO.COBOL" "COBREAD.COBOL" "DOT77.FORTRAN" "DEMO77.FORTRAN" "ENTRY77.FORTRAN" "IO77.FORTRAN" "FMT77.FORTRAN" "PIPEDEMO.EXEC" "TCPDEMO.C" "TCPDEMO.EXEC" "SOCKDEMO.EXEC" "CICSC.C" "CICFORM.C" "CICSMVS.JCL" "CICSVSE.JCL" "PAIR.PANEL" "SHOWPAIR.C" "STEMCALL.C" "RETVAL.EXEC" "GETPAIR.EXEC" "CAPTURE.EXEC" "CMDSTEM.EXEC" "ASMCALL.C" "CALLASM.ASSEMBLE" "CADD.C" "ASMSVC.EXEC" "ASMIVSE.JCL"
                        "POSIX.JCL" "NATIVE.JCL" "PROCESS.JCL" "PROCCTL.JCL" "SYNC.JCL" "SHMEM.JCL" "PIPEIPC.JCL" "MSGQUE.JCL" "NIPCSRV.JCL" "NIPCCLI.JCL" "NIPCCLR.JCL" "CLOCK.JCL" "ASMIX.JCL"]]
            [(.replace member "." " ") (assets/text (str (cond ( #{"PLMVS.JCL" "PLVSE.JCL" "FTTXM.JCL" "FTTXV.JCL" "F77M.JCL" "F77V.JCL" "CBTXM.JCL" "CBTXV.JCL" "COBMVS.JCL" "COBVSE.JCL"} member) "CMS/" (#{"CICSVSE.JCL" "ASMIVSE.JCL"} member) "VSE/" (.endsWith member ".JCL") "MVS/" :else "CMS/") member))]))))


(defn ^{:static true :edit "2026-12-20"} install-demo!
  "Install sample files in the lab."
  [host tok]
  (locking host
    (let [existing (set (cp/command! host tok "FILELIST A"))]
      (doseq [[id data] (demo-files) :when (not (existing (str id " A")))]
        (cp/command! host tok (str "WRITE " id " A " data)))
      "CLIENT demo installed. Existing files preserved.")))


(defn ^{:static true :edit "2026-12-27"} install-list-examples!
  "Copy only missing HOST and list examples to the logged-in user's A disk."
  [host tok]
  (locking host
    (let [examples (filter (fn [[id _]] (re-find #"^(LST|HOST|PUT|USERDIR |USERINFO )" id)) (demo-files))
          existing (set (cp/command! host tok "FILELIST A"))
          missing (remove (fn [[id _]] (existing (str id " A"))) examples)]
      (doseq [[id data] missing]
        (cp/command! host tok (str "WRITE " id " A " data)))
      (str "Installed " (count missing) " HOST/list members. Existing members preserved."))))


(defn ^{:static true :edit "2026-12-20"} create!
  "Create the CP laboratory with its disks."
  [dir]
  (let [root (.getAbsoluteFile (io/file dir))
      _ (hio/call! (fn []
                      (when-not (.exists root)
                        (Files/createDirectory (.toPath root) (make-array java.nio.file.attribute.FileAttribute 0)))
                      (when (seq (remove #{".DS_Store"} (.list root)))
                        (throw (ex-info "Expected empty state directory or existing cp.edn" {})))
                      (Files/createFile (.toPath (io/file root ".initializing")) (make-array java.nio.file.attribute.FileAttribute 0))))
      file (str (io/file root "main191.fba"))
      mapping {:kind :fba :mode "RW" :path file :start 2 :length 1022}
      write #(fs/operate mapping :write %1 %2)]
  (disk/format! file :fba "LAB001" 1024)
  (fs/operate mapping :init nil nil)
  (with-open [host (cp/open! (str root))]
    (cp/register! host "LAB001" :fba file)
    (cp/admin! host "ASSIGN DISK MAIN 191 LAB001 2 1022 RW")
    (doseq [member ["GRAPH" "TOTAL" "HELLO" "RECORDS" "TEMPLATE" "RXPANEL"]]
      (write (str member " EXEC") (assets/text (str "CMS/" member ".EXEC"))))
    (doseq [m ["PROFILE" "STAMP"]] (write (str m " XEDIT") (assets/text (str "CMS/" m ".XEDIT"))))
    (doseq [[id value] (demo-files)] (write id value))
    (doseq [member ["CARDS" "HIGH" "DDFILE"]]
      (write (str member " C") (assets/text (str "CMS/" member ".C"))))
    (write "CIO JCL" (assets/text "MVS/CIO.JCL"))
    (write "CDEMO C" (assets/text "CMS/CDEMO.C"))
    (write "CALLC C" (assets/text "CMS/CALLC.C"))
    (write "CMSG EXEC" (assets/text "CMS/CMSG.EXEC"))
    (write "CBUILD JCL" (assets/text "VSE/CBUILD.JCL"))
    (write "CBATCH JCL" (assets/text "MVS/CBATCH.JCL"))
    (write "DEMO DATA" "Alpha\nBeta\nGamma\nDelta\nOmega")
    (write "BUILD EXEC" (assets/text "CMS/BUILD.EXEC"))
    (write "COUNT EXEC" (assets/text "CMS/COUNT.REXX"))
    (write "PROFILE EXEC" "/* REXX */\nsay 'CMS LAB READY'\naddress CMS 'SET SMSG OFF'\nexit rc")
    (write "ANSWER TEXT" (module/text-file (hio/call! (fn [] (with-open [in (io/input-stream (or (assets/resource "examples/ANSWER.TEXT") "examples/ANSWER.TEXT"))] (.readAllBytes in))))))
    (write "ANSWER ASSEMBLE" (assets/text "examples/answer.asm"))
    (write "DOT ASSEMBLE" (assets/text "examples/fortran.asm"))
    (cp/admin! host "INSTALL CMS MAIN ABC")
    (cp/admin! host "INSTALL CMS EPROP AB"))
    (hio/call! (fn [] (Files/delete (.toPath (io/file root ".initializing")))))
    (str root)))


(defn ^{:static true :edit "2026-12-20"} vse-demo!
  "Provides the VSE sample jobs on the CMS disk."
  [host tok]
  (locking host
    (let [existing (set (cp/command! host tok "FILELIST A"))]
      (doseq [member ["CICBUILD.JCL" "CICPAN.ASSEMBLE" "COMPILE.JCL" "HELLOV.ASSEMBLE" "RUNV.JCL" "COPYJOB.JCL" "VCOPY.ASSEMBLE" "VSJOB.JCL" "VSPACK.JCL" "VCLIENT.ASSEMBLE" "FETCH.JCL"]
              :let [id (clojure.string/replace member "." " ")] :when (not (existing (str id " A")))]
        (cp/write-member! host tok (str id " A") (assets/text (str "VSE/" member))))
      "VSE examples installed. Existing files preserved.")))
