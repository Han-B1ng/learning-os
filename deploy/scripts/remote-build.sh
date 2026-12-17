#!/usr/bin/env bash
# On-demand remote Docker image builder for Learning OS (Windows or Linux SSH builder).
# Never hardcode private hostnames, IPs, or credentials in this script; pass via env vars or flags.
set -euo pipefail
umask 077

readonly default_image_base="ghcr.io/han-b1ng/learning-os"

usage() {
  cat <<'EOF'
Usage:
  remote-build.sh --check [--host <ssh-host>] [--os <windows|linux>] [--repo-dir <path>]
  remote-build.sh --commit <40-char-sha> [--push] [--host <ssh-host>] [--os <windows|linux>] [--repo-dir <path>]

Environment variables (overridden by flags):
  BUILDER_SSH_HOST   SSH host alias or address (required)
  BUILDER_OS         Remote builder OS: linux or windows (default: linux)
  BUILDER_REPO_DIR   Path to learning-os git checkout on the builder (required for --commit)
  IMAGE_REPO_BASE    Image prefix (default: ghcr.io/han-b1ng/learning-os)
  GHCR_USER          GHCR username for --push (default: current gh CLI user)
  GHCR_TOKEN         GHCR token for --push (default: output of `gh auth token`)

Examples:
  BUILDER_SSH_HOST=builder-host BUILDER_OS=windows BUILDER_REPO_DIR=D:/builds/learning-os \
    ./deploy/scripts/remote-build.sh --check

  BUILDER_SSH_HOST=builder-host BUILDER_OS=windows BUILDER_REPO_DIR=D:/builds/learning-os \
    ./deploy/scripts/remote-build.sh --commit <40-char-sha> --push
EOF
}

builder_host="${BUILDER_SSH_HOST:-}"
builder_os="${BUILDER_OS:-linux}"
builder_repo_dir="${BUILDER_REPO_DIR:-}"
image_base="${IMAGE_REPO_BASE:-$default_image_base}"
ghcr_user="${GHCR_USER:-}"

mode=""
commit_sha=""
do_push="false"

while [[ $# -gt 0 ]]; do
  case "$1" in
    --check)
      mode="check"
      shift
      ;;
    --commit)
      [[ $# -ge 2 ]] || { echo "Missing value for --commit" >&2; exit 2; }
      mode="build"
      commit_sha="$2"
      shift 2
      ;;
    --push)
      do_push="true"
      shift
      ;;
    --host)
      [[ $# -ge 2 ]] || { echo "Missing value for --host" >&2; exit 2; }
      builder_host="$2"
      shift 2
      ;;
    --os)
      [[ $# -ge 2 ]] || { echo "Missing value for --os" >&2; exit 2; }
      builder_os="$2"
      shift 2
      ;;
    --repo-dir)
      [[ $# -ge 2 ]] || { echo "Missing value for --repo-dir" >&2; exit 2; }
      builder_repo_dir="$2"
      shift 2
      ;;
    -h|--help)
      usage
      exit 0
      ;;
    *)
      echo "Unknown option: $1" >&2
      usage >&2
      exit 2
      ;;
  esac
done

if [[ -z "$mode" ]]; then
  echo "Specify either --check or --commit <40-char-sha>." >&2
  usage >&2
  exit 2
fi

if [[ -z "$builder_host" ]]; then
  echo "BUILDER_SSH_HOST (or --host) is required." >&2
  exit 2
fi

case "$builder_os" in
  linux|windows) ;;
  *)
    echo "Unsupported BUILDER_OS '$builder_os'; expected 'linux' or 'windows'." >&2
    exit 2
    ;;
esac

if [[ "$mode" == "build" ]]; then
  if [[ ! "$commit_sha" =~ ^[0-9a-f]{40}$ ]]; then
    echo "Invalid --commit value; expected a 40-character lowercase hex SHA." >&2
    exit 2
  fi
  if [[ -z "$builder_repo_dir" ]]; then
    echo "BUILDER_REPO_DIR (or --repo-dir) is required for --commit." >&2
    exit 2
  fi
fi

if [[ "$do_push" == "true" && "$mode" != "build" ]]; then
  echo "--push can only be used together with --commit <40-char-sha>." >&2
  exit 2
fi

ssh_builder() {
  ssh -o BatchMode=yes -o ConnectTimeout=10 -o ServerAliveInterval=15 -o ServerAliveCountMax=3 \
    "$builder_host" "$@"
}

ps_quote() {
  local s=$1
  printf '%s' "${s//\'/\'\'}"
}

run_windows_ps() {
  local script=$1
  local encoded
  encoded=$(python3 -c 'import base64, sys; print(base64.b64encode(sys.stdin.read().encode("utf-16-le")).decode("ascii"))' <<< "$script")
  ssh_builder "powershell.exe -NoProfile -NonInteractive -ExecutionPolicy Bypass -EncodedCommand $encoded"
}

check_linux() {
  ssh_builder bash -s -- "$builder_repo_dir" <<'EOF'
set -euo pipefail
repo_dir=${1:-}
echo "== Host =="
hostname
uname -srm

echo "== Docker Engine =="
os_type=$(docker version --format '{{.Server.Os}}')
server_ver=$(docker version --format '{{.Server.Version}}')
echo "Server: $server_ver (OSType=$os_type)"
if [[ "$os_type" != "linux" ]]; then
  echo "ERROR: Docker Linux engine is required." >&2
  exit 1
fi

echo "== Buildx =="
docker buildx version
docker buildx ls

echo "== Disk Space =="
df -h /
docker_root=$(docker info --format '{{.DockerRootDir}}')
echo "DockerRootDir: $docker_root"
df -h "$docker_root"

if [[ -n "$repo_dir" ]]; then
  echo "== Repo Directory =="
  if [[ -d "$repo_dir/.git" ]]; then
    git -C "$repo_dir" status -sb
  else
    echo "WARNING: $repo_dir is not a git repository yet."
  fi
fi
EOF
}

check_windows() {
  local escaped_repo_dir
  escaped_repo_dir=$(ps_quote "$builder_repo_dir")
  local ps_script
  ps_script=$(cat <<EOF
\$ErrorActionPreference = 'Stop'
Write-Output '== Host =='
hostname
[System.Environment]::OSVersion.VersionString

Write-Output '== Docker Engine =='
\$osType = ''
try { \$osType = (& docker version --format '{{.Server.Os}}' 2>\$null).Trim() } catch {}
if (\$osType -ne 'linux') {
  Write-Output 'Docker Engine not ready; attempting headless start via docker desktop start...'
  & docker desktop start --timeout 90 | Out-Host
  \$osType = (& docker version --format '{{.Server.Os}}').Trim()
}
\$serverVer = (& docker version --format '{{.Server.Version}}').Trim()
Write-Output "Server: \$serverVer (OSType=\$osType)"
if (\$osType -ne 'linux') {
  throw 'Docker Linux Engine is required.'
}

Write-Output '== Buildx =='
& docker buildx version
& docker buildx ls

Write-Output '== Disk Space =='
Get-PSDrive -PSProvider FileSystem | Where-Object { \$_.Used -ne \$null } | ForEach-Object {
  \$freeGB = [math]::Round(\$_.Free / 1GB, 2)
  \$usedGB = [math]::Round(\$_.Used / 1GB, 2)
  Write-Output ("{0}: Free={1} GB, Used={2} GB" -f \$_.Name, \$freeGB, \$usedGB)
}

Write-Output '== WSL / Docker Desktop Data =='
\$vhdxPaths = @(
  "\$env:LOCALAPPDATA\\Docker\\wsl\\disk\\docker_data.vhdx",
  "\$env:LOCALAPPDATA\\Docker\\wsl\\data\\ext4.vhdx"
)
\$found = \$false
foreach (\$p in \$vhdxPaths) {
  if (Test-Path \$p) {
    \$item = Get-Item \$p
    \$sizeGB = [math]::Round(\$item.Length / 1GB, 2)
    Write-Output ("Found VHDX: {0} ({1} GB)" -f \$item.FullName, \$sizeGB)
    \$found = \$true
  }
}
if (-not \$found) {
  Write-Output 'Default LocalAppData Docker VHDX not found (may already be relocated to another drive).'
}
\$wslInfo = Get-ChildItem 'HKCU:\Software\Microsoft\Windows\CurrentVersion\Lxss' -ErrorAction SilentlyContinue |
  ForEach-Object { Get-ItemProperty \$_.PSPath } |
  Where-Object { \$_.DistributionName -like '*docker*' }
foreach (\$d in \$wslInfo) {
  Write-Output ("WSL Distro: {0} -> {1}" -f \$d.DistributionName, \$d.BasePath)
}

\$repoDir = '${escaped_repo_dir}'
if (-not [string]::IsNullOrWhiteSpace(\$repoDir)) {
  Write-Output '== Repo Directory =='
  if (Test-Path (Join-Path \$repoDir '.git')) {
    & git -C \$repoDir status -sb
  } else {
    Write-Output "WARNING: \$repoDir is not a git repository yet."
  }
}
EOF
)
  run_windows_ps "$ps_script"
}

resolve_ghcr_auth() {
  if [[ -z "$ghcr_user" ]]; then
    ghcr_user=$(gh api user --jq .login)
  fi
  if [[ ! "$ghcr_user" =~ ^[A-Za-z0-9][A-Za-z0-9-]*$ ]]; then
    echo "Invalid GHCR username '$ghcr_user'." >&2
    exit 2
  fi
  local token="${GHCR_TOKEN:-}"
  if [[ -z "$token" ]]; then
    token=$(gh auth token)
  fi
  if [[ -z "$token" ]]; then
    echo "Unable to obtain GHCR token. Set GHCR_TOKEN or run 'gh auth login'." >&2
    exit 1
  fi
  printf '%s' "$token"
}

build_linux() {
  local tag="sha-${commit_sha:0:7}"
  local token=""
  if [[ "$do_push" == "true" ]]; then
    token=$(resolve_ghcr_auth)
  fi

  printf '%s\n' "$token" | ssh_builder bash -s -- "$builder_repo_dir" "$commit_sha" "$tag" "$image_base" "$do_push" "$ghcr_user" <<'EOF'
set -euo pipefail
umask 077
repo_dir=$1
commit_sha=$2
tag=$3
image_base=$4
do_push=$5
ghcr_user=$6

read -r ghcr_token || true

cd -- "$repo_dir"
git config core.autocrlf false
git config core.eol lf
git fetch --prune origin main
if ! git merge-base --is-ancestor "$commit_sha" origin/main; then
  echo "ERROR: Commit $commit_sha is not reachable from origin/main." >&2
  exit 1
fi
git checkout --detach --force "$commit_sha"

work=$(mktemp -d)
cleanup() { rm -rf -- "$work"; }
trap cleanup EXIT

export DOCKER_BUILDKIT=1
if [[ "$do_push" == "true" ]]; then
  export DOCKER_CONFIG="$work/docker"
  mkdir -p "$DOCKER_CONFIG"
  printf '%s\n' "$ghcr_token" | docker login ghcr.io -u "$ghcr_user" --password-stdin >/dev/null
fi
unset ghcr_token

backend_ref="${image_base}-backend:${tag}"
web_ref="${image_base}-web:${tag}"

build_one() {
  local name=$1 dockerfile=$2 ref=$3 meta="$work/${1}.json"
  local -a args=(
    buildx build
    --platform linux/amd64
    --file "$dockerfile"
    --tag "$ref"
    --label "org.opencontainers.image.revision=$commit_sha"
    --metadata-file "$meta"
  )
  if [[ "$do_push" == "true" ]]; then
    args+=(--push)
  else
    args+=(--load)
  fi
  args+=(.)
  docker "${args[@]}"
}

build_one backend backend/Dockerfile "$backend_ref"
build_one web frontend/Dockerfile "$web_ref"

read_digest() {
  python3 -c 'import json, sys; d=json.load(open(sys.argv[1])); print(d.get("containerimage.digest", ""))' "$1"
}

echo "commit=$commit_sha"
echo "tag=$tag"
echo "backend_image=$backend_ref"
echo "backend_digest=$(read_digest "$work/backend.json")"
echo "web_image=$web_ref"
echo "web_digest=$(read_digest "$work/web.json")"
EOF
}

build_windows() {
  local tag="sha-${commit_sha:0:7}"
  local token=""
  if [[ "$do_push" == "true" ]]; then
    token=$(resolve_ghcr_auth)
  fi

  local escaped_repo_dir escaped_image_base escaped_ghcr_user
  escaped_repo_dir=$(ps_quote "$builder_repo_dir")
  escaped_image_base=$(ps_quote "$image_base")
  escaped_ghcr_user=$(ps_quote "$ghcr_user")

  local ps_script
  ps_script=$(cat <<EOF
\$ErrorActionPreference = 'Stop'
\$repoDir = '${escaped_repo_dir}'
\$commitSha = '${commit_sha}'
\$tag = '${tag}'
\$imageBase = '${escaped_image_base}'
\$doPush = '${do_push}'
\$ghcrUser = '${escaped_ghcr_user}'

\$ghcrToken = [Console]::In.ReadLine()

\$osType = ''
try { \$osType = (& docker version --format '{{.Server.Os}}' 2>\$null).Trim() } catch {}
if (\$osType -ne 'linux') {
  & docker desktop start --timeout 90 | Out-Host
  \$osType = (& docker version --format '{{.Server.Os}}').Trim()
  if (\$osType -ne 'linux') {
    throw 'Docker Linux Engine is not ready after docker desktop start.'
  }
}

Set-Location -LiteralPath \$repoDir
& git config core.autocrlf false
& git config core.eol lf
& git fetch --prune origin main
& git merge-base --is-ancestor \$commitSha origin/main
if (\$LASTEXITCODE -ne 0) {
  throw "Commit \$commitSha is not reachable from origin/main."
}
& git checkout --detach --force \$commitSha
if (\$LASTEXITCODE -ne 0) {
  throw "Failed to checkout \$commitSha."
}

\$work = Join-Path ([System.IO.Path]::GetTempPath()) ("los-build-" + [System.Guid]::NewGuid().ToString('N'))
New-Item -ItemType Directory -Path \$work | Out-Null
\$prevDockerConfig = \$env:DOCKER_CONFIG
\$env:DOCKER_BUILDKIT = '1'

try {
  \$dockerCfg = Join-Path \$work 'docker'
  New-Item -ItemType Directory -Path \$dockerCfg | Out-Null
  [System.IO.File]::WriteAllText((Join-Path \$dockerCfg 'config.json'), '{"auths":{"https://index.docker.io/v1/":{},"registry-1.docker.io":{}}}', (New-Object System.Text.UTF8Encoding(\$false)))
  \$env:DOCKER_CONFIG = \$dockerCfg
  if (\$doPush -eq 'true') {
    \$ghcrToken | & docker login ghcr.io -u \$ghcrUser --password-stdin | Out-Null
    if (\$LASTEXITCODE -ne 0) {
      throw 'GHCR docker login failed.'
    }
  }
  \$ghcrToken = \$null

  \$backendRef = "\${imageBase}-backend:\${tag}"
  \$webRef = "\${imageBase}-web:\${tag}"
  \$backendMeta = Join-Path \$work 'backend.json'
  \$webMeta = Join-Path \$work 'web.json'

  function Invoke-BuildOne([string]\$dockerfile, [string]\$ref, [string]\$metaPath) {
    \$args = @(
      'buildx', 'build',
      '--platform', 'linux/amd64',
      '--file', \$dockerfile,
      '--tag', \$ref,
      '--label', "org.opencontainers.image.revision=\$commitSha",
      '--metadata-file', \$metaPath
    )
    if (\$doPush -eq 'true') {
      \$args += '--push'
    } else {
      \$args += '--load'
    }
    \$args += '.'
    & docker @args
    if (\$LASTEXITCODE -ne 0) {
      throw "docker buildx build failed for \$ref"
    }
  }

  Invoke-BuildOne 'backend/Dockerfile' \$backendRef \$backendMeta
  Invoke-BuildOne 'frontend/Dockerfile' \$webRef \$webMeta

  \$backendDigest = (Get-Content -Raw \$backendMeta | ConvertFrom-Json).'containerimage.digest'
  \$webDigest = (Get-Content -Raw \$webMeta | ConvertFrom-Json).'containerimage.digest'

  Write-Output "commit=\$commitSha"
  Write-Output "tag=\$tag"
  Write-Output "backend_image=\$backendRef"
  Write-Output "backend_digest=\$backendDigest"
  Write-Output "web_image=\$webRef"
  Write-Output "web_digest=\$webDigest"
} finally {
  if (\$null -eq \$prevDockerConfig) {
    Remove-Item Env:DOCKER_CONFIG -ErrorAction SilentlyContinue
  } else {
    \$env:DOCKER_CONFIG = \$prevDockerConfig
  }
  Remove-Item -LiteralPath \$work -Recurse -Force -ErrorAction SilentlyContinue
}
EOF
)
  printf '%s\n' "$token" | run_windows_ps "$ps_script"
}

if [[ "$mode" == "check" ]]; then
  if [[ "$builder_os" == "windows" ]]; then
    check_windows
  else
    check_linux
  fi
else
  if [[ "$builder_os" == "windows" ]]; then
    build_windows
  else
    build_linux
  fi
fi
