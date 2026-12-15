#!/usr/bin/env python3
"""Измерение исходников, классов приложения и функции модульной степени."""

import os
from pathlib import Path
import re
import shutil
import subprocess
import sys
import zipfile


ROOT = Path(__file__).resolve().parents[1]
JDK_BIN = Path(shutil.which(os.environ.get("LAB_JAVA") or "java") or "java").resolve().parent
JAVAP = os.environ.get("JAVAP") or shutil.which("javap", path=str(JDK_BIN)) or "javap"


def inspect(name):
    source_dir = ROOT / "src" / name
    parts = [p.read_bytes() for p in sorted(source_dir.glob("*.kt"))]
    if len(parts) != 5:
        raise ValueError(f"{name} — ожидалось 5 файлов Kotlin")
    src = b"".join(parts)
    jar = ROOT / "build" / f"{name}.jar"
    with zipfile.ZipFile(jar) as archive:
        classes = sum(item.file_size for item in archive.infolist()
                      if item.filename.startswith("lab3/") and item.filename.endswith(".class"))
    asm = subprocess.run([JAVAP, "-classpath", str(jar), "-p", "-c", "lab3.ArithmeticKt"],
                         capture_output=True, check=True, encoding="utf-8").stdout
    method = "f02" if name in ("identifiers", "lab6") else "powMod"
    body = next((block for block in asm.split("\n\n") if f" {method}(" in block), None)
    if body is None:
        raise ValueError(f"В {name} не найдена функция {method}")
    commands = re.findall(r"^\s*\d+:\s+([a-z]\w*)", body, re.MULTILINE)
    table = re.search(r"(?:lookup|table)switch\s*\{[^}]*\}", body)
    states = sorted(int(n) for n in re.findall(r"^\s*(\d+):", table[0], re.MULTILINE)) if table else []
    required = [12, 26, 41, 57, 73] if name in ("flow", "lab6") else []
    if not commands or states != required:
        raise ValueError(f"{name}: неожиданные переходы {states}")
    return name, src.count(b"\n"), len(src), src.count(b"/**"), classes, method, len(commands), len(states)


def main():
    variants = ("original", "lexical", "identifiers", "flow", "lab6")
    rows = [inspect(name) for name in variants]
    print("По пять файлов Kotlin на вариант. Тесты и библиотеки исключены.")
    print("Классы — сумма байтов .class пакета lab3 без сжатия.")
    print("Команды — число инструкций JVM в теле указанного метода по javap -p -c.")
    print("Метки — ключи switch, без ветви default.\n")
    fmt = "{:<12} {:>6} {:>9} {:>5} {:>9} {:>7} {:>8} {:>6}"
    print(fmt.format("Вариант", "Строки", "Байты KT", "KDoc", "Классы", "Метод", "Команды", "Метки"))
    for row in rows:
        print(fmt.format(*row))
    print("\nМетки в flow и lab6 — 12, 26, 41, 57, 73.")
    print(f"Изменение размера текста — {(rows[-1][2] / rows[0][2] - 1) * 100:.2f} %.")
    print(f"Изменение объёма классов — {(rows[-1][4] / rows[0][4] - 1) * 100:+.2f} %.")


if __name__ == "__main__":
    try:
        main()
    except (OSError, ValueError, subprocess.CalledProcessError, zipfile.BadZipFile) as error:
        sys.exit(f"Измерение не выполнено. {error}")
