#!/usr/bin/env bash
# Подключается скриптами; не меняет PATH и глобальную конфигурацию Java.
lab_java_supported() {
  local java_report
  java_report="$("$1" -version 2>&1)" || return 1
  [[ "$java_report" =~ version\ \"([0-9]+) ]] || return 1
  [[ "${BASH_REMATCH[1]}" -ge 17 ]]
}
lab_java="${LAB_JAVA:-}"
if [[ -n "$lab_java" ]]; then
  if ! lab_java_supported "$lab_java"; then
    echo "LAB_JAVA=$lab_java не указывает на рабочую Java 17+." >&2
    exit 2
  fi
else
  for candidate in "${JAVA_HOME:-}/bin/java" "$(command -v java || true)" \
    /Library/Java/JavaVirtualMachines/*/bin/java \
    /Library/Java/JavaVirtualMachines/*/Contents/Home/bin/java \
    '/Applications/IntelliJ IDEA CE.app/Contents/jbr/Contents/Home/bin/java'; do
    if [[ -x "$candidate" ]] && lab_java_supported "$candidate"; then
      lab_java="$candidate"
      break
    fi
  done
  if [[ -z "$lab_java" ]]; then
    echo 'Не найдена рабочая Java. Требуется Java 17+; укажите LAB_JAVA=/путь/к/java.' >&2
    exit 2
  fi
fi
