# SVC reference · z/OS V1R13

Source is [IBM MVS Diagnosis Reference, chapter 4, tables 4-1 and 4-2](https://publibfp.boulder.ibm.com/epubs/pdf/iea2v2c0.pdf#page=120). The profile shows macro mappings and selected service names. The exact subfunction may depend on registers and parameter lists. The names describe the intended service. All entries are stubs first.

| Decimal | Hex | Macro or service | Function | Stub |
|---:|---|---|---|---|
| 0 | 00 | EXCP / XDAP | Launching a channel program | `svc-000` |
| 1 | 01 | WAIT / WAITR / PRTOV | Waiting for events or handling printer overflow | `svc-001` |
| 2 | 02 | POST | Report event as occurring | `svc-002` |
| 3 | 03 | EXIT | Return control to the system | `svc-003` |
| 4 | 04 | GETMAIN | Request memory under 16 MiB (R) | `svc-004` |
| 5 | 05 | FREEMAIN | Return memory | `svc-005` |
| 6 | 06 | LINK / LINKX | Calling the module with return | `svc-006` |
| 7 | 07 | XCTL / XCTLX | Transfer control to another module | `svc-007` |
| 8 | 08 | LOAD | Loading module | `svc-008` |
| 9 | 09 | DELETE | Release module reference | `svc-009` |
| 10 | 0A | GETMAIN / FREEMAIN | Manage memory under 16 MiB | `svc-010` |
| 11 | 0B | TIME | Time and date of the request | `svc-011` |
| 12 | 0C | SYNCH / SYNCHX | Initiate a synchronous routine call | `svc-012` |
| 13 | 0D | ABEND | Report abnormal ending | `svc-013` |
| 14 | 0E | SPIE | Setting up the treatment of program interruptions | `svc-014` |
| 15 | 0F | ERREXCP | Processing I/O errors | `svc-015` |
| 16 | 10 | PURGE | Taking I/O Orders from Queue | `svc-016` |
| 17 | 11 | RESTORE | Restoring I/O Orders | `svc-017` |
| 18 | 12 | BLDL / FIND | Search for directory entries (type D) | `svc-018` |
| 19 | 13 | OPEN | Opening up data stocks | `svc-019` |
| 20 | 14 | CLOSE | Closing data stocks | `svc-020` |
| 21 | 15 | STOW | Modify the PDS directory | `svc-021` |
| 22 | 16 | OPEN | Open with TYPE=J | `svc-022` |
| 23 | 17 | CLOSE | Temporary closing with TYPE=T | `svc-023` |
| 24 | 18 | DEVTYPE | Querying device type | `svc-024` |
| 25 | 19 | TRKBAL | Calculate the remaining space of a lane | `svc-025` |
| 26 | 1A | CATALOG / INDEX / LOCATE | Editing or searching for catalogue entries | `svc-026` |
| 27 | 1B | OBTAIN | Read DSCB from the VTOC | `svc-027` |
| 28 | 1C | RESERVED | Reserved in the reference profile | `svc-028` |
| 29 | 1D | SCRATCH | Delete the data | `svc-029` |
| 30 | 1E | RENAME | Rename the data stock | `svc-030` |
| 31 | 1F | FEOV | Enforce the exchange of data carriers | `svc-031` |
| 32 | 20 | REALLOC | Changes in allocation | `svc-032` |
| 33 | 21 | IOHALT | I/O stop | `svc-033` |
| 34 | 22 | MGCR / MGCRE / QEDIT | Request system command or queue change | `svc-034` |
| 35 | 23 | WTO / WTOR | Output operator message with optional response | `svc-035` |
| 36 | 24 | WTL | Write protocol message | `svc-036` |
| 37 | 25 | SEGLD / SEGWT | Load or wait for overlay segment | `svc-037` |
| 38 | 26 | RESERVED | Reserved in the reference profile | `svc-038` |
| 39 | 27 | LABEL | Processing of data carrier identification | `svc-039` |
| 40 | 28 | EXTRACT | Extracting system information | `svc-040` |
| 41 | 29 | IDENTIFY | Announce additional program entry | `svc-041` |
| 42 | 2A | ATTACH / ATTACHX | Launching the saucer | `svc-042` |
| 43 | 2B | CIRB | Create an interrupt request block | `svc-043` |
| 44 | 2C | CHAP | Change the task priority | `svc-044` |
| 45 | 2D | OVLYBRCH | Overlay Branching | `svc-045` |
| 46 | 2E | STIMERM / TTIMER | Check or cancel timers | `svc-046` |
| 47 | 2F | STIMER / STIMERM | Setting timers | `svc-047` |
| 48 | 30 | DEQ | Release resource lock | `svc-048` |
| 49 | 31 | RESERVED | Reserved in the reference profile | `svc-049` |
| 50 | 32 | RESERVED | Reserved in the reference profile | `svc-050` |
| 51 | 33 | SDUMP / SDUMPX / SNAP / SNAPX | Requesting a storage image | `svc-051` |
| 52 | 34 | RESTART | Request for restart | `svc-052` |
| 53 | 35 | RELEX | Giving up exclusive control | `svc-053` |
| 54 | 36 | DISABLE | Locking interruptions | `svc-054` |
| 55 | 37 | EOV | Processing of data carrier ends | `svc-055` |
| 56 | 38 | ENQ / RESERVE | Coordinate resource access | `svc-056` |
| 57 | 39 | FREEDBUF | Release data buffers | `svc-057` |
| 58 | 3A | RELBUF / REQBUF | Releasing or requesting buffers | `svc-058` |
| 59 | 3B | OLTEP | Support online device testing | `svc-059` |
| 60 | 3C | ESTAE / STAE | Register error handling routine | `svc-060` |
| 61 | 3D | INTERNAL | No macro is given in Table 4-1 | `svc-061` |
| 62 | 3E | DETACH | Separating the saucer | `svc-062` |
| 63 | 3F | CHKPT | Create a restart point | `svc-063` |
| 64 | 40 | RDJFCB | Read the Job File Control Block | `svc-064` |
| 65 | 41 | RESERVED | Reserved in the reference profile | `svc-065` |
| 66 | 42 | BTAMTEST | Request BTAM test | `svc-066` |
| 67 | 43 | RESERVED | Reserved in the reference profile | `svc-067` |
| 68 | 44 | SYNADAF / SYNADRLS | Create or release I/O error text | `svc-068` |
| 69 | 45 | BSP | Reset a block | `svc-069` |
| 70 | 46 | GSERV | Calling for graphics services | `svc-070` |
| 71 | 47 | ASGNBFR / BUFINQ / RLSEBFR | Assign, query or return buffers | `svc-071` |
| 72 | 48 | INTERNAL | No macro is given in Table 4-1 | `svc-072` |
| 73 | 49 | SPAR | Priority of an Attention Routine | `svc-073` |
| 74 | 4A | DAR | Calling system service DAR | `svc-074` |
| 75 | 4B | DQUEUE | Calling queue service | `svc-075` |
| 76 | 4C | INTERNAL | No macro is given in Table 4-1 | `svc-076` |
| 77 | 4D | RESERVED | Reserved in the reference profile | `svc-077` |
| 78 | 4E | LSPACE | Determining the free space of a data carrier | `svc-078` |
| 79 | 4F | STATUS | Controlling task status | `svc-079` |
| 80 | 50 | RESERVED | Reserved in the reference profile | `svc-080` |
| 81 | 51 | SETDEV / SETPRT | Change device or printer settings | `svc-081` |
| 82 | 52 | RESERVED | Reserved in the reference profile | `svc-082` |
| 83 | 53 | SMFEWTM / SMFWTM | Write SMF dataset | `svc-083` |
| 84 | 54 | GRAPHICS | Request for graphics processing | `svc-084` |
| 85 | 55 | INTERNAL | No macro is given in Table 4-1 | `svc-085` |
| 86 | 56 | ATLAS | Obsolete ATLAS service | `svc-086` |
| 87 | 57 | DOM | Remove operator message | `svc-087` |
| 88 | 58 | RESERVED | Reserved in the reference profile | `svc-088` |
| 89 | 59 | RESERVED | Reserved in the reference profile | `svc-089` |
| 90 | 5A | RESERVED | Reserved in the reference profile | `svc-090` |
| 91 | 5B | VOLSTAT | Request of data carrier status | `svc-091` |
| 92 | 5C | TCBEXCP | Request I/O count for a task | `svc-092` |
| 93 | 5D | TGET / TPG / TPUT | Perform terminal input and output | `svc-093` |
| 94 | 5E | GTDEVSIZ / GTSIZE / GTTERM / STATTN / STAUTOCP / STAUTOLN / STBREAK / STCC / STCLEAR / STCOM / STFSMODE / STLINENO / STSIZE / STTMPMD / STTRAN / TCLEARQ | Control terminal parameters and queue | `svc-094` |
| 95 | 5F | SYSEVENT | Report system event | `svc-095` |
| 96 | 60 | STAX | Setting up an Attention-Exit | `svc-096` |
| 97 | 61 | INTERNAL | No macro is given in Table 4-1 | `svc-097` |
| 98 | 62 | PROTECT | Managing protection attributes | `svc-098` |
| 99 | 63 | DYNALLOC | Dynamically assign or release data sets | `svc-099` |
| 100 | 64 | INTERNAL | No macro is given in Table 4-1 | `svc-100` |
| 101 | 65 | QTIP | Connecting TSO/E and MCP across address spaces | `svc-101` |
| 102 | 66 | AQCTL | Request AQCTL service | `svc-102` |
| 103 | 67 | XLATE | Translating characters | `svc-103` |
| 104 | 68 | TOPCTL | Request terminal control | `svc-104` |
| 105 | 69 | IMGLIB | Use image library | `svc-105` |
| 106 | 6A | RESERVED | Reserved in the reference profile | `svc-106` |
| 107 | 6B | MODESET | Change execution mode or protection key | `svc-107` |
| 108 | 6C | RESERVED | Reserved in the reference profile | `svc-108` |
| 109 | 6D | ESR / ESPIE / IFAUSAGE / MFDATA / MFSTART / MSGDISP / OUTADD / OUTDEL | Select advanced services of type 4 | `svc-109` |
| 110 | 6E | RESERVED | Reserved in the reference profile | `svc-110` |
| 111 | 6F | INTERNAL | No macro is given in Table 4-1 | `svc-111` |
| 112 | 70 | PGRLSE | Sharing Virtual Sites | `svc-112` |
| 113 | 71 | PGANY / PGFIX / PGFREE / PGLOAD / PGOUT | Manage pages in main memory | `svc-113` |
| 114 | 72 | EXCPVR | Start channel program with real addresses | `svc-114` |
| 115 | 73 | RESERVED | Reserved in the reference profile | `svc-115` |
| 116 | 74 | ESR / CALLDISP / CHNGNTRY / IECTATNR / IECTCHGA / IECTRDTI / RESETPL | Select Advanced Services of Type 1 | `svc-116` |
| 117 | 75 | DEBCHK | Checking the Data Extent Block | `svc-117` |
| 118 | 76 | RESERVED | Reserved in the reference profile | `svc-118` |
| 119 | 77 | TESTAUTH | Checking for eligibility | `svc-119` |
| 120 | 78 | GETMAIN / FREEMAIN | Manage memory above the 16-MiB limit | `svc-120` |
| 121 | 79 | VSAM | Internal VSAM call without macro | `svc-121` |
| 122 | 7A | ESR / EVENTS / LINK / LOAD / XCTL / STIMERE / VALIDATE | Select Advanced Services of Type 2 | `svc-122` |
| 123 | 7B | PURGEDQ | Remove queue entries | `svc-123` |
| 124 | 7C | TPIO | Request teleprocessing I/O | `svc-124` |
| 125 | 7D | EVENTS | Managing Events (Type 1) | `svc-125` |
| 126 | 7E | RESERVED | Reserved in the reference profile | `svc-126` |
| 127 | 7F | RESERVED | Reserved in the reference profile | `svc-127` |
| 128 | 80 | RESERVED | Reserved in the reference profile | `svc-128` |
| 129 | 81 | RESERVED | Reserved in the reference profile | `svc-129` |
| 130 | 82 | RACHECK | Checking resource access | `svc-130` |
| 131 | 83 | RACINIT | Initialize the security environment | `svc-131` |
| 132 | 84 | RACLIST | Provide RACF profiles | `svc-132` |
| 133 | 85 | RACDEF | Managing Resource Profile | `svc-133` |
| 134 | 86 | RESERVED | Reserved in the reference profile | `svc-134` |
| 135 | 87 | RESERVED | Reserved in the reference profile | `svc-135` |
| 136 | 88 | RESERVED | Reserved in the reference profile | `svc-136` |
| 137 | 89 | ESR | Select advanced services of type 6 | `svc-137` |
| 138 | 8A | PGSER | Requesting a page service | `svc-138` |
| 139 | 8B | CVAF / CVAFDIR / CVAFDSM / CVAFSEQ / CVAFVOL / CVAFVRF | Access VTOC and Index | `svc-139` |
| 140 | 8C | UNLISTED | Not listed in Table 4-1 | `svc-140` |
| 141 | 8D | UNLISTED | Not listed in Table 4-1 | `svc-141` |
| 142 | 8E | UNLISTED | Not listed in Table 4-1 | `svc-142` |
| 143 | 8F | CIPHER / EMK / GENKEY / RETKEY | Choosing Crypto Service | `svc-143` |
| 144 | 90 | INTERNAL | No macro is given in Table 4-1 | `svc-144` |
| 145 | 91 | RESERVED | Reserved in the reference profile | `svc-145` |
| 146 | 92 | BPESVC | Calling up BPESVC system service | `svc-146` |
| 147 | 93 | UNLISTED | Not listed in Table 4-1 | `svc-147` |
| 148 | 94 | UNLISTED | Not listed in Table 4-1 | `svc-148` |
| 149 | 95 | UNLISTED | Not listed in Table 4-1 | `svc-149` |
| 150 | 96 | UNLISTED | Not listed in Table 4-1 | `svc-150` |
| 151 | 97 | UNLISTED | Not listed in Table 4-1 | `svc-151` |
| 152 | 98 | UNLISTED | Not listed in Table 4-1 | `svc-152` |
| 153 | 99 | UNLISTED | Not listed in Table 4-1 | `svc-153` |
| 154 | 9A | UNLISTED | Not listed in Table 4-1 | `svc-154` |
| 155 | 9B | UNLISTED | Not listed in Table 4-1 | `svc-155` |
| 156 | 9C | UNLISTED | Not listed in Table 4-1 | `svc-156` |
| 157 | 9D | UNLISTED | Not listed in Table 4-1 | `svc-157` |
| 158 | 9E | UNLISTED | Not listed in Table 4-1 | `svc-158` |
| 159 | 9F | UNLISTED | Not listed in Table 4-1 | `svc-159` |
| 160 | A0 | UNLISTED | Not listed in Table 4-1 | `svc-160` |
| 161 | A1 | UNLISTED | Not listed in Table 4-1 | `svc-161` |
| 162 | A2 | UNLISTED | Not listed in Table 4-1 | `svc-162` |
| 163 | A3 | UNLISTED | Not listed in Table 4-1 | `svc-163` |
| 164 | A4 | UNLISTED | Not listed in Table 4-1 | `svc-164` |
| 165 | A5 | UNLISTED | Not listed in Table 4-1 | `svc-165` |
| 166 | A6 | UNLISTED | Not listed in Table 4-1 | `svc-166` |
| 167 | A7 | UNLISTED | Not listed in Table 4-1 | `svc-167` |
| 168 | A8 | UNLISTED | Not listed in Table 4-1 | `svc-168` |
| 169 | A9 | UNLISTED | Not listed in Table 4-1 | `svc-169` |
| 170 | AA | UNLISTED | Not listed in Table 4-1 | `svc-170` |
| 171 | AB | UNLISTED | Not listed in Table 4-1 | `svc-171` |
| 172 | AC | UNLISTED | Not listed in Table 4-1 | `svc-172` |
| 173 | AD | UNLISTED | Not listed in Table 4-1 | `svc-173` |
| 174 | AE | UNLISTED | Not listed in Table 4-1 | `svc-174` |
| 175 | AF | UNLISTED | Not listed in Table 4-1 | `svc-175` |
| 176 | B0 | UNLISTED | Not listed in Table 4-1 | `svc-176` |
| 177 | B1 | UNLISTED | Not listed in Table 4-1 | `svc-177` |
| 178 | B2 | UNLISTED | Not listed in Table 4-1 | `svc-178` |
| 179 | B3 | UNLISTED | Not listed in Table 4-1 | `svc-179` |
| 180 | B4 | UNLISTED | Not listed in Table 4-1 | `svc-180` |
| 181 | B5 | UNLISTED | Not listed in Table 4-1 | `svc-181` |
| 182 | B6 | UNLISTED | Not listed in Table 4-1 | `svc-182` |
| 183 | B7 | UNLISTED | Not listed in Table 4-1 | `svc-183` |
| 184 | B8 | UNLISTED | Not listed in Table 4-1 | `svc-184` |
| 185 | B9 | UNLISTED | Not listed in Table 4-1 | `svc-185` |
| 186 | BA | UNLISTED | Not listed in Table 4-1 | `svc-186` |
| 187 | BB | UNLISTED | Not listed in Table 4-1 | `svc-187` |
| 188 | BC | UNLISTED | Not listed in Table 4-1 | `svc-188` |
| 189 | BD | UNLISTED | Not listed in Table 4-1 | `svc-189` |
| 190 | BE | UNLISTED | Not listed in Table 4-1 | `svc-190` |
| 191 | BF | UNLISTED | Not listed in Table 4-1 | `svc-191` |
| 192 | C0 | UNLISTED | Not listed in Table 4-1 | `svc-192` |
| 193 | C1 | UNLISTED | Not listed in Table 4-1 | `svc-193` |
| 194 | C2 | UNLISTED | Not listed in Table 4-1 | `svc-194` |
| 195 | C3 | UNLISTED | Not listed in Table 4-1 | `svc-195` |
| 196 | C4 | UNLISTED | Not listed in Table 4-1 | `svc-196` |
| 197 | C5 | UNLISTED | Not listed in Table 4-1 | `svc-197` |
| 198 | C6 | UNLISTED | Not listed in Table 4-1 | `svc-198` |
| 199 | C7 | UNLISTED | Not listed in Table 4-1 | `svc-199` |
| 200 | C8 | UNLISTED | Not listed in Table 4-1 | `svc-200` |
| 201 | C9 | UNLISTED | Not listed in Table 4-1 | `svc-201` |
| 202 | CA | UNLISTED | Not listed in Table 4-1 | `svc-202` |
| 203 | CB | UNLISTED | Not listed in Table 4-1 | `svc-203` |
| 204 | CC | UNLISTED | Not listed in Table 4-1 | `svc-204` |
| 205 | CD | UNLISTED | Not listed in Table 4-1 | `svc-205` |
| 206 | CE | UNLISTED | Not listed in Table 4-1 | `svc-206` |
| 207 | CF | UNLISTED | Not listed in Table 4-1 | `svc-207` |
| 208 | D0 | UNLISTED | Not listed in Table 4-1 | `svc-208` |
| 209 | D1 | UNLISTED | Not listed in Table 4-1 | `svc-209` |
| 210 | D2 | UNLISTED | Not listed in Table 4-1 | `svc-210` |
| 211 | D3 | UNLISTED | Not listed in Table 4-1 | `svc-211` |
| 212 | D4 | UNLISTED | Not listed in Table 4-1 | `svc-212` |
| 213 | D5 | UNLISTED | Not listed in Table 4-1 | `svc-213` |
| 214 | D6 | UNLISTED | Not listed in Table 4-1 | `svc-214` |
| 215 | D7 | UNLISTED | Not listed in Table 4-1 | `svc-215` |
| 216 | D8 | UNLISTED | Not listed in Table 4-1 | `svc-216` |
| 217 | D9 | UNLISTED | Not listed in Table 4-1 | `svc-217` |
| 218 | DA | UNLISTED | Not listed in Table 4-1 | `svc-218` |
| 219 | DB | UNLISTED | Not listed in Table 4-1 | `svc-219` |
| 220 | DC | UNLISTED | Not listed in Table 4-1 | `svc-220` |
| 221 | DD | UNLISTED | Not listed in Table 4-1 | `svc-221` |
| 222 | DE | UNLISTED | Not listed in Table 4-1 | `svc-222` |
| 223 | DF | UNLISTED | Not listed in Table 4-1 | `svc-223` |
| 224 | E0 | UNLISTED | Not listed in Table 4-1 | `svc-224` |
| 225 | E1 | UNLISTED | Not listed in Table 4-1 | `svc-225` |
| 226 | E2 | UNLISTED | Not listed in Table 4-1 | `svc-226` |
| 227 | E3 | UNLISTED | Not listed in Table 4-1 | `svc-227` |
| 228 | E4 | UNLISTED | Not listed in Table 4-1 | `svc-228` |
| 229 | E5 | UNLISTED | Not listed in Table 4-1 | `svc-229` |
| 230 | E6 | UNLISTED | Not listed in Table 4-1 | `svc-230` |
| 231 | E7 | UNLISTED | Not listed in Table 4-1 | `svc-231` |
| 232 | E8 | UNLISTED | Not listed in Table 4-1 | `svc-232` |
| 233 | E9 | UNLISTED | Not listed in Table 4-1 | `svc-233` |
| 234 | EA | UNLISTED | Not listed in Table 4-1 | `svc-234` |
| 235 | EB | UNLISTED | Not listed in Table 4-1 | `svc-235` |
| 236 | EC | UNLISTED | Not listed in Table 4-1 | `svc-236` |
| 237 | ED | UNLISTED | Not listed in Table 4-1 | `svc-237` |
| 238 | EE | UNLISTED | Not listed in Table 4-1 | `svc-238` |
| 239 | EF | UNLISTED | Not listed in Table 4-1 | `svc-239` |
| 240 | F0 | UNLISTED | Not listed in Table 4-1 | `svc-240` |
| 241 | F1 | UNLISTED | Not listed in Table 4-1 | `svc-241` |
| 242 | F2 | UNLISTED | Not listed in Table 4-1 | `svc-242` |
| 243 | F3 | UNLISTED | Not listed in Table 4-1 | `svc-243` |
| 244 | F4 | UNLISTED | Not listed in Table 4-1 | `svc-244` |
| 245 | F5 | UNLISTED | Not listed in Table 4-1 | `svc-245` |
| 246 | F6 | UNLISTED | Not listed in Table 4-1 | `svc-246` |
| 247 | F7 | UNLISTED | Not listed in Table 4-1 | `svc-247` |
| 248 | F8 | UNLISTED | Not listed in Table 4-1 | `svc-248` |
| 249 | F9 | UNLISTED | Not listed in Table 4-1 | `svc-249` |
| 250 | FA | UNLISTED | Not listed in Table 4-1 | `svc-250` |
| 251 | FB | UNLISTED | Not listed in Table 4-1 | `svc-251` |
| 252 | FC | UNLISTED | Not listed in Table 4-1 | `svc-252` |
| 253 | FD | UNLISTED | Not listed in Table 4-1 | `svc-253` |
| 254 | FE | UNLISTED | Not listed in Table 4-1 | `svc-254` |
| 255 | FF | UNLISTED | Not listed in Table 4-1 | `svc-255` |

[Documentation index](DOCUMENTATION.md) · [Source index](SOURCES.md)

## Project-specific SVC 254

The runtime installs a private C interpreter service independently of the catalogued IBM SVC names. See [C/assembler calling conventions](C-ASSEMBLER.md) for positive and negative length descriptors, register layout, fullword pointer lists, and runnable source examples.
