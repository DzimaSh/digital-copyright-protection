#!/usr/bin/env python3
"""Reproduce CLI experiments using only Python's standard library and the two JARs."""
import hashlib
import json
import os
from pathlib import Path
import re
import subprocess
import sys

ROOT = Path(__file__).resolve().parents[1]
JAVA = os.environ.get("LAB_JAVA", "java")
OUTPUT = Path(sys.argv[1]).resolve() if len(sys.argv) == 2 else ROOT / "examples"
OUTPUT.mkdir(parents=True, exist_ok=True)
LOG = []


def run(module, *args, expected=0):
    command = [JAVA, "-Dfile.encoding=UTF-8", "-jar", str(ROOT / module / "build" / (module + ".jar")), *map(str, args)]
    result = subprocess.run(command, stdout=subprocess.PIPE, stderr=subprocess.PIPE)
    LOG.append("$ " + module + " " + " ".join(map(str, args)).replace(str(OUTPUT), "<output>"))
    stdout = result.stdout.decode("utf-8")
    LOG.append(stdout.rstrip())
    if result.stderr:
        LOG.append(result.stderr.decode("utf-8").rstrip())
    LOG.append("exit=" + str(result.returncode) + "\n")
    if result.returncode != expected:
        raise RuntimeError("Unexpected exit code: " + str(result.returncode))
    return stdout


def capacity(text):
    return int(re.search(r"полезная ёмкость: (\d+)", text).group(1))


paragraphs = [
    "Цифровой документ содержит не только сведения об исследовании но и особенности его представления. "
    "Для защиты авторского материала можно поместить в него дополнительную информацию о создателе. "
    "При чтении документа получатель воспринимает обычный связный текст и сохраняет его смысл. "
    "Специальная программа анализирует длины промежутков между словами и восстанавливает водяной знак.",
    "Перед началом опыта необходимо оценить ёмкость выбранного контейнера. "
    "Один подходящий промежуток между словами позволяет представить один двоичный разряд. "
    "В качестве нулевого разряда используется один пробел а единичный разряд передаётся двумя пробелами. "
    "Количество букв исходного текста при таком преобразовании остаётся прежним. "
    "Переводы строк и знаки пунктуации программа сохраняет без изменений.",
    "В графическом изображении полезно рассмотреть отдельные битовые плоскости цветовых каналов. "
    "Однородные области несут заметные детали рисунка и должны сохраняться. "
    "Сложные области можно использовать для размещения данных после вычисления меры сложности. "
    "Восстановление сообщения требует согласованных правил обхода блоков и точного сохранения всех значений пикселей.",
]
cover = "Заметки к лабораторной работе о цифровых водяных знаках\n\n" + "\n\n".join(
    "Наблюдение " + str(i + 1) + "\n" + paragraphs[i % len(paragraphs)] for i in range(72)
) + "\n"
message = (
    "Автор: Шушкевич Дмитрий Витальевич\n"
    "Группа: 556301\n"
    "Работа: Стеганография, лабораторная 4\n"
    "Дата: 2026-11-17\n"
).encode("utf-8")
(OUTPUT / "cover.txt").write_bytes(cover.encode("utf-8"))
(OUTPUT / "watermark.txt").write_bytes(message)
binary = bytes((i * 73 + 19) % 256 for i in range(4096))
(OUTPUT / "payload.bin").write_bytes(binary)
results = {"payload_bytes": len(message), "payload_sha256": hashlib.sha256(message).hexdigest()}

results["text_capacity"] = capacity(run("text_watermark", "capacity", "--input", OUTPUT / "cover.txt"))
run("text_watermark", "embed", "--input", OUTPUT / "cover.txt", "--message", OUTPUT / "watermark.txt", "--output", OUTPUT / "marked.txt")
run("text_watermark", "extract", "--input", OUTPUT / "marked.txt", "--output", OUTPUT / "text_recovered.txt")
assert (OUTPUT / "text_recovered.txt").read_bytes() == message
run("text_watermark", "verify", "--input", OUTPUT / "marked.txt", "--message", OUTPUT / "watermark.txt")
run("text_watermark", "verify", "--input", OUTPUT / "marked.txt", "--text", "Другой автор", expected=1)
marked = (OUTPUT / "marked.txt").read_text("utf-8")
assert re.sub(" +", " ", cover) == re.sub(" +", " ", marked)
results["text_gaps"] = len(re.findall(r"(?<=[^\W_]) +(?=[^\W_])", cover))
results["text_original_bytes"] = len(cover.encode("utf-8"))
results["text_marked_bytes"] = len(marked.encode("utf-8"))
(OUTPUT / "normalized.txt").write_text(re.sub(" +", " ", marked), encoding="utf-8")
run("text_watermark", "extract", "--input", OUTPUT / "normalized.txt", "--output", OUTPUT / "should_not_exist.txt", expected=2)

run("image_bpcs", "sample", "--output", OUTPUT / "cover.png")
results["image_capacity"] = capacity(run("image_bpcs", "capacity", "--input", OUTPUT / "cover.png"))
run("image_bpcs", "embed", "--input", OUTPUT / "cover.png", "--message", OUTPUT / "watermark.txt", "--output", OUTPUT / "marked.png")
run("image_bpcs", "extract", "--input", OUTPUT / "marked.png", "--output", OUTPUT / "image_recovered.txt")
assert (OUTPUT / "image_recovered.txt").read_bytes() == message
run("image_bpcs", "verify", "--input", OUTPUT / "marked.png", "--message", OUTPUT / "watermark.txt")
run("image_bpcs", "verify", "--input", OUTPUT / "marked.png", "--text", "Другой автор", expected=1)
run("image_bpcs", "extract", "--input", OUTPUT / "marked.png", "--planes", "3", "--output", OUTPUT / "wrong_params.txt", expected=2)
results["image_metrics"] = run("image_bpcs", "metrics", "--original", OUTPUT / "cover.png", "--input", OUTPUT / "marked.png").strip()
results["sweep"] = []
for planes, threshold in [(1, 0.3), (2, 0.3), (4, 0.2), (4, 0.3), (4, 0.4), (4, 0.5), (8, 0.3)]:
    parameters = ["--planes", str(planes), "--threshold", str(threshold)]
    cap_text = run("image_bpcs", "capacity", "--input", OUTPUT / "cover.png", *parameters)
    output = OUTPUT / ("sweep_p%d_t%d.png" % (planes, threshold * 100))
    embed_text = run("image_bpcs", "embed", "--input", OUTPUT / "cover.png", "--message", OUTPUT / "payload.bin", "--output", output, *parameters)
    recovered = OUTPUT / (output.stem + ".bin")
    run("image_bpcs", "extract", "--input", output, "--output", recovered, *parameters)
    assert recovered.read_bytes() == binary
    result = {
        "planes": planes, "threshold": threshold,
        "eligible": int(re.search(r"пригодных: (\d+)", cap_text).group(1)),
        "capacity": capacity(cap_text),
        "mse": float(re.search(r"MSE: ([\d.]+)", embed_text).group(1)),
        "psnr": float(re.search(r"PSNR: ([\d.]+)", embed_text).group(1)),
        "max_delta": int(re.search(r"изменение канала: (\d+)", embed_text).group(1)),
    }
    load_size = result["capacity"] * 9 // 10
    load_data = bytes((i * 73 + 19) % 256 for i in range(load_size))
    load_source = OUTPUT / "load.bin"
    load_source.write_bytes(load_data)
    load_output = OUTPUT / "load.png"
    load_text = run("image_bpcs", "embed", "--input", OUTPUT / "cover.png", "--message", load_source, "--output", load_output, *parameters)
    load_recovered = OUTPUT / "load_recovered.bin"
    run("image_bpcs", "extract", "--input", load_output, "--output", load_recovered, *parameters)
    assert load_recovered.read_bytes() == load_data
    result.update({
        "load_bytes": load_size,
        "load_mse": float(re.search(r"MSE: ([\d.]+)", load_text).group(1)),
        "load_psnr": float(re.search(r"PSNR: ([\d.]+)", load_text).group(1)),
        "load_max_delta": int(re.search(r"изменение канала: (\d+)", load_text).group(1)),
    })
    load_source.unlink()
    load_output.unlink()
    load_recovered.unlink()
    results["sweep"].append(result)
    output.unlink()
    recovered.unlink()

run("text_watermark", "demo")
run("image_bpcs", "demo")
(OUTPUT / "experiment.json").write_text(json.dumps(results, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
(OUTPUT / "file-demo.txt").write_text("\n".join(LOG) + "\n", encoding="utf-8")
print(json.dumps(results, ensure_ascii=False, indent=2))
print("Протокол: " + str(OUTPUT / "file-demo.txt"))
