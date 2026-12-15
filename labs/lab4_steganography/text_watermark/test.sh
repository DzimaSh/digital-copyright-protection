#!/usr/bin/env bash
set -euo pipefail
root="$(cd "$(dirname "$0")" && pwd)"
source "$root/../java-env.sh"
"$root/build.sh" --tests
exec "$lab_java" -Dfile.encoding=UTF-8 -cp "$root/build/text_watermark.jar:$root/build/tests.jar" lab4.text.TestsKt
