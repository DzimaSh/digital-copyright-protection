#!/usr/bin/env bash
set -euo pipefail
root="$(cd "$(dirname "$0")/.." && pwd)"
cd "$root"
work="$(mktemp -d "${TMPDIR:-/tmp}/lab6-files.XXXXXX")"
trap 'rm -rf "$work"' EXIT
./run.sh --variant original keygen --p 17 --q 19 --e 43 \
    --public-out "$work/public.key" --private-out "$work/private.key" >/dev/null
cmp "$work/public.key" examples/public.key
cmp "$work/private.key" examples/private.key
echo 'original.jar создал учебную пару ключей. Файлы совпали с образцами.'
s="$(./run.sh sign --private "$work/private.key" --input examples/message.txt \
    --encoding bytes --output "$work/message.sig")"
cmp "$work/message.sig" examples/message.sig
echo "lab6.jar подписал файл. S=$s. Подпись совпала с образцом."
for name in original lab6; do
  for input in message message_changed; do
    code=0
    answer="$(./run.sh --variant "$name" verify --public "$work/public.key" \
      --input "examples/$input.txt" --signature-file "$work/message.sig")" || code=$?
    echo "$name.jar   $input.txt   $answer   код $code"
    if [[ "$input" == message ]]; then
      [[ "$answer" == VALID && "$code" == 0 ]]
    else
      [[ "$answer" == INVALID && "$code" == 1 ]]
    fi
  done
done
