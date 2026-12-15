#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
source ../java-env.sh
compiler="${KOTLINC:-}"
if [[ -z "$compiler" ]]; then
  if command -v kotlinc >/dev/null 2>&1; then
    compiler="$(command -v kotlinc)"
  elif [[ -x "/Applications/IntelliJ IDEA CE.app/Contents/plugins/Kotlin/kotlinc/bin/kotlinc" ]]; then
    compiler="/Applications/IntelliJ IDEA CE.app/Contents/plugins/Kotlin/kotlinc/bin/kotlinc"
  else
    echo 'Нужен Kotlin 2.0+; укажите KOTLINC=/путь/к/kotlinc.' >&2
    exit 2
  fi
fi
mkdir -p build
JAVACMD="$lab_java" "$compiler" ../common/src/main/kotlin/*.kt src/main/kotlin/*.kt -jvm-target 17 -include-runtime -d build/text_watermark.jar
if [[ "${1:-}" == "--tests" ]]; then
  JAVACMD="$lab_java" "$compiler" src/test/kotlin/*.kt -jvm-target 17 -classpath build/text_watermark.jar -d build/tests.jar
fi
