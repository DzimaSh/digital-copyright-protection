#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
source ./java-env.sh
case "${1:-}" in
  '') ./build.sh --tests ;;
  --ready) ;;
  *) echo 'Использование: ./test.sh [--ready]' >&2; exit 2 ;;
esac
for name in original lexical identifiers flow lab6; do
  suite=tests
  if [[ "$name" == identifiers || "$name" == lab6 ]]; then suite=tests-renamed; fi
  printf '\n=== %s.jar ===\n' "$name"
  "$lab_java" -Dfile.encoding=UTF-8 -cp "build/$name.jar:build/$suite.jar" lab3.TestsKt
done
echo
export LAB_JAVA="$lab_java"
python3 tools/compare.py
echo
python3 tools/trace.py
