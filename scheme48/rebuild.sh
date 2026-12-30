#!/bin/sh
# Run only in the throwaway reference tree created by reference.sh.
set -eu
vm="$PWD/scheme48vm"
image="$PWD/scheme48.image"
test -x "$vm" && test -s "$image"
case "$PWD" in *[!A-Za-z0-9_./-]*) echo 'Use a plain path for upstream make' >&2; exit 2;; esac
run="$vm -i $image"
make c/posix.so c/srfi-27.so c/ffi-test.so c/r6rs.so
printf ',batch\n,open scheme\n(display (+ 40 2))\n(newline)\n,exit\n' | "$vm" -i "$image"
mkdir originals
for f in c/scheme48vm-32.c c/scheme48-twospace-heap-32.c build/initial.image-32; do mv "$f" originals/; done
make RUNNABLE="$run" compile-vm-32
test -s c/scheme48vm-32.c
make RUNNABLE="$run" compile-twospace-gc-32
test -s c/scheme48-twospace-heap-32.c
make RUNNABLE="$run" build/initial.image-32
test -s build/initial.image-32
shasum -a 256 originals/* c/scheme48vm-32.c c/scheme48-twospace-heap-32.c build/initial.image-32
