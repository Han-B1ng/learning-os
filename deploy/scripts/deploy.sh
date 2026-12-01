#!/usr/bin/env bash
set -euo pipefail
source "$(dirname -- "${BASH_SOURCE[0]}")/release.sh"
require_tag "${1:-}"
run_release deploy "$1"
