# Can Scheme 48 run as a CMS C90 guest?

**Assessment for ESA/390 0.83.3.** A direct build with today's CMS CC fails. A source port looks feasible with a substantially stronger C implementation, a 32-bit image pipeline and a small CMS operating-system layer. The best first experiment is an isolated VM bootstrap. Leave the interactive environment, native extensions and networking until the interpreter can load one image and run a test.

## What was measured

I used the [Scheme 48 project](https://s48.org/), its [Unix build instructions](https://www.s48.org/1.9.3/download.html) and the [1.9.3 source release](https://s48.org/1.9.3/scheme48-1.9.3.tgz). The [manual](https://s48.org/1.9.3/s48manual.pdf) describes the executable and heap image. The VM comes from Pre-Scheme. The release includes generated C, so initial experiments can use the generated files directly.

Archive SHA-256

    6ef5a9f3fca14110b0f831b45801d11f9bdfb6799d976aa12e4f8809daf3904c

| Experiment | Observation |
|---|---|
| Linux x86-64, GCC, configure and make with ordinary GNU C options | Generated scheme48vm and scheme48.image. The go script evaluated (+ 20 22) to 42. |
| Same host, strict -std=c90 -pedantic-errors | Build failed. Diagnostics include // comments, an extra semicolon, mixed declarations and code, label addresses and computed goto. |
| Scratch copy with direct threading disabled and two header cleanups | GCC strict syntax checks passed for scheme48vm-32.c and scheme48vm-64.c. Both used the configured x86-64 host headers. This checks syntax only, with no 32-bit ABI or linked runtime test. |
| ESA/390 guest C front end | Control program accepted. Independent probes for goto, switch and a quoted prescheme.h include failed. The complete generated 32-bit VM failed at the maximum source length check. |

The distinction matters. In c/prescheme.h the GCC branch defines USE_DIRECT_THREADING. The generated VM has an alternative implementation using ordinary labels. In a separate scratch copy I removed the __GNUC__ block defining that symbol, removed the trailing // comment on the memory.h include in c/bibop/data.h and changed the extra }; after a function in c/bibop/memory_map.h to }. I retained the host configuration and compiler definitions. A normal GCC compile without -pedantic-errors can accept extensions even when -std=c90 is specified. The syntax experiment does not establish that the full distribution builds as ISO C90.

## Guest obstacles

1. **Translation units.** c/scheme48vm-32.c has 22,977 lines and 723,016 bytes. c/scheme48-twospace-heap-32.c alone has 184,964 bytes. The compile-source function in src/esa390/c90.clj accepts up to 65,536 characters. A single large function with internal jumps cannot be split arbitrarily.
2. **Language and linker.** The checked compiler uses a small set of virtual headers. See java/esa390/c/GuestC.java and C-DEVICES.md. A port needs preprocessing, shared type definitions, ordinary goto, switch dispatch, function pointers, external symbols and consistent object layout across separately compiled files. A host preprocessor alone cannot implement those semantics.
3. **Representation.** Verify pointer width, long width, signed shifts, tagging, alignment and byte order. Prefer the 32-bit VM for a 31-bit guest address space. Confirm that tagged pointers survive allocation and relocation. Preserve binary heap and bytecode bytes during transfer. Translate text only at the terminal and text-file boundary. Do not copy the host's 64-bit image into a 32-bit VM and assume it works.
4. **Runtime.** A working heap needs allocation, collection and root tracking. Inspect c/main.c, c/unix, c/posix, c/ffi.c and the selected heap provider for dependencies. Map the initial console and binary image services to CMS. Defer optional operations with explicit errors. Check whether bootstrap code needs them before reaching the prompt.
5. **Execution model.** The checked C path embeds source and uses SVC 254 with Java interpretation and resource limits. A persistent Scheme VM needs a tested execution budget and storage model. For an entirely guest-native solution evaluate a System/390 cross-compiler and an object-loader compatibility experiment before committing to a full CC rewrite. This route is unverified.

## Suggested acceptance gates

| Phase | Evidence required before continuing |
|---|---|
| 1. Toolchain | One linked guest program using two C units, a function pointer, switch, goto and round-tripping a pointer through the chosen cell type |
| 2. Memory | Allocate and collect a graph with shared references, cycles and protected roots |
| 3. Image | Generate a matching image, transfer it byte-for-byte, check header and object references on the guest |
| 4. Interpreter | Execute constants, arithmetic, closures, recursion and a forced collection |
| 5. CMS | Read a line from 3270, print 42, preserve case and punctuation, handle EOF and return RC 0 |
| 6. Extensions | Add files, events, threads and dynamic loading only as required by the intended workload |

If a guest Scheme language is the immediate priority, a small interpreter with a simple storage model is a lower-risk experiment. If Scheme 48 compatibility is essential, start with the actual Scheme 48 object model and image requirements. A small interpreter will not load Scheme 48 images automatically.

## Reproduce the guest probe

With the upstream distribution unpacked outside the project, run from the project root.

    java -cp ESA390-0.83.3.jar clojure.main verification/scheme833.clj /path/to/scheme48-1.9.3/c/scheme48vm-32.c

This invokes the CMS compilation front end. No Scheme 48 port or upstream source archive is included in ESA/390.

## Whole-build follow-up

With the same three edits applied in a fresh source tree I repeated configure with CFLAGS='-O0 -std=c90 -pedantic-errors' and ran make -k -j2. The complete build still failed. Diagnostics named nine distinct source or header paths, including tests. Examples were long long in c/free.c, function-pointer conversions in c/scheme48.h and additional non-C90 comments in the BIBOP collector. Cleaning up the generated dispatcher alone will not deliver a C90 runtime.

[ESA/390 0.83.3 installation and release notes](README-0.83.3.md)
