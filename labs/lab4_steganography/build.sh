#!/usr/bin/env bash
set -euo pipefail
root="$(cd "$(dirname "$0")" && pwd)"
for module in text_watermark image_bpcs; do "$root/$module/build.sh" "$@"; done
