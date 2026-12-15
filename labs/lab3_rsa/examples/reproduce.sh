#!/usr/bin/env bash
set -euo pipefail
root="$(cd "$(dirname "$0")/.." && pwd)"
work="$(mktemp -d "${TMPDIR:-/tmp}/lab3-demo.XXXXXX")"
trap 'rm -rf "$work"' EXIT
printf '%s\n' '$ keygen --p 17 --q 19 --e 43 --public-out public.key --private-out private.key'
"$root/run.sh" keygen --p 17 --q 19 --e 43 --public-out "$work/public.key" --private-out "$work/private.key" > /dev/null
printf '%s\n' 'Ключи созданы в новом временном каталоге.'
printf '%s\n' '$ sign --private private.key --input message.txt --encoding bytes --output message.sig'
"$root/run.sh" sign --private "$work/private.key" --input "$root/examples/message.txt" --encoding bytes --output "$work/message.sig"
printf '\n%s\n' '$ verify --public public.key --input message.txt --signature-file message.sig'
"$root/run.sh" verify --public "$work/public.key" --input "$root/examples/message.txt" --signature-file "$work/message.sig"
printf '\n%s\n' 'Код завершения: 0'
printf '%s\n' '$ verify --public public.key --input message_changed.txt --signature-file message.sig'
if "$root/run.sh" verify --public "$work/public.key" --input "$root/examples/message_changed.txt" --signature-file "$work/message.sig"; then
  printf '\n%s\n' 'Ошибка: ожидалось отклонение изменённого файла.' >&2
  exit 2
else
  result=$?
  printf '\n%s\n' "Код завершения: $result"
  [[ "$result" -eq 1 ]]
fi
