#!/usr/bin/env bash
set -euo pipefail
root="$(cd "$(dirname "$0")" && pwd)"
source "$root/java-env.sh"
name=lab6
if [[ "${1:-}" == --variant ]]; then
  case "${2:-}" in
    original|lexical|identifiers|flow|lab6) name="$2"; shift 2 ;;
    *) echo 'После --variant укажите original, lexical, identifiers, flow или lab6.' >&2; exit 2 ;;
  esac
fi
if [[ ! -f "$root/build/$name.jar" ]]; then "$root/build.sh" >&2; fi
exec "$lab_java" -Dfile.encoding=UTF-8 -jar "$root/build/$name.jar" "$@"
