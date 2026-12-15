# Пример лабораторной №5

`watermark.txt` содержит метку 176 байт UTF-8 с номером работы 5 и датой 2026-12-08. `marked.png` содержит эту метку, `recovered.txt` — побайтово совпадающий результат извлечения. Исходная текстура находится в `../../examples/cover.png`.

Из каталога `image_bpcs`:

```bash
./run.sh verify --input examples/marked.png --message examples/watermark.txt
./run.sh metrics --original ../examples/cover.png --input examples/marked.png
./examples/reproduce.sh
```

Результат: `MATCH`, MSE 0.00163100, PSNR 76.0063 dB, максимальная разность канала 1, изменено 962 пикселя. Параметры стандартные: порог 0.3, четыре младшие CGC-плоскости.

Скрипт воспроизведения оставляет результат в новом временном каталоге. Версия формата `BPCS4V1!` сохраняется: номер лабораторной в документации не меняет протокол приложения.
