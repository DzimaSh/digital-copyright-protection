#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
source ./java-env.sh
export LAB_JAVA="$lab_java"
exec python3 tools/showcase.py
