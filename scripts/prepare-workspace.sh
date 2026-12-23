#!/usr/bin/env bash
set -euo pipefail
ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
mkdir -p "$ROOT/upstream" "$ROOT/out" "$ROOT/artifacts"
echo "Workspace preparado em $ROOT"
