# Developing Scheme 48 extensions with ESA/390

[0.83.8 Scheme 48 trust](SCHEME48-TRUST.md) covers GRANT userid HOST SCHEME48, REVOKE userid HOST SCHEME48 and QUERY HOST SCHEME48 userid. These use host interpreter privileges independently of transfer grants.

[Automatic Scheme 48 sessions and shared C/P installation](SCHEME48-AUTO.md)


Use the full host command processor for development. Publish a development image to the loopback helper to use your new procedures and syntax from CMS. All shell examples start in the installed project directory. Keep source under version control. Rebuild images for a different host or VM version.

## Build from the bundled distribution

Use a plain path without spaces, Python 3, a shell, tar, shasum, make and a working C toolchain. The test platform was Linux x86-64. macOS and Apple Silicon have not been tested.

    sh scheme48/build-host.sh
    sh scheme48/workshop.sh test

The first command verifies scheme48/scheme48-1.9.3.tgz, extracts a fresh s48ref tree, runs configure with CFLAGS=-O0, make vm, make image and builds the POSIX, SRFI-27, FFI test and R6RS shared libraries. It also regenerates 32-bit VM C, two-space GC C and the initial heap. Look for three matching pairs of hashes. The ordinary runtime uses s48ref/scheme48vm and s48ref/scheme48.image. The 32-bit initial image is a separate build product.

The workshop test prints 42 twice, with possible additional Scheme command processor output. To rebuild without replacing that tree, use a fresh name and point the workshop at it.

    sh scheme48/build-host.sh s48next
    export S48_HOME="$PWD/s48next"

For native extensions, start with the actual FFI examples and make rules in your extracted source tree. Read s48ref/doc/manual.pdf and s48ref/doc/hacking.txt. Host shared objects depend on the host ABI. CMS COBJ files cannot be loaded as Unix shared objects.

## Write a procedure and extend the language

Copy the workshop into a new directory you own. In each new shell, set S48_WORK again to the same absolute path.

    export S48_WORK="$HOME/s48-work-837"
    mkdir "$S48_WORK" && cp scheme48/workshop/* "$S48_WORK/"
    sh scheme48/workshop.sh repl

[packages.scm](scheme48/workshop/packages.scm) exports a procedure and a syntax binding. [math.scm](scheme48/workshop/math.scm) defines add-two and a hygienic syntax-rules macro called twice. The macro binds its argument once, so side effects happen only once. Enter these lines at the Scheme 48 prompt.

    ,config ,load packages.scm
    ,open vm-workshop
    (twice (add-two 19))

The result is 42. Edit math.scm in your working copy. Reload definitions into the package and try the expression again.

    ,in vm-workshop ,load math.scm
    (add-two 40)

When changing the package interface or macro expansion, restart from the ordinary image and reload packages and clients. Existing compiled uses of a macro may retain the prior expansion. Save your source separately. Choose a fresh image name before dumping. The following commands assume work.image does not already exist.

    ,dump work.image
    ,exit

In the shell, reopen the saved environment.

    sh scheme48/workshop.sh resume

Enter (twice (add-two 19)) and then ,exit. To serve this same image to CMS, run the following in a trusted, low-privilege host account.

    export S48_IMAGE="$S48_WORK/work.image"
    sh start.sh --state-dir "$STATE"

Each invocation starts a separate interpreter. Changes in memory end with the session.

## Install the CMS launcher once

Follow [INSTALL-837.md](INSTALL-837.md) for the emulator startup allowlist. On an empty disposable work A disk use the absolute path to the supplied tape. Stop on any nonzero RC. Run the preview separately and confirm 93 members before unpacking.

    TAPE MOUNT /absolute/path/to/scheme48/ESA837-Scheme48.het
    TAPE UNPACK A (CHECK
    TAPE UNPACK A
    TAPE UNLOAD
    EXEC S48MAKE MODULE
    LOADMOD S48CLI
    S48CLI

The MODULE target in [S48MAKE.EXEC](scheme48/deck/S48MAKE.EXEC) executes the following three commands. They are an alternative to EXEC S48MAKE MODULE. Do not execute both sequences on the same disk.

    ASSEMBLE S48CLI A (LEGACY S48CLI A NEW
    LOAD S48CLI
    GENMOD S48CLI A (NEW

GENMOD saves the assembled launcher. LOADMOD loads the saved module. The launcher invokes SCHEME48 EXEC through SVC 202. Keep the EXEC accessible on the CMS search path. To start again after an IPL, access the disk, run LOADMOD S48CLI followed by S48CLI. You can also invoke EXEC SCHEME48 directly. No reassembly is required for a changed Scheme package.

Try the development image.

    (define Answer (twice 20))
    (add-two Answer)
    (* Answer 3)
    ;quit

Expect 42 and 120. The CMS prompt accepts one expression at a time, including ordinary multiline lists. Use the host REPL for comma commands, loading source, debugging and dumping images. The standard image has no vm-workshop bindings until you load the package. A session gives access to the host account, so do not offer it as a public service.

## Separate native CMS port experiment

The host build is the working language development environment. The CMS launcher uses a host interpreter. The [CMS build guide](SCHEME48-837.md) covers CC, CORE, the attempted links and the remaining work before a guest-only Scheme VM can boot. Neither the launcher nor the HET file supplies a native Scheme VM.

See [native port diagnostics and interface boundaries](SCHEME48-PORT.md).
