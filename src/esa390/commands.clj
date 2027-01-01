;; Command ownership, examples and supported operands are documented in COMMAND-LINES.md.
(ns esa390.commands
  "Command dictionaries and explicit environment selection. See COMMAND-LINES.md."
  (:require [clojure.string :as s]))


(defn ^{:static true :edit "2026-12-21"} words
  "Build a membership set from the command catalog."
  [text] (set (s/split text #"\s+")))


(def cms-reference (words "ACCESS ACCESSMO AMSERV ASMGEND ASSEMBLE ASSGN BROWSE CATCHECK CLRSCRN CMDCALL CMSBATCH COMPARE CONWAIT COPYFILE ICONV CP CREATE CSLGEN CSLLIST CSLMAP CSRBDICV CSRCMPEV DCSSGEN DEBUG DEFAULTS DELETE DEPRINT DESBUF DEVTYPE DIRATTR DIRLIST DISK DLBL DOSGEN DOSLIB DOSLKED DROPBUF DSERV EDIT ERASE ESERV ETRACE EXEC EXECDROP EXECIO EXECLOAD EXECMAP EXECOS EXECSTAT EXECUPDT FETCH FILEATTR FILEDEF FILELIST FILESTCK FINDSTAK FINIS FIXCENT FLST FORMAT GENCMD GENDIRT GENMOD GENMSG GETFMADR GLOBAL GLOBALV GRANT HELP HELPCONV IDENTIFY IMMCMD INCLUDE LABELDEF LANGGEN LANGMERG LISTDIR LISTDS LISTFILE LISTIO LKED LOAD LOADLIB LOADMOD MACLIB MACLIST MAKEBUF MODMAP MOREHELP MOVEFILE NAMEFIND NAMES NETDATA NETLCNVT NOTE NUCXDROP NUCXLOAD NUCXMAP OPTION OSRUN PARSECMD PEEK PIPE PIPMOD PRELOAD PRINT PROGMAP PSCREEN PSERV PUNCH QUERY RDR RDRLIST READCARD RECEIVE RELEASE RELOCATE RENAME REPRINT RESERVE RETURN REVOKE RSERV RTNDROP RTNLOAD RTNMAP RTNSTATE RUN SADT SAMGEN SAMPNSS SAVEFD SEGGEN SEGMENT SENDFILE SENTRIES SET SETKEY SETPRT SHRLDR SORT SSERV STAG START STATE STATEW ESTATE ESTATEW STDEBUG STORMAP SUBPMAP SVCTRACE SYNONYM TAPE TAPEMAC TAPPDS TELL TERSE TRACECTL TXTLIB TYPE UPDATE USERID VALIDATE VMFLKED VMFLOAD VMFMAC VMFPLC VMFPLCD VMFPLC2 VMFTXT VMLINK VMSIZE VSCREEN WAKEUP WINDOW XEDIT XMITMSG XRDR YDISK ZAP"))


(def tso-reference (words "CALL CANCEL DELETE EDIT END EXEC EXECUTIL FREE HELP LINK LISTALC LISTBC LISTCAT LISTDS LOADGO LOGOFF LOGON MVSSERV OUTDES OUTPUT PRINTDS PROFILE PROTECT RECEIVE RENAME RUN SEND SMCOPY SMFIND SMPUT STATUS SUBMIT TERMINAL TEST TIME TRANSMIT TSOEXEC TSOLIB ALLOCATE ATTRIB ALLOCATE RACONVRT"))


(def mvs-reference (words "ACTIVATE CANCEL CHNGDUMP CMDS CONFIG CONTROL DEVSERV DISPLAY DUMP DUMPDS FORCE HALT IOACTION LIBRARY LOG LOGOFF LOGON MONITOR MODE MOUNT MODIFY PAGEADD PAGEDEL QUIESCE REPLY RESET ROUTE SEND SET SETALLOC SETAPPC SETAUTOR SETCEE SETCON SETETR SETGRS SETGTZ SETHS SETICSF SETIOS SETLOAD SETLOGR SETLOGRC SETMF SETOMVS SETPROG SETRRS SETSMF SETSMS SETSSI SETUNI SETXCF SLIP START STOP STOPMN SWAP SWITCH TRACE UNLOAD VARY WRITLOG DEVSERV DISPLAY SET SETPROG WRITELOG"))


(defn ^{:static true :edit "2026-12-21"} split-line
  "Uppercase only the verb. Preserve payload case and embedded newlines."
  [line]
  (let [[op tail] (s/split (s/triml (or line "")) #"\s+" 2)]
    [(s/upper-case op) tail]))


(defn ^{:static true :edit "2026-12-21"} unknown
  "An unimplemented guest command cannot enter the CP authorization path."
  [env op catalog]
  (throw (ex-info (str env " Unknown command " op (when (catalog op) " (not implemented)"))
                  {:environment env :command op :rc -3})))


(defn ^{:static true :edit "2026-12-21"} help
  "Report executable verbs separately from reference-only entries."
  [env commands reference topic]
  (let [name (s/upper-case (or topic ""))]
    (case name
      ("" "COMMANDS") (str env " commands: " (s/join " " (sort commands)))
      "MISSING" (s/join " " (sort (remove commands reference)))
      "REFERENCE" (s/join " " (sort reference))
      (if (commands name) (str env " " name " available") (unknown env name reference)))))


(defn ^{:static true :edit "2026-12-22"} password-request
  "Recognize CP password commands without treating an inline secret as an operand."
  [line]
  (when-let [[_ route tail] (re-matches #"(?is)\s*(?:CP\s+)?(?:(MSG\s+OPERATOR|ADMIN)\s+)?PASSWORD(?:\s+(.*?))?\s*" (or line ""))]
    (let [userid (when tail (s/upper-case (s/trim tail)))]
      {:userid (when (and userid (re-matches #"[A-Z0-9@$#]{1,8}" userid)) userid)
       :route (if (and route (re-find #"(?i)^MSG" route)) "MSG" "DIRECT")
       :qualified (boolean route)})))


(defn ^{:static true :edit "2026-12-22"} safe-password-line
  "Never echo or recall rejected extra password operands."
  [line]
  (if-let [request (password-request line)]
    (if (:userid request) line "PASSWORD [invalid operands]")
    line))


(def cp-verbs
  (words "QUERY SET Z MSG SMSG NOTE DEFINE RECEIVE LOGOFF DISC DISCO DISCON DISCONN DISCONNE DISCONNEC DISCONNECT ADMIN FORCE CREATE CHANGE DROP ASSIGN LINK DETACH INSTALL GRANT REVOKE SPOOL PUNCH PRINT READ HOLD FREE PURGE TRANSFER DRAIN START"))


(def cp-queries
  (words "TDISK HOST CLOCK TIMEZONE ZONE CODEPAGE USER USERS DIRECTORY NAMES RIGHTS TIME IO VTOC LISTCAT JOBS PHASES VSE USERID SYSTEM DISK STORAGE PROFILE LANGUAGE SMSG EMSG RDR READER PUN PUNCH PRT PRINTER"))


(def spool-devices (words "PRT PRINTER PUN PUNCH RDR READER"))


(defn ^{:static true :edit "2026-12-22"} user-query
  "Canonicalize user-directory and logged-on-list aliases before CP authorization."
  [line]
  (let [v (s/upper-case (s/trim (or line "")))]
    (cond (re-matches #"(?:Q|QUERY) GRANTS?(?:\s+\S+)?" v)
          (s/replace-first v #"(?:Q|QUERY) GRANTS?" "QUERY RIGHTS")
          (re-matches #"(?:Q|QUERY)\s+USERS?\s+\S+" v) (str "QUERY USER " (last (s/split v #"\s+")))
          (re-matches #"Q\s+DIRECTORY(?:\s+\S+)?" v) (str "QUERY" (subs v 1))
          (re-matches #"LIST\s+USERS" v) "QUERY USERS"
          (re-matches #"(?:Q|QUERY|LIST)\s+(?:ONLINE|LOGGEDON|LOGGED\s+ON)(?:\s+USERS)?" v) "QUERY NAMES"
          :else line)))


(defn ^{:static true :edit "2026-12-21"} cp-line?
  "Match only the CP operations supported by the host, including operand-sensitive collisions."
  [line]
  (let [[op arg] (s/split (s/upper-case (s/trim (user-query line))) #"\s+" 3)]
    (case op
      ("Q" "QUERY") (cp-queries arg)
      "Z" (#{"SMSG" "ON" "OFF"} arg)
      "DEFINE" (#{"T3390" "HOST" "STORAGE"} arg)
      "DELETE" (and (= arg "HOST") (boolean (re-find #"(?i)^DELETE\s+HOST\s+(?:UPLOAD|DOWNLOAD)(?:\s|$)" (s/trim line))))
      "DROP" (#{"USER" "DISK"} arg)
      "CHANGE" (= arg "USER")
      "DETACH" (or (= arg "DISK") (re-matches #"[A-F0-9]{3}" (or arg "")))
      ("ASSIGN" "LINK") (= arg "DISK")
      "INSTALL" (#{"CMS" "MVS" "CICS" "VSE" "DEFAULTS"} arg)
      "SET" (#{"HOST" "PRIVILEGE" "SMSG" "EMSG" "LOGIN" "CLOCK" "TIMEZONE" "ZONE" "CODEPAGE"} arg)
      "START" (spool-devices arg)
      "CREATE" (= arg "USER")
      ("GRANT" "REVOKE") (not= arg "AUTHORITY")
      "RECEIVE" (#{"MSG" "SMSG" "NOTE" "VSE" "MVS"} arg)
      (cp-verbs op))))


(defn ^{:static true :edit "2026-12-21"} cp-line
  "Validate a CP-only request before dispatch."
  [line]
  (let [line (user-query line) [op tail] (split-line line)
        cmd (if (= op "Q") (str "QUERY " tail) (or line ""))]
    (if (cp-line? cmd) cmd (unknown "CP" op cp-verbs))))
