[← Курс](../../../README.md)　/　[Стеганография](../)　/　Лабораторная № 4

# Водяной знак в тексте

Один пробел между словами кодирует ноль, два пробела — единицу. Сравните [контейнер](../examples/cover.txt) и [текст со знаком](../examples/marked.txt). В [нормализованной копии](../examples/normalized.txt) лишние пробелы удалены, поэтому прочитать знак уже нельзя.

[Отчёт](docs/report.pdf) · [Руководство](docs/manual.pdf) · [Теория](docs/theory.pdf) · [Формат данных](../docs/FORMAT.md) · [Алгоритм](src/main/kotlin/TextWatermark.kt)

## Быстрый запуск

Первый запуск требует JDK 17+ и Kotlin/JVM. Для запуска собранного `build/text_watermark.jar` достаточно Java 17+.

```bash
cd labs/lab4_steganography/text_watermark
./run.sh demo
./run.sh capacity --input ../examples/cover.txt
./run.sh verify --input ../examples/marked.txt --message ../examples/watermark.txt
./run.sh embed --input ../examples/cover.txt --text 'Автор' --output my_marked.txt
./run.sh extract --input my_marked.txt --output recovered.txt
./test.sh
```

Эти пути рассчитаны на запуск из каталога модуля. Для сборки нужен соседний каталог [common](../common/).

В каталоге [docs](docs/) лежат исходники LaTeX. Для пересборки PDF выполните `./docs/build-docs.sh`.
