[← Курс](../README.md)　/　[Практикум](../materials/Практика_КиОКИ_ИТСЗАП.pdf)

# Шесть экспериментов

Выполняйте команды из корня репозитория. Ссылки на протоколы показывают результаты без локальной сборки.

## 01　[Шифры перестановки](lab1_transposition/)

```bash
./course 1 encrypt rail --rails 3 --text COPYRIGHT --explain
```

На трёх строках маршрут повторяется через четыре буквы. Замените `3` на `4` и сравните порядок чтения. [Разбор четырёх методов](lab1_transposition/examples/demo.txt)

## 02　[Криптосистема Рабина](lab2_rabin/)

```bash
./course 2 decrypt --p 11 --q 19 --b 173 --numbers 95 --explain
```

Каждое из чисел `17 19 74 171` даёт 95 при повторном шифровании. В текстовом режиме программа проверяет структуру восстановленного блока, чтобы выбрать один вариант. [Ход вычислений](lab2_rabin/examples/demo.txt)

## 03　[Цифровая подпись RSA](lab3_rsa/)

```bash
./course 3 verify --n 323 --e 43 --text БГУИР --signature 206
./course 3 verify --n 323 --e 43 --text БРУИР --signature 206
```

Второе сообщение отличается одной буквой. Для первого программа вернёт `VALID`, для второго — `INVALID` и код завершения 1. [Эксперимент с файлами](lab3_rsa/examples/file-demo.txt)

## 04　[Водяной знак в тексте](lab4_steganography/text_watermark/)

```bash
data=labs/lab4_steganography/examples
./course 4 verify --input "$data/marked.txt" --message "$data/watermark.txt"
```

Результат — `MATCH`. Повторите команду с `normalized.txt` вместо `marked.txt`. Слова остались прежними, но после нормализации пробелов заголовок знака прочитать невозможно. [Формат данных](lab4_steganography/docs/FORMAT.md)

## 05　[Водяной знак в изображении](lab4_steganography/image_bpcs/)

```bash
base=labs/lab4_steganography
./course 5 metrics --original "$base/examples/cover.png" \
  --input "$base/image_bpcs/examples/marked.png"
```

В изображении 512 × 384 изменились **962 пикселя**. Ни один цветовой канал не изменился больше чем на единицу. Справа разность усилена в 255 раз.

[![Исходная текстура, изображение с меткой и усиленная разность](lab4_steganography/image_bpcs/docs/figures/comparison.png)](lab4_steganography/image_bpcs/examples/)

[Проверить извлечение метки](lab4_steganography/image_bpcs/examples/) · [Сравнить ёмкости двух контейнеров](lab4_steganography/)

## 06　[Обфускация программы RSA](lab6_obfuscation/)

```bash
./course 6 --variant original sign --p 17 --q 19 --e 43 --text БГУИР
./course 6 sign --p 17 --q 19 --e 43 --text БГУИР
```

Обе программы выводят `206`. В них сохранены интерфейс и номер работы № 3, чтобы можно было сравнить вывод побайтно. [Пять версий кода](lab6_obfuscation/examples/showcase.txt) · [Протокол 125 запусков](lab6_obfuscation/examples/tests.txt)
