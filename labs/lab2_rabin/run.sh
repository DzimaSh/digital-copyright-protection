#!/usr/bin/env bash
set -euo pipefail
root="$(cd "$(dirname "$0")" && pwd)"
source "$root/java-env.sh"
rebuild=false
[[ -f "$root/build/lab2.jar" ]] || rebuild=true
for source in "$root"/src/main/kotlin/*.kt "$root/build.sh"; do
  [[ "$source" -nt "$root/build/lab2.jar" ]] && rebuild=true
done
if [[ "$rebuild" == true ]]; then "$root/build.sh" >&2; fi
exec "$lab_java" -Dfile.encoding=UTF-8 -jar "$root/build/lab2.jar" "$@"
