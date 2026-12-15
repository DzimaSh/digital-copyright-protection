#!/usr/bin/env python3
"""Короткая демонстрация обфускации на исходниках и пяти работающих JAR."""

import os
from pathlib import Path
import re
import subprocess
import sys


ROOT = Path(__file__).resolve().parents[1]
VARIANTS = ("original", "lexical", "identifiers", "flow", "lab6")
JAVA = os.environ.get("LAB_JAVA") or "java"


def show(variant, filename, *patterns):
    """Показать выбранные строки Kotlin с номерами, чтобы их легко было найти."""
    path = Path("src", variant, filename)
    lines = (ROOT / path).read_text(encoding="utf-8").splitlines()
    print(f"  {path.as_posix()}")
    selected = {}
    for pattern in patterns:
        matches = {n: line.strip() for n, line in enumerate(lines, 1) if re.search(pattern, line)}
        if not matches:
            raise ValueError(f"В {path} не найден фрагмент {pattern!r}.")
        selected.update(matches)
    for number, line in sorted(selected.items()):
        print(f"  {number:3}  {line}")


def sources():
    print("Лабораторная №6. Обфускация программы ЭЦП RSA")
    print("\n1. Лексическая обфускация. Сравните пробелы и запись чисел.")
    for version in ("original", "lexical"):
        show(version, "Rsa.kt", r"const val MAX_INPUT\b")

    print("\n2. Идентификаторы. Обе операции по-прежнему вызывают одну функцию.")
    for version, name in (("original", "powMod"), ("identifiers", "f02")):
        show(version, "Rsa.kt", rf"=\s*{name}\(")

    print("\n3. Поток управления. Теперь следующий шаг выбирает диспетчер.")
    show("original", "Arithmetic.kt", r"while\s*\(power", r"\.testBit\(", r"\.shiftRight\(")
    show("flow", "Arithmetic.kt", r"var dispatcher\b", r"when\s*\(dispatcher\)",
         r"\.testBit\(", r"\.shiftRight\(")

    print("\n4. Все три преобразования вместе")
    show("lab6", "Arithmetic.kt", r"var v00\b", r"when\s*\(v00\)", r"\.testBit\(")
    show("lab6", "Rsa.kt", r"=\s*f02\(")


def check(variant, command, expected, code):
    jar = ROOT / "build" / f"{variant}.jar"
    if not jar.is_file():
        raise FileNotFoundError(f"Нет {jar.name}. Выполните ./build.sh")
    result = subprocess.run(
        [JAVA, "-Dfile.encoding=UTF-8", "-jar", str(jar), *command.split()],
        capture_output=True, encoding="utf-8", timeout=30,
    )
    if (result.stdout, result.returncode, result.stderr) != (expected, code, ""):
        raise ValueError(
            f"{jar.name}, {command}. Ожидалось {expected}/{code}, "
            f"получено {result.stdout!r}/{result.returncode}. {result.stderr}"
        )
    return f"{result.stdout}/{result.returncode}"


def compare():
    print("\n5. Проверка ЭЦП. В каждой ячейке указан ответ и код завершения.")
    print("Подписываем БГУИР при p = 17, q = 19, e = 43. Проверяем при n = 323.")
    verify = "verify --n 323 --e 43"
    cases = (
        ("Подпись", "sign --p 17 --q 19 --e 43 --text БГУИР", "206", 0),
        ("БГУИР, 206", f"{verify} --text БГУИР --signature 206", "VALID", 0),
        ("БРУИР, 206", f"{verify} --text БРУИР --signature 206", "INVALID", 1),
        ("БГУИР, 207", f"{verify} --text БГУИР --signature 207", "INVALID", 1),
    )
    row = "{:<14}" + "  {:>11}" * len(cases)
    print(row.format("Сборка", *(case[0] for case in cases)), flush=True)
    for version in VARIANTS:
        cells = [check(version, *case[1:]) for case in cases]
        print(row.format(version, *cells), flush=True)
    print(f"Все {len(cases) * len(VARIANTS)} запусков дали ожидаемые ответы и коды.")


if __name__ == "__main__":
    try:
        sources()
        compare()
    except (OSError, ValueError, subprocess.TimeoutExpired) as error:
        sys.exit(f"Проверка не пройдена. {error}")
