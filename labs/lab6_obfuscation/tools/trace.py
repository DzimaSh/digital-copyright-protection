#!/usr/bin/env python3
"""Чтение состояний из контрольной копии ArithmeticKt во время работы ЭЦП."""

import os
from pathlib import Path
import subprocess
import sys


BUILD = Path(__file__).resolve().parents[1] / "build"
JAVA = os.environ.get("LAB_JAVA") or "java"


def observe(command, base, exponent, result):
    print(f"\n{command}")
    probe = str(BUILD / "probe.jar") + os.pathsep + str(BUILD / "flow.jar")
    run = subprocess.run(
        [JAVA, "-Dfile.encoding=UTF-8", "-cp", probe, "lab3.MainKt", *command.split(), "--explain"],
        capture_output=True, encoding="utf-8", timeout=30,
    )
    if run.returncode or run.stdout != result:
        raise ValueError(f"{run.stdout!r} вместо {result!r}. {run.stderr}")
    visits = [list(map(int, row.split()[1:])) for row in run.stderr.splitlines() if row.startswith("@state ")]
    expected = []
    power, factor, acc = exponent, base, 1
    while power:
        expected.extend([[41, power, factor, acc], [12, power, factor, acc]])
        if power % 2:
            expected.append([57, power, factor, acc])
            acc = acc * factor % 323
        expected.append([26, power, factor, acc])
        factor = factor ** 2 % 323
        power //= 2
    expected.extend([[41, 0, factor, acc], [73, 0, factor, acc]])
    if visits != expected or acc != pow(base, exponent, 323):
        raise ValueError("Наблюдавшиеся состояния расходятся с расчётом.")
    print("Остаток показателя   Множитель   Результат   Состояния")
    route = []
    for state, power, factor, acc in visits:
        route.append(str(state))
        if state in (26, 73):
            print(f"{power:18} {factor:12} {acc:11}   {' → '.join(route)}")
            route.clear()
    print(f"Посещений диспетчера — {len(visits)}. {base}^{exponent} mod 323 = {acc}. Ответ программы — {result}.")


if __name__ == "__main__":
    try:
        print("Наблюдение за powMod из flow.jar с диагностическим классом из probe.jar.")
        print("Строки фиксируют вход в 26 до сдвига либо вход в 73 перед выходом.")
        observe("sign --p 17 --q 19 --e 43 --text БГУИР", 93, 67, "206")
        observe("verify --n 323 --e 43 --text БГУИР --signature 206", 206, 43, "VALID")
    except (OSError, ValueError, subprocess.TimeoutExpired) as error:
        sys.exit(f"Проверка переходов не пройдена. {error}")
