#!/usr/bin/env python3
"""Проверка пяти сборок через внешний интерфейс Java, независимо от тестов Kotlin."""

import os
from pathlib import Path
import shlex
import subprocess
import sys
import tempfile


BUILD = Path(__file__).resolve().parents[1] / "build"
VARIANTS = ("original", "lexical", "identifiers", "flow", "lab6")
JAVA = os.environ.get("LAB_JAVA") or "java"


def expect(label, actual, expected):
    if actual != expected:
        raise ValueError(f"{label} — ожидалось {expected!r}, получено {actual!r}")


def suite(jar, folder):
    """Проверить эталонные значения и сохранить полное наблюдаемое поведение."""
    data = bytes(range(256))
    files = {"m.bin": data, "changed.bin": data[:-1] + b"\xfe"}
    for name, content in files.items():
        (folder / name).write_bytes(content)
    results = {}

    def check(title, command, out="", status=0, *, stdin=b"", fragment=None, err=None):
        run = subprocess.run(
            [JAVA, "-Dfile.encoding=UTF-8", "-jar", str(jar), *shlex.split(command)],
            cwd=folder, input=stdin, capture_output=True, timeout=30,
        )
        stdout, stderr = run.stdout.decode(), run.stderr.decode()
        label = f"{jar.name} / {title}"
        if run.returncode != status:
            raise ValueError(f"{label} — код {run.returncode} вместо {status}. {stderr}")
        if fragment is None:
            expect(f"{label} / stdout", stdout, out)
        elif fragment not in stdout:
            raise ValueError(f"{label} — в stdout нет {fragment!r}")
        if err is None:
            expect(f"{label} / stderr", stderr, "")
        elif err not in stderr:
            raise ValueError(f"{label} — в stderr нет {err!r}. Получено {stderr!r}")
        snapshot = {p.name: p.read_bytes() for p in folder.iterdir()}
        expect(f"{label} / список файлов", sorted(snapshot), sorted(files))
        for name, content in files.items():
            expect(f"{label} / {name}", snapshot[name], content)
        results[title] = (run.returncode, run.stdout, run.stderr, snapshot)

    key = "--p 17 --q 19 --e 43"
    verify = "verify --n 323 --e 43"
    check("Справка", "--help", fragment="--signature-file")
    check("Демонстрация", "demo", fragment="h(АВ)=305; h(АТ)=305; S=305; VALID")
    check("Меню", "", stdin="3\n\n\n\n\nБГУИР\n0\n0\n".encode(), fragment="[1]: 93")
    check("Ключи", f"keygen {key} --explain", fragment="d=67", err="(43)*(67) + (288)*(-10) = 1")
    check("Хеш", "hash --n 323 --text БГУИР --explain", "93", err="H5 = (140 + 18)^2 mod 323 = 93")
    check("Пустой ввод", "hash --n 323 --stdin", "100")
    check("Все байты", "hash --n 323 --stdin --encoding bytes --h0 37", "101", stdin=data)
    check("Подпись", f"sign {key} --text БГУИР --explain", "206", err="93 ^ 67 mod 323 = 206")
    check("Подлинник", f"{verify} --text БГУИР --signature 206 --explain", "VALID", err="206 ^ 43 mod 323 = 93")
    check("Замена буквы", f"{verify} --text БРУИР --signature 206", "INVALID", 1)
    check("Замена подписи", f"{verify} --text БГУИР --signature 207", "INVALID", 1)
    check("Подпись АВ", f"sign {key} --text АВ", "305")
    check("Коллизия АТ", f"{verify} --text АТ --signature 305", "VALID")
    check("Регистр", "hash --n 323 --text а", status=2, err="Блок 1")
    check("Повтор параметра", "hash --n 323 --n 323 --text А", status=2, err="указан дважды")
    check("Необратимая экспонента", "keygen --p 17 --q 19 --e 3", status=2, err="Обратного элемента нет")
    check("Подпись вне диапазона", f"{verify} --text БГУИР --signature 323", status=2, err="0 <= S < n")

    # Эталонные файлы фиксируют формат обмена, включая завершающие переводы строк.
    export = f"keygen {key} --public-out public.key --private-out private.key"
    files["public.key"] = b"RSA-LAB3-PUBLIC-V1\nn=323\ne=43\n"
    files["private.key"] = b"RSA-LAB3-PRIVATE-V1\np=17\nq=19\nn=323\ne=43\nd=67\n"
    check("Экспорт", export, fragment="public.key, private.key")
    check("Повтор экспорта", export.replace("--e 43", "--e 5"), status=2, err="уже существуют")
    files["m.sig"] = b"RSA-LAB3-SIGNATURE-V1\nn=323\ne=43\nencoding=bytes\nh0=37\ns=118\n"
    sign_file = "sign --private private.key --input m.bin --encoding bytes --h0 37 --output m.sig"
    check("Отделённая подпись", sign_file, "118")
    check("Повтор записи", sign_file.replace("m.bin", "changed.bin"), status=2, err="m.sig")
    verify_file = "verify --public public.key --input m.bin --signature-file m.sig"
    check("Проверка файла", verify_file, "VALID")
    check("Замена байта", verify_file.replace("m.bin", "changed.bin"), "INVALID", 1)
    check("Другой ключ", "verify --n 323 --e 5 --input m.bin --signature-file m.sig",
          "INVALID", 1, err="Открытый ключ не совпадает")
    files["bad.sig"] = files["m.sig"] + b"s=118\n"
    (folder / "bad.sig").write_bytes(files["bad.sig"])
    check("Повтор поля", verify_file.replace("m.sig", "bad.sig"), status=2, err="повторное поле")
    return results


def main():
    jars = [BUILD / f"{name}.jar" for name in VARIANTS]
    for jar in jars:
        if not jar.is_file():
            raise FileNotFoundError(f"Нет сборки {jar.name}. Выполните ./build.sh")

    print("Сравнение с эталонными значениями и исходной программой")
    baseline = None
    for jar in jars:
        with tempfile.TemporaryDirectory(prefix="lab6-") as directory:
            results = suite(jar, Path(directory))
        if baseline is None:
            baseline = results
        else:
            for title, expected in baseline.items():
                for field, a, b in zip(("код", "stdout", "stderr", "файлы"), results[title], expected):
                    if a != b:
                        raise ValueError(f"{jar.name} / {title} — {field} отличается от original.jar")
        print(f"  {jar.name:<18} {len(results)} из {len(results)} сценариев пройдены", flush=True)
    print(f"Всего запусков — {len(jars) * len(baseline)}. Расхождений нет.")
    print("БГУИР → 93 → 206 → VALID. Подмена буквы или подписи → INVALID.")
    print("Коллизия АВ и АТ сохранилась. Файлы, stdout, stderr и коды совпадают.")


if __name__ == "__main__":
    try:
        main()
    except (OSError, ValueError, subprocess.TimeoutExpired) as error:
        sys.exit(f"Проверка не пройдена. {error}")
