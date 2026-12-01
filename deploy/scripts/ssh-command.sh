#!/usr/bin/env bash
# Install as a root-owned OpenSSH forced command for the production-only key.
set -euo pipefail
umask 077
cd /opt/learning-os

read -r command tag actor extra <<< "${SSH_ORIGINAL_COMMAND:-}"
[[ -z "$extra" ]] || exit 2

case "$command" in
  sync)
    [[ -z "$tag" && -z "$actor" ]] || exit 2
    exec 9> .release.lock
    flock --exclusive 9
    python3 -c '
import os, pathlib, sys, tarfile, tempfile

allowed = {
    "docker-compose.prod.yml",
    "scripts/release.sh",
    "scripts/deploy.sh",
    "scripts/rollback.sh",
}
os.makedirs("scripts", exist_ok=True)
with tempfile.TemporaryDirectory(prefix=".sync-", dir=".") as directory:
    pending = pathlib.Path(directory)
    received = set()
    # The payload must contain the four expected regular files and nothing else.
    with tarfile.open(fileobj=sys.stdin.buffer, mode="r|") as archive:
        for entry in archive:
            if entry.name not in allowed - received or not entry.isfile() or not 0 < entry.size < 65536:
                raise SystemExit("Invalid release tooling archive")
            mode = 0o700 if entry.name.startswith("scripts/") else 0o600
            with open(pending / pathlib.Path(entry.name).name, "xb", opener=lambda p, flags: os.open(p, flags, mode)) as file:
                file.write(archive.extractfile(entry).read())
            received.add(entry.name)
    if received != allowed:
        raise SystemExit("Incomplete release tooling archive")
    for name in sorted(allowed):
        os.replace(pending / pathlib.Path(name).name, name)
'
    ;;
  load-images)
    [[ -z "$tag" && -z "$actor" ]] || exit 2
    exec docker image load --quiet
    ;;
  platform|previous)
    [[ -z "$tag" && -z "$actor" ]] || exit 2
    exec scripts/release.sh "$command"
    ;;
  preflight|cached|deploy|rollback|registry-pull)
    [[ "$tag" =~ ^sha-[0-9a-f]{7}$ ]] || exit 2
    if [[ "$command" == registry-pull ]]; then
      [[ "$actor" =~ ^[A-Za-z0-9][A-Za-z0-9-]*$ ]] || exit 2
      exec scripts/release.sh "$command" "$tag" "$actor"
    fi
    [[ -z "$actor" ]] || exit 2
    case "$command" in
      deploy|rollback) exec "scripts/$command.sh" "$tag" ;;
      *) exec scripts/release.sh "$command" "$tag" ;;
    esac
    ;;
  *) echo 'Unsupported release command.' >&2; exit 2 ;;
esac
