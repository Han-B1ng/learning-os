#!/usr/bin/env bash
# Shared by deploy.sh, rollback.sh and the manual GitHub Actions workflow.
set -euo pipefail
umask 077
cd -- "$(dirname -- "${BASH_SOURCE[0]}")/.."
readonly image_base=ghcr.io/han-b1ng/learning-os
readonly project=learning-os

require_tag() {
  [[ ${1:-} =~ ^sha-[0-9a-f]{7}$ ]] || { echo 'Invalid release tag; expected sha-xxxxxxx.' >&2; exit 2; }
}

read_tag() {
  local tag=''
  if [[ -f "$1" ]]; then
    read -r tag < "$1"
    require_tag "$tag"
  fi
  printf '%s\n' "$tag"
}

require_runtime() {
  if [[ ! -f .env || -L .env || $(stat -c '%a' .env) != 600 ]]; then
    echo 'Production .env must be a regular file with permissions 600.' >&2
    exit 2
  fi
  if grep -Eq '(^[[:space:]]*(export[[:space:]]+)?FLYWAY_DB_[A-Za-z0-9_]+[[:space:]]*(=|$)|learning_os_migrator)' .env; then
    echo 'Remove migration credentials from the production environment.' >&2
    exit 2
  fi
}

compose() {
  local tag=$1
  shift
  env -i PATH="$PATH" HOME="$HOME" IMAGE_TAG="$tag" docker compose \
    --project-name "$project" --env-file .env -f docker-compose.prod.yml "$@"
}

release_port() {
  # Avoid writing Compose's resolved environment to stdout or log files.
  local port
  if ! port=$(
    compose "$1" config --format json 2>/dev/null | python3 -c '
import json, re, sys
from urllib.parse import parse_qs, urlsplit

try:
    services = json.load(sys.stdin)["services"]
    backend = services["backend"]
    env = backend["environment"]
    user = re.fullmatch(r"learning_os_app\.[a-z0-9]+", env["DB_USERNAME"])
    jdbc = env["DB_URL"]
    assert jdbc.startswith("jdbc:postgresql://")
    url = urlsplit(jdbc[5:])
    query = parse_qs(url.query)
    assert user and env["DB_PASSWORD"]
    assert url.hostname and re.fullmatch(r"[a-z0-9.-]+\.pooler\.supabase\.com", url.hostname)
    assert url.port == 6543 and url.path == "/postgres" and not url.username and not url.password
    assert query.get("sslmode") == ["require"] and query.get("prepareThreshold") == ["0"]
    assert query.keys().isdisjoint({"user", "password", "sslpassword", "sslrootcert", "sslfactory"})
    assert env["SPRING_PROFILES_ACTIVE"] == "prod" and env["FLYWAY_ENABLED"] == "false"
    assert not any(key.startswith("FLYWAY_DB_") for key in env)
    assert not backend.get("ports")
    ports = services["web"]["ports"]
    assert len(ports) == 1 and ports[0]["host_ip"] == "127.0.0.1" and ports[0]["target"] == 80
    port = int(ports[0]["published"])
    assert 1024 <= port <= 65535
except (AssertionError, KeyError, TypeError, ValueError):
    sys.exit(1)
print(port)'
  ); then
    echo 'Production Compose validation failed. Check loopback port, prod profile and restricted Supabase Transaction Pooler configuration.' >&2
    exit 2
  fi
  printf '%s\n' "$port"
}

has_images() {
  docker image inspect "${image_base}-backend:$1" "${image_base}-web:$1" >/dev/null 2>&1
}

pull_images() {
  local tag=$1
  timeout --kill-after=5s 180s docker pull "${image_base}-backend:$tag" >/dev/null 2>&1 &&
    timeout --kill-after=5s 180s docker pull "${image_base}-web:$tag" >/dev/null 2>&1
}

health() {
  local deadline=$((SECONDS + $2)) remaining response
  while (( SECONDS < deadline )); do
    remaining=$((deadline - SECONDS))
    if (( remaining > 3 )); then remaining=3; fi
    if response=$(curl --noproxy '*' --silent --max-time "$remaining" --write-out '\n%{http_code}' "http://127.0.0.1:$1/api/v1/health") &&
      printf '%s' "$response" | python3 -c '
import json, sys
try:
    body, status = sys.stdin.read().rsplit("\n", 1)
    sys.exit(0 if status == "200" and json.loads(body).get("database") == "UP" else 1)
except (AttributeError, ValueError):
    sys.exit(1)
'; then
      return 0
    fi
    if (( SECONDS < deadline )); then sleep 1; fi
  done
  return 1
}

record_event() {
  printf '%s %s old=%s new=%s result=%s\n' \
    "$(date -u '+%Y-%m-%dT%H:%M:%SZ')" "$1" "$2" "$3" "$4" >> release_history.log
}

write_tag() {
  local path=$1 tag=$2
  local temporary
  temporary=$(mktemp ".${path#.}.XXXXXX")
  printf '%s\n' "$tag" > "$temporary"
  mv -f -- "$temporary" "$path"
}

active_tag() {
  local backend web
  backend=$(docker ps --filter "label=com.docker.compose.project=$project" \
    --filter 'label=com.docker.compose.service=backend' --format '{{.Image}}')
  web=$(docker ps --filter "label=com.docker.compose.project=$project" \
    --filter 'label=com.docker.compose.service=web' --format '{{.Image}}')
  local tag=${backend#"${image_base}-backend:"}
  if [[ "$tag" =~ ^sha-[0-9a-f]{7}$ && "$web" == "${image_base}-web:$tag" ]]; then
    printf '%s\n' "$tag"
  fi
}

run_release() {
  local action=$1 requested=${2:-} target recorded previous current fallback port incident
  require_runtime
  exec 9> .release.lock
  flock --exclusive 9
  recorded=$(read_tag .current_tag)
  previous=$(read_tag .previous_tag)

  if [[ "$action" == rollback ]]; then
    target=$previous
    if [[ -n "$requested" && "$requested" != "$target" ]]; then
      echo 'The previous release changed during preflight. Retry rollback.' >&2
      exit 1
    fi
    if [[ -z "$target" ]]; then
      echo 'No previous healthy version is recorded.' >&2
      exit 2
    fi
  else
    target=$requested
  fi
  require_tag "$target"
  port=$(release_port "$target")
  current=$(active_tag)
  printf 'release_old=%s\nrelease_new=%s\n' "${current:-none}" "$target"

  if ! has_images "$target" && ! pull_images "$target"; then
    record_event "$action" "${current:-none}" "$target" image-unavailable
    echo 'Release images are unavailable. Retry via the workflow with runner transfer.' >&2
    exit 1
  fi

  fallback=''
  if [[ -n "$current" ]] && health "$port" 3; then
    fallback=$current
  elif [[ -n "$recorded" && "$recorded" != "$target" ]] && has_images "$recorded"; then
    fallback=$recorded
  elif [[ -n "$previous" && "$previous" != "$target" ]] && has_images "$previous"; then
    fallback=$previous
  fi

  if [[ -n "$fallback" ]] && ! has_images "$fallback"; then
    echo 'The current fallback release is missing from the image cache.' >&2
    exit 1
  fi

  # Refuse to replace any running project containers when there is no recovery image.
  if [[ -z "$fallback" && "$recorded" != "$target" ]] &&
    [[ -n $(docker ps -q --filter "label=com.docker.compose.project=$project") ]]; then
    echo 'Running containers exist but a recoverable release could not be identified.' >&2
    exit 1
  fi

  incident=$(mktemp ".release-${target}.XXXXXX")
  if compose "$target" up -d --remove-orphans --pull never > "$incident" 2>&1 && health "$port" 45 && [[ $(active_tag) == "$target" ]]; then
    if [[ -n "$fallback" && "$fallback" != "$target" ]]; then
      write_tag .previous_tag "$fallback"
    elif [[ "$recorded" != "$target" && "$previous" == "$target" ]]; then
      rm -f -- .previous_tag
    fi
    write_tag .current_tag "$target"
    record_event "$action" "${current:-none}" "$target" healthy
    rm -f -- "$incident"
    printf 'release_health=healthy\n'
    return 0
  fi

  compose "$target" logs --no-color --tail 150 >> "$incident" 2>&1 || true
  echo "Release failed. Private server log: $incident" >&2
  record_event "$action" "${current:-none}" "$target" failed
  if [[ -n "$fallback" ]] &&
    compose "$fallback" up -d --remove-orphans --pull never >> "$incident" 2>&1 && health "$port" 45 &&
    [[ $(active_tag) == "$fallback" ]]; then
    write_tag .current_tag "$fallback"
    if [[ "$previous" == "$fallback" ]]; then
      rm -f -- .previous_tag
    fi
    record_event recovery "$target" "$fallback" healthy
    printf 'release_health=failed; recovered %s\n' "$fallback"
  elif [[ -z "$fallback" && -z "$recorded" ]] &&
    compose "$target" down >> "$incident" 2>&1; then
    printf 'release_health=failed; first release removed\n'
  else
    record_event recovery "$target" "${fallback:-none}" failed
    printf 'release_health=failed; recovery failed\n'
  fi
  return 1
}

if [[ "${BASH_SOURCE[0]}" == "$0" ]]; then
  case "${1:-}" in
    preflight)
      require_tag "${2:-}"
      require_runtime
      release_port "$2" >/dev/null
      for executable in docker curl python3 timeout flock tar; do
        command -v "$executable" >/dev/null
      done
      ;;
    previous) read_tag .previous_tag ;;
    platform)
      case "$(uname -m)" in
        x86_64) echo linux/amd64 ;;
        aarch64|arm64) echo linux/arm64 ;;
        *) echo 'Unsupported Docker architecture.' >&2; exit 1 ;;
      esac
      ;;
    cached)
      require_tag "${2:-}"
      has_images "$2"
      ;;
    registry-pull)
      require_tag "${2:-}"
      registry_config=$(mktemp -d)
      trap 'rm -rf -- "$registry_config"' EXIT
      export DOCKER_CONFIG="$registry_config"
      timeout --kill-after=5s 12s docker login ghcr.io -u "$3" --password-stdin >/dev/null 2>&1
      pull_images "$2"
      ;;
    *) echo 'Invalid release helper command.' >&2; exit 2 ;;
  esac
fi
