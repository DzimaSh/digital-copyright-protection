"""Build report illustrations from measured results; requires Pillow and numpy."""
import json
from pathlib import Path
import numpy as np
from PIL import Image, ImageDraw, ImageFont

ROOT = Path(__file__).resolve().parents[1]
figures = ROOT / "docs" / "figures"
figures.mkdir(exist_ok=True)
original = np.array(Image.open(ROOT / "examples" / "cover.png").convert("RGB"))
marked = np.array(Image.open(ROOT / "examples" / "marked.png").convert("RGB"))
diff = np.clip(np.abs(original.astype(int) - marked.astype(int)) * 255, 0, 255).astype("uint8")
font = ImageFont.truetype("/System/Library/Fonts/Supplemental/Times New Roman.ttf", 28)
figure = Image.new("RGB", (1576, 440), "white")
draw = ImageDraw.Draw(figure)
for i, (data, title) in enumerate(zip([original, marked, diff], ["Исходный контейнер", "После BPCS", "Разность × 255"])):
    x = 10 + i * 524
    draw.text((x + 256, 20), title, fill="black", font=font, anchor="mt")
    figure.paste(Image.fromarray(data), (x, 52))
figure.save(figures / "comparison.png")

results = json.loads((ROOT / "examples" / "experiment.json").read_text())
lines = [
    r"\begin{center}", r"\small",
    r"\begin{tabular}{r r r r r r r}", r"\toprule",
    r"$p$ & $\alpha_0$ & $B$ & $C_i$, байт & $L_{90\%}$, байт & PSNR, дБ & $\Delta_{\max}$\\",
    r"\midrule",
]
for row in results["sweep"]:
    lines.append("%d & %.1f & %d & %d & %d & %.4f & %d\\\\" % (
        row["planes"], row["threshold"], row["eligible"], row["capacity"],
        row["load_bytes"], row["load_psnr"], row["load_max_delta"],
    ))
lines += [r"\bottomrule", r"\end{tabular}", r"\end{center}"]
(ROOT / "docs" / "results-table.tex").write_text("\n".join(lines) + "\n")
print("Generated comparison.png and results-table.tex")
