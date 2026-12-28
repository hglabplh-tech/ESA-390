# Starting a separate recovered VM on macOS

This release builds on ESA824-Verified-Full.zip. Keep your live system
stopped during testing. Use JDK 21, Python 3 and the three archives in
Downloads. Check that you have space for a full copy. Save any newer
work separately. The snapshot cannot include changes made after shutdown.zip.

```sh
(
  set -eu
  umask 077
  cd "$HOME/Downloads"
  run=$(mktemp -d "$HOME/ESA390-App.XXXXXXXX")
  unzip -q ESA824-Keys-Full.zip -d "$run"
  unzip -q ESA824-Recovery.zip -d "$run"
  echo "App folder: $run"
  sh "$run/start-recovered.sh" --clone "$run/recovery/restore.py" "$HOME/Downloads/shutdown.zip"
)
```

Record the app folder and the printed recovered VM state directory.
Each --clone or --extended invocation creates a distinct state.
Use --extended instead of --clone only to inspect extra recovered
records and supplied stock files. Treat carved records as unverified.
The launcher checks the configured volume paths before starting Java.
Check custom HOST directories and startup scripts separately. A disk
clone does not isolate external services or host file transfers.

At the operator prompt, run QUERY STATE first. If the path differs from
the newly printed state directory, stop. Otherwise enter POWER ON then
IPL 249. After login, use FILELIST * * A and QUERY PF inside FILELIST.
On macOS you may need Fn with the function keys.

For subsequent sessions substitute the two recorded paths below.

```sh
sh "/absolute/app/folder/start-recovered.sh" --resume "/absolute/recovered/state"
```

Keep these archives separate from the project. Apply a patch only to
a fresh extraction of the verified baseline, never to a VM state.
See [FILELIST](FILELIST.md), [CMS keyboard](CMS-GRID.md) and [README](README.md).
