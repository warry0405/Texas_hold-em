import os
import re

from docx import Document
from docx.enum.text import WD_ALIGN_PARAGRAPH
from docx.oxml.ns import qn
from docx.shared import Cm, Inches, Pt, RGBColor

SRC = os.path.join("docs", "18-课程设计报告.md")
OUT = os.path.join("output", "report", "课程设计报告.docx")
os.makedirs(os.path.dirname(OUT), exist_ok=True)

BODY_FONT = "宋体"
HEAD_FONT = "微软雅黑"
MONO_FONT = "Consolas"


def font(run, name=BODY_FONT, size=10.5, bold=None, italic=None, color=None):
    run.font.name = name
    run._element.get_or_add_rPr().rFonts.set(qn("w:eastAsia"), name)
    run.font.size = Pt(size)
    if bold is not None:
        run.font.bold = bold
    if italic is not None:
        run.font.italic = italic
    if color is not None:
        run.font.color.rgb = color


def add_runs(paragraph, text, size=10.5, bold=False, color=None):
    """Render **bold**, `code` and [label](target) inline."""
    pattern = re.compile(r"(\*\*.+?\*\*|`[^`]+`|\[[^\]]+\]\([^)]+\))")
    position = 0
    for match in pattern.finditer(text):
        if match.start() > position:
            run = paragraph.add_run(text[position:match.start()])
            font(run, BODY_FONT, size, bold=bold, color=color)
        token = match.group(0)
        if token.startswith("**"):
            run = paragraph.add_run(token[2:-2])
            font(run, BODY_FONT, size, bold=True, color=color)
        elif token.startswith("`"):
            run = paragraph.add_run(token[1:-1])
            font(run, MONO_FONT, size - 0.5, color=color)
        else:
            label = re.match(r"\[([^\]]+)\]", token).group(1)
            run = paragraph.add_run(label)
            font(run, BODY_FONT, size, bold=bold, color=color)
        position = match.end()
    if position < len(text):
        run = paragraph.add_run(text[position:])
        font(run, BODY_FONT, size, bold=bold, color=color)


document = Document()
section = document.sections[0]
section.page_width = Cm(21)
section.page_height = Cm(29.7)
section.left_margin = Cm(2.6)
section.right_margin = Cm(2.6)
section.top_margin = Cm(2.5)
section.bottom_margin = Cm(2.5)

normal = document.styles["Normal"]
normal.font.name = BODY_FONT
normal.font.size = Pt(10.5)
normal.element.get_or_add_rPr().rFonts.set(qn("w:eastAsia"), BODY_FONT)

for name, size in (("Heading 1", 15), ("Heading 2", 12.5), ("Heading 3", 11)):
    style = document.styles[name]
    style.font.name = HEAD_FONT
    style.font.size = Pt(size)
    style.font.bold = True
    style.font.color.rgb = RGBColor(0x17, 0x3E, 0x32)
    style.element.get_or_add_rPr().rFonts.set(qn("w:eastAsia"), HEAD_FONT)

# Cover page
for text, size, bold in (
    ("成都理工大学", 22, True),
    ("《人工智能课程设计》报告", 18, True),
):
    paragraph = document.add_paragraph()
    paragraph.alignment = WD_ALIGN_PARAGRAPH.CENTER
    run = paragraph.add_run(text)
    font(run, HEAD_FONT, size, bold=True, color=RGBColor(0x17, 0x3E, 0x32))

document.add_paragraph()
title = document.add_paragraph()
title.alignment = WD_ALIGN_PARAGRAPH.CENTER
run = title.add_run("双人在线德州扑克平台")
font(run, HEAD_FONT, 26, bold=True)

subtitle = document.add_paragraph()
subtitle.alignment = WD_ALIGN_PARAGRAPH.CENTER
run = subtitle.add_run("题目三（博弈类）：计算机博弈在线平台开发")
font(run, HEAD_FONT, 13, color=RGBColor(0x5A, 0x63, 0x5A))

document.add_paragraph()
document.add_paragraph()

info = document.add_table(rows=5, cols=2)
info.style = "Table Grid"
info.alignment = WD_ALIGN_PARAGRAPH.CENTER
for index, label in enumerate(("姓名", "学号", "班级", "指导教师", "日期")):
    cell = info.cell(index, 0)
    cell.text = ""
    run = cell.paragraphs[0].add_run(label)
    font(run, BODY_FONT, 11, bold=True)
    blank = info.cell(index, 1)
    blank.text = ""
    run = blank.paragraphs[0].add_run("　")
    font(run, BODY_FONT, 11)

document.add_paragraph()
note = document.add_paragraph()
note.alignment = WD_ALIGN_PARAGRAPH.CENTER
run = note.add_run("封面请替换为学校下发的课程设计封面模板后提交")
font(run, BODY_FONT, 9, italic=True, color=RGBColor(0x88, 0x88, 0x88))
document.add_page_break()

lines = open(SRC, encoding="utf-8").read().splitlines()
index = 0
started = False
while index < len(lines):
    line = lines[index]
    stripped = line.strip()

    if not started:
        if stripped.startswith("## "):
            started = True
        else:
            index += 1
            continue

    if not stripped:
        index += 1
        continue

    if stripped.startswith("```"):
        index += 1
        code = []
        while index < len(lines) and not lines[index].strip().startswith("```"):
            code.append(lines[index])
            index += 1
        index += 1
        for row in code:
            paragraph = document.add_paragraph()
            paragraph.paragraph_format.space_after = Pt(0)
            paragraph.paragraph_format.line_spacing = 1.0
            run = paragraph.add_run(row if row else " ")
            font(run, MONO_FONT, 9)
        continue

    if stripped.startswith("|"):
        rows = []
        while index < len(lines) and lines[index].strip().startswith("|"):
            raw = lines[index].strip().strip("|")
            cells = [cell.strip() for cell in raw.split("|")]
            if not all(re.fullmatch(r":?-{2,}:?", cell) for cell in cells):
                rows.append(cells)
            index += 1
        if rows:
            width = max(len(row) for row in rows)
            table = document.add_table(rows=len(rows), cols=width)
            table.style = "Table Grid"
            for row_index, row in enumerate(rows):
                for col_index in range(width):
                    text = row[col_index] if col_index < len(row) else ""
                    cell = table.cell(row_index, col_index)
                    cell.text = ""
                    paragraph = cell.paragraphs[0]
                    add_runs(paragraph, text, size=9, bold=row_index == 0)
            document.add_paragraph()
        continue

    image = re.match(r"!\[([^\]]*)\]\(([^)]+)\)", stripped)
    if image:
        alt, target = image.group(1), image.group(2)
        path = os.path.normpath(os.path.join("docs", target))
        if os.path.exists(path):
            paragraph = document.add_paragraph()
            paragraph.alignment = WD_ALIGN_PARAGRAPH.CENTER
            paragraph.add_run().add_picture(path, width=Inches(5.6))
            caption = document.add_paragraph()
            caption.alignment = WD_ALIGN_PARAGRAPH.CENTER
            run = caption.add_run(alt)
            font(run, BODY_FONT, 9, italic=True, color=RGBColor(0x66, 0x66, 0x66))
        index += 1
        continue

    if stripped.startswith("### "):
        paragraph = document.add_paragraph(style="Heading 3")
        add_runs(paragraph, stripped[4:], size=11)
        index += 1
        continue

    if stripped.startswith("## "):
        paragraph = document.add_paragraph(style="Heading 1")
        add_runs(paragraph, stripped[3:], size=15)
        index += 1
        continue

    if stripped.startswith("> "):
        paragraph = document.add_paragraph()
        run = paragraph.add_run(stripped[2:])
        font(run, BODY_FONT, 9.5, italic=True, color=RGBColor(0x66, 0x66, 0x66))
        index += 1
        continue

    if re.match(r"^[-*] ", stripped):
        paragraph = document.add_paragraph(style="List Bullet")
        add_runs(paragraph, stripped[2:])
        index += 1
        continue

    numbered = re.match(r"^\d+\.\s+(.*)$", stripped)
    if numbered:
        paragraph = document.add_paragraph(style="List Number")
        add_runs(paragraph, numbered.group(1))
        index += 1
        continue

    paragraph = document.add_paragraph()
    paragraph.paragraph_format.first_line_indent = Cm(0.74)
    paragraph.paragraph_format.line_spacing = 1.4
    add_runs(paragraph, stripped)
    index += 1

document.save(OUT)

check = Document(OUT)
pictures = len(check.inline_shapes)
print("saved", OUT)
print("paragraphs", len(check.paragraphs), "tables", len(check.tables), "images", pictures)
