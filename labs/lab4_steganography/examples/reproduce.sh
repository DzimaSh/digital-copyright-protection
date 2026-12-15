#!/usr/bin/env bash
set -euo pipefail
root="$(cd "$(dirname "$0")/.." && pwd)"
source "$root/java-env.sh"
destination="$(mktemp -d "${TMPDIR:-/tmp}/lab4-demo.XXXXXX")"
export LAB_JAVA="$lab_java"
"${LAB_PYTHON:-python3}" "$root/tools/experiments.py" "$destination"
