"""Построение векторной схемы. Python 3 и ReportLab, гарнитура Times New Roman."""
import os
from pathlib import Path
from reportlab.pdfgen import canvas
from reportlab.pdfbase import pdfmetrics
from reportlab.pdfbase.ttfonts import TTFont
from reportlab.lib.colors import HexColor

fonts = Path(os.environ.get("FONT_DIR", "/System/Library/Fonts/Supplemental"))
pdfmetrics.registerFont(TTFont("T", str(fonts / "Times New Roman.ttf")))
pdfmetrics.registerFont(TTFont("B", str(fonts / "Times New Roman Bold.ttf")))
pdf = canvas.Canvas(str(Path(__file__).with_name("flow.pdf")), pagesize=(474, 154), invariant=True)
pdf.setTitle("Переходы диспетчера модульной степени")
pdf.setAuthor("Шушкевич Дмитрий Витальевич")
ink = HexColor("#192e42")
pdf.setLineWidth(0.9)
pdf.setFillColor(ink)
pdf.setStrokeColor(ink)


def text(x, y, value, font="T", size=11):
    pdf.setFont(font, size)
    pdf.drawCentredString(x, y, value)


def node(x, y, width, n, action):
    pdf.setFillColor(HexColor("#edf2f6"))
    pdf.rect(x, y, width, 34, fill=1)
    pdf.setFillColor(ink)
    pdf.line(x + 26, y, x + 26, y + 34)
    text(x + 13, y + 13, str(n), "B", 12)
    text(x + (width + 26) / 2, y + 13, action, size=11.5)


def arrow(x, y, end_x, end_y):
    pdf.line(x, y, end_x, end_y)
    pdf.saveState()
    pdf.translate(end_x, end_y)
    if x == end_x:
        pdf.rotate(-90)
    path = pdf.beginPath()
    path.moveTo(0, 0)
    path.lineTo(-6, 2.5)
    path.lineTo(-6, -2.5)
    path.close()
    pdf.drawPath(path, fill=1, stroke=0)
    pdf.restoreState()


node(22, 111, 102, 41, "P = 0?")
node(170, 111, 120, 12, "P нечётно?")
node(332, 111, 138, 57, "R ← R · F mod n")
node(22, 31, 102, 73, "Выход")
node(170, 31, 300, 26, "F ← F² mod n,   P ← P div 2")
arrow(124, 128, 170, 128)
text(146, 133, "нет")
arrow(290, 128, 332, 128)
text(311, 133, "да")
arrow(73, 111, 73, 65)
text(86, 85, "да")
arrow(230, 111, 230, 65)
text(244, 85, "нет")
arrow(401, 111, 401, 65)
pdf.line(320, 31, 320, 5)
pdf.line(320, 5, 3, 5)
pdf.line(3, 5, 3, 128)
arrow(3, 128, 22, 128)
text(160, 10, "Переход к следующему биту")
pdf.showPage()
pdf.save()
