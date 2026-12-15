#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
compiler="${TECTONIC:-}"
if [[ -z "$compiler" ]]; then
  if command -v tectonic >/dev/null 2>&1; then
    compiler="$(command -v tectonic)"
  elif [[ -x /Applications/ChatGPT.app/Contents/Resources/tectonic/tectonic ]]; then
    compiler=/Applications/ChatGPT.app/Contents/Resources/tectonic/tectonic
  elif [[ -x "${HOME}/.cache/codex-runtimes/codex-primary-runtime/dependencies/bin/override/tectonic" ]]; then
    compiler="${HOME}/.cache/codex-runtimes/codex-primary-runtime/dependencies/bin/override/tectonic"
  fi
fi
for module in text_watermark image_bpcs; do
  "../$module/docs/build-docs.sh"
done
if [[ -n "$compiler" ]]; then
  for document in report manual theory; do "$compiler" "$document.tex"; done
elif command -v xelatex >/dev/null 2>&1; then
  for document in report manual theory; do
    xelatex -interaction=nonstopmode -halt-on-error "$document.tex"
    xelatex -interaction=nonstopmode -halt-on-error "$document.tex"
  done
else
  echo 'Нужен Tectonic или XeLaTeX; готовые PDF уже входят в комплект.' >&2
  exit 2
fi
