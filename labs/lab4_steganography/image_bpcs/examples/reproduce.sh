#!/usr/bin/env bash
set -euo pipefail
root="$(cd "$(dirname "$0")/.." && pwd)"
destination="$(mktemp -d "${TMPDIR:-/tmp}/lab5-bpcs.XXXXXX")"
"$root/run.sh" embed --input "$root/../examples/cover.png" \
  --message "$root/examples/watermark.txt" --output "$destination/marked.png"
"$root/run.sh" extract --input "$destination/marked.png" --output "$destination/recovered.txt"
"$root/run.sh" verify --input "$destination/marked.png" --message "$root/examples/watermark.txt"
"$root/run.sh" metrics --original "$root/../examples/cover.png" --input "$destination/marked.png"
cmp "$root/examples/watermark.txt" "$destination/recovered.txt"
echo "Результаты лабораторной №5: $destination"
