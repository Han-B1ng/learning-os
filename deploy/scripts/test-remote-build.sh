#!/usr/bin/env bash
# Exercise the Linux builder with mock Docker and check the Windows SSH framing.
set -euo pipefail

script_dir=$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)
tmp=$(mktemp -d)
trap 'rm -rf -- "$tmp"' EXIT
mkdir "$tmp/bin" "$tmp/Docker Data" "$tmp/Bob's checkout"
export PATH="$tmp/bin:$PATH" MOCK_DIR="$tmp" TMPDIR="$tmp"
unset BUILDER_SSH_HOST BUILDER_OS BUILDER_REPO_DIR PROD_SEED_SSH_HOST PROD_SEED_SSH_CMD GHCR_USER GHCR_TOKEN
export IMAGE_REPO_BASE=ghcr.io/example/learning-os
export TEST_TOKEN="mock-token-$$"
sha=0123456789abcdef0123456789abcdef01234567
export TEST_BACKEND="$IMAGE_REPO_BASE-backend:sha-0123456" TEST_WEB="$IMAGE_REPO_BASE-web:sha-0123456"

cat > "$tmp/bin/ssh" <<'MOCK'
#!/usr/bin/env bash
set -euo pipefail
for arg; do
  [[ "${#arg}" -lt 8191 && "$arg" != *"$TEST_TOKEN"* && "$arg" != *-EncodedCommand* ]]
done
[[ -z "${GHCR_TOKEN+x}" ]]
while [[ "$1" != -- ]]; do shift; done
shift
[[ $# -eq 2 ]]
case "$1:$2" in
  'builder-host:powershell.exe -NoProfile -NonInteractive -ExecutionPolicy Bypass -Command -')
    python3 -c '
import base64, os, pathlib, sys
bootstrap, token, payload = sys.stdin.buffer.read().split(b"\n", 2)
assert b"Console]::In.ReadLine()" in bootstrap
assert b"Console]::In.ReadToEnd()" in bootstrap
script = base64.b64decode(payload).decode("utf-8")
assert os.environ["TEST_TOKEN"] not in script
root = pathlib.Path(os.environ["MOCK_DIR"])
(root / "powershell").write_text(script, encoding="utf-8")
(root / "frame-size").write_text(str(len(payload)))
(root / "token-present").write_text(str(token == os.environ["TEST_TOKEN"].encode()))
'
    ;;
  builder-host:cmd.exe*)
    [[ "$2" == "cmd.exe /d /c docker image save $TEST_BACKEND $TEST_WEB" ]]
    printf 'mock archive\000\377\r\n'
    ;;
  builder-host:*)
    exec bash -c "$2"
    ;;
  prod-host:*)
    [[ "$2" == 'docker load' || "$2" == 'load-images' ]]
    printf '%s\n' "$2" >> "$MOCK_DIR/imports"
    gzip -dc > "$MOCK_DIR/import"
    [[ "${FAIL_IMPORT:-}" != yes ]]
    ;;
  *) exit 2 ;;
esac
MOCK

cat > "$tmp/bin/gh" <<'MOCK'
#!/usr/bin/env bash
set -euo pipefail
printf '%s\n' "$*" >> "$MOCK_DIR/gh"
case "$*" in
  'api user --jq .login') printf 'example\n' ;;
  'auth token') printf '%s\n' "$TEST_TOKEN" ;;
  *) exit 2 ;;
esac
MOCK

cat > "$tmp/bin/docker" <<'MOCK'
#!/usr/bin/env bash
set -euo pipefail
printf '%s\n' "$*" >> "$MOCK_DIR/docker"
case "$1 $2" in
  'version --format')
    case "$3" in *Server.Os*) echo linux ;; *) echo mock ;; esac
    ;;
  'info --format') echo "$MOCK_DIR/Docker Data" ;;
  'buildx version'|'buildx ls') ;;
  'buildx build')
    while [[ "$1" != --metadata-file ]]; do shift; done
    printf '%s\n' '{"containerimage.digest":"sha256:mock"}' > "$2"
    ;;
  'login ghcr.io')
    [[ "$*" == 'login ghcr.io -u example --password-stdin' ]]
    IFS= read -r token
    [[ "$token" == "$TEST_TOKEN" && -f "$DOCKER_CONFIG/config.json" ]]
    printf '%s\n' "$DOCKER_CONFIG" > "$MOCK_DIR/docker-config"
    ;;
  'push '*) [[ "${FAIL_PUSH:-}" != yes ]] ;;
  'image save')
    [[ "$3" == "$TEST_BACKEND" && "$4" == "$TEST_WEB" ]]
    printf 'mock archive\000\377\r\n'
    [[ "${FAIL_SAVE:-}" != yes ]]
    ;;
  *) exit 2 ;;
esac
MOCK

cat > "$tmp/bin/git" <<'MOCK'
#!/usr/bin/env bash
exit 0
MOCK
chmod +x "$tmp/bin/"*
printf 'mock archive\000\377\r\n' > "$tmp/expected"

run() {
  bash "$script_dir/remote-build.sh" --host builder-host "$@" > "$tmp/output" 2>&1
}
expect_failure() {
  if run "$@"; then
    echo "Expected failure for $*" >&2
    exit 1
  fi
}
trap 'echo "Remote build test failed at line $LINENO" >&2; cat "$tmp/output" >&2' ERR

expect_failure --commit short
expect_failure --check --push
expect_failure --check --seed-prod prod-host
expect_failure --commit "$sha" --seed-prod
expect_failure --commit "$sha" --seed-prod-cmd --push

run --check --os linux --repo-dir "$tmp/Bob's checkout"
run --check --os windows --repo-dir "D:/构建/Bob's checkout"
rg -q "D:/构建/Bob''s checkout" "$tmp/powershell"
[[ $(cat "$tmp/token-present") == False ]]

linux=(--os linux --repo-dir "$tmp/Bob's checkout" --commit "$sha")
run "${linux[@]}" --seed-prod prod-host
[[ ! -e "$tmp/gh" ]]
[[ $(rg -c -- '--load .*\.$' "$tmp/docker") -eq 2 ]]
[[ $(cat "$tmp/imports") == 'docker load' ]]
cmp "$tmp/expected" "$tmp/import"
: > "$tmp/docker"

run "${linux[@]}" --push
[[ $(rg -c -- '--push .*\.$' "$tmp/docker") -eq 2 ]]
[[ ! -e $(cat "$tmp/docker-config") ]]
: > "$tmp/docker"

PROD_SEED_SSH_HOST=prod-host PROD_SEED_SSH_CMD=load-images run "${linux[@]}" --push
[[ $(rg -c -- '--load .*\.$' "$tmp/docker") -eq 2 ]]
[[ $(rg -c '^push ' "$tmp/docker") -eq 2 ]]
[[ $(tail -1 "$tmp/imports") == load-images ]]
[[ ! -e $(cat "$tmp/docker-config") ]]
cmp "$tmp/expected" "$tmp/import"
FAIL_SAVE=yes expect_failure "${linux[@]}" --seed-prod prod-host
FAIL_IMPORT=yes expect_failure "${linux[@]}" --seed-prod prod-host
FAIL_PUSH=yes expect_failure "${linux[@]}" --push --seed-prod prod-host
[[ ! -e $(cat "$tmp/docker-config") ]]

run --os windows --repo-dir D:/builds/learning-os --commit "$sha" --seed-prod prod-host
[[ $(cat "$tmp/token-present") == False ]]
cmp "$tmp/expected" "$tmp/import"

# Force a payload larger than the Windows command-line limit.
long_path=$(printf '%10000s' '' | tr ' ' x)
GHCR_TOKEN="$TEST_TOKEN" run --os windows --repo-dir "D:/构建/$long_path" --commit "$sha" \
  --push --seed-prod prod-host --seed-prod-cmd load-images
[[ $(cat "$tmp/frame-size") -gt 8191 && $(cat "$tmp/token-present") == True ]]
rg -q -F '$ghcrUser = '\''example'\''' "$tmp/powershell"
rg -q -F '$loadLocally = '\''true'\''' "$tmp/powershell"
rg -q -F 'docker push $webRef' "$tmp/powershell"
rg -q -F '} finally {' "$tmp/powershell"
[[ $(tail -1 "$tmp/imports") == load-images ]]
cmp "$tmp/expected" "$tmp/import"
if rg -q -F "$TEST_TOKEN" "$tmp/output" "$tmp/docker" "$tmp/powershell"; then exit 1; fi
echo "Remote build tests passed"
