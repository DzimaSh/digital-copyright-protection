[← Курс](../../../README.md)　/　[Стеганография](../)　/　Лабораторная № 5

# Водяной знак в изображении

BPCS выбирает сложные блоки 8 × 8 в битовых плоскостях изображения. В примере метка длиной 176 байт меняет 962 пикселя из 196 608. На правой панели разность усилена в 255 раз.

![Исходная текстура, результат BPCS и усиленная разность](docs/figures/comparison.png)

[Отчёт](docs/report.pdf) · [Руководство](docs/manual.pdf) · [Теория](docs/theory.pdf) · [Формат данных](../docs/FORMAT.md) · [Алгоритм](src/main/kotlin/Bpcs.kt)

## Быстрый запуск

Первый запуск требует JDK 17+ и Kotlin/JVM. Для запуска собранного `build/image_bpcs.jar` достаточно Java 17+.

```bash
cd labs/lab4_steganography/image_bpcs
./run.sh demo
./run.sh capacity --input ../examples/cover.png
./run.sh verify --input examples/marked.png --message examples/watermark.txt
./run.sh embed --input ../examples/cover.png --text 'Автор' --output my_marked.png
./run.sh extract --input my_marked.png --output recovered.txt
./run.sh metrics --original ../examples/cover.png --input my_marked.png
./test.sh
```

По умолчанию `--threshold 0.3 --planes 4`; для извлечения используйте те же параметры. Вход/выход PNG/BMP truecolor 8 бит, PNG также RGBA. Карта сопряжений встроена. Исходная картинка для извлечения не нужна.

Пути рассчитаны на запуск из каталога модуля. Для сборки нужен соседний каталог [common](../common/).

В каталоге [docs](docs/) лежат исходники LaTeX. Для пересборки PDF выполните `./docs/build-docs.sh`.

[Файловый эксперимент](examples/) повторяется командой `./examples/reproduce.sh` в новом временном каталоге.
