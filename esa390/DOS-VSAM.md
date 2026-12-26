# DOS/VSE dedicated VSAM volumes (0.65.0)

[VSAM guide](VSAM.md) · [DOS/VSE](VSE/README.md) · [CP](CP.md) ·
[Release](RELEASE-0.65.0.md)

The existing Java `esa390.dasd.Volume` driver already supplies labeled
DOS/VSE logical geometry, directories and extents; `esa390.dasd.Vsam`
supplies catalogs and KSDS, ESDS, RRDS, VRRDS and LDS operations. Version
0.65.0 adds provisioning a separate dedicated DOS VSAM disk with a
VOL1 label, an initialized named master catalog and a separate virtual
device, retaining the existing VSE system volume. It uses those drivers
rather than inventing a second incompatible image.

## Provision a new disk

At the authorized MAIN console, through OPERATOR (replace IDs/geometry
as needed; the VSE guest must be offline):

```text
MSG OPERATOR CREATE USER VSE 1M
MSG OPERATOR INSTALL VSE VSE 150 VSE001 8 MAIN
MSG OPERATOR INSTALL VSAM VSE 151 VSAM01 4 DOS.CAT
QUERY VTOC VSE
QUERY LISTCAT VSE
```

Syntax: INSTALL VSAM userid address serial cylinders catalog.
The address (three hex digits) and serial (one to six characters)
must be unused; cylinders 1..1024; catalog is a valid DOS dataset
name, not reserved MASTER. The new image VSAM01.vsam is create-only;
existing images are never reformatted. At most 16 dedicated VSAM
packs per VSE guest. CP's existing scoped INSTALL VSAM privilege
and MAIN delegation apply; a normal user cannot grant itself access.
The VM owns the full RW JCL device, and configured CMS submitters
use the usual VSE job permissions. Direct DROP DISK is refused while
the disk is installed. Back up the entire state directory (the volume
and its catalog are both portable). QUERY VTOC and LISTCAT include
a volume field to distinguish results across packs.

## IDCAMS and a VSE program

The supplied [VSPACK.JCL](VSE/VSPACK.JCL) creates a KSDS on VSAM01
using the new catalog, then uses the existing VCLIENT and VSLIST
sample programs. Load it and the existing VSE samples (VSEDEMO)
onto the CMS submitter and run:

```text
VSEDEMO
SUBMIT VSPACK JCL A TO VSE
RECEIVE VSE
QUERY LISTCAT VSE
```

IDCAMS VOLUMES(VSAM01) explicitly selects a mounted pack. A
DLBL name,'DOS.ORDERS',,VSAM searches the mounted packs, refusing
ambiguous names rather than opening the wrong cluster. Existing
VSE jobs without VOLUMES still use their original system volume.

```text
// JOB VSPACK
// EXEC IDCAMS,SIZE=AUTO
 DEFINE CLUSTER (NAME(DOS.ORDERS) INDEXED KEYS(4 0) -
 RECORDSIZE(32 32) CATALOG(DOS.CAT) VOLUMES(VSAM01))
 LISTCAT VOLUMES(VSAM01)
/*
// DLBL CLIENTS,'DOS.ORDERS',,VSAM
// EXEC VCLIENT
// DLBL INFILE,'DOS.ORDERS',,VSAM
// EXEC VSLIST
/&
```

## Java-backed direct API

Trusted host Clojure REPL:

```clojure
(require '[esa390.vsam :as vs] '[esa390.dasd :as d])
(vs/format-vse! "orders.vsam" "DOS002" 4 "DOS.CAT")
(with-open [v (d/mount "orders.vsam")]
  (vs/define! v {:name "ORDERS" :org :KSDS :catalog "DOS.CAT"
                 :keys [4 0] :max 32})
  (with-open [h (vs/open v "ORDERS")]
    (vs/put! h 0 (d/encode "0001Example" 32))
    (println (vs/text (vs/fetch h "0001")))))
```

The current Java format is the project's **logical ESADASD/Vsam
format**, not IBM's physical DOS/VSE VTOC, VSAM CI/CA, VVDS/BCS or
Hercules-compatible raw disk. It follows the modeled DOS label,
catalog, DLBL and IDCAMS workflow, but cannot be mounted on original
IBM DOS/VSE. The existing VSAM limitations (no alternate indexes,
journaling, native control blocks or multi-volume cluster spanning)
remain. A new Java driver would only be necessary for actual IBM
binary interchange, which is not implemented here.

Test: [release65_test.clj](test/esa390/release65_test.clj) provisions
the second disk via CP, runs real VSAM batch operations, verifies
authorization and duplicate protection, and reopens stored records
after CP restart.
