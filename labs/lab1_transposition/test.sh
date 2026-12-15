#!/usr/bin/env bash
set -euo pipefail
root="$(cd "$(dirname "$0")" && pwd)"
source "$root/java-env.sh"
"$root/build.sh" --tests
exec "$lab_java" -Dfile.encoding=UTF-8 -cp "$root/build/lab1.jar:$root/build/tests.jar" lab1.TestsKt
