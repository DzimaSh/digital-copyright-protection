#!/usr/bin/env bash
# Подключается скриптами; не меняет PATH и глобальную конфигурацию Java.
lab_java="${LAB_JAVA:-}"
if [[ -n "$lab_java" ]]; then
  if ! "$lab_java" -version >/dev/null 2>&1; then
    echo "Не удается запустить LAB_JAVA=$lab_java" >&2
    exit 2
  fi
else
  for candidate in "${JAVA_HOME:-}/bin/java" "$(command -v java || true)" \
    /Library/Java/JavaVirtualMachines/*/bin/java \
    /Library/Java/JavaVirtualMachines/*/Contents/Home/bin/java \
    '/Applications/IntelliJ IDEA CE.app/Contents/jbr/Contents/Home/bin/java'; do
    if [[ -x "$candidate" ]] && "$candidate" -version >/dev/null 2>&1; then
      lab_java="$candidate"
      break
    fi
  done
  if [[ -z "$lab_java" ]]; then
    echo 'Не найдена рабочая Java. Требуется Java 17+; укажите LAB_JAVA=/путь/к/java.' >&2
    exit 2
  fi
fi
