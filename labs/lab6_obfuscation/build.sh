#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
source ./java-env.sh
compiler="${KOTLINC:-$(command -v kotlinc || true)}"
if [[ -z "$compiler" ]]; then
  compiler="/Applications/IntelliJ IDEA CE.app/Contents/plugins/Kotlin/kotlinc/bin/kotlinc"
fi
if [[ ! -x "$compiler" ]]; then
  echo 'Укажите KOTLINC=/путь/к/kotlinc (Kotlin 2.3.10).' >&2
  exit 2
fi
compiler="$(python3 -c 'import os,sys; print(os.path.realpath(sys.argv[1]))' "$compiler")"
lib="$(dirname "$compiler")/../lib"
mkdir -p build
"$lab_java" -Dfile.encoding=UTF-8 -cp "$lib/*" tools/Generate.java
[[ "${1:-}" != --generate ]] || exit 0
export JAVACMD="$lab_java"
for name in original lexical identifiers flow lab6; do
  echo "Сборка $name.jar"
  "$compiler" "src/$name/"*.kt -jvm-target 17 -include-runtime -d "build/$name.jar"
done
"$compiler" build/probe/Arithmetic.kt -jvm-target 17 -cp build/flow.jar -d build/probe.jar
if [[ "${1:-}" == --tests ]]; then
  "$compiler" src/test/Tests.kt -jvm-target 17 -cp build/original.jar -d build/tests.jar
  "$compiler" build/renamed/Tests.kt -jvm-target 17 -cp build/lab6.jar -d build/tests-renamed.jar
fi
