![Защита авторского права · БГУИР · ИТСЗАП. На схеме шифр железнодорожной изгороди превращает COPYRIGHT в CRTOYIHPG.](.github/assets/cover.svg)

<p align="center">
  <a href="materials/">Программа и литература</a>　·　
  <a href="labs/">Шесть экспериментов</a>　·　
  <a href="research/">Эллиптические кривые</a>
</p>

Практикум магистратуры БГУИР по дисциплине **«Информационно-технические средства защиты авторского права»**. Лабораторные написаны на Kotlin/JVM. Отчёты, руководства и протоколы экспериментов можно читать прямо на GitHub.

## Лабораторные работы

| № | Работа | Что проверить | Документы |
| :---: | :--- | :--- | :--- |
| 01 | [Шифры перестановки](labs/lab1_transposition/) | Как восстановить порядок букв по ключу | [Отчёт](labs/lab1_transposition/docs/report.pdf) · [Руководство](labs/lab1_transposition/docs/manual.pdf) |
| 02 | [Криптосистема Рабина](labs/lab2_rabin/) | Почему у одного шифроблока четыре прообраза | [Отчёт](labs/lab2_rabin/docs/report.pdf) · [Руководство](labs/lab2_rabin/docs/manual.pdf) · [Теория](labs/lab2_rabin/docs/theory.pdf) |
| 03 | [Подпись RSA](labs/lab3_rsa/) | Как замена одной буквы влияет на проверку подписи | [Отчёт](labs/lab3_rsa/docs/report.pdf) · [Руководство](labs/lab3_rsa/docs/manual.pdf) · [Теория](labs/lab3_rsa/docs/theory.pdf) |
| 04 | [Знак в тексте](labs/lab4_steganography/text_watermark/) | Что происходит с меткой при удалении лишних пробелов | [Отчёт](labs/lab4_steganography/text_watermark/docs/report.pdf) · [Руководство](labs/lab4_steganography/text_watermark/docs/manual.pdf) · [Теория](labs/lab4_steganography/text_watermark/docs/theory.pdf) |
| 05 | [Знак в изображении](labs/lab4_steganography/image_bpcs/) | Сколько пикселей меняет алгоритм BPCS | [Отчёт](labs/lab4_steganography/image_bpcs/docs/report.pdf) · [Руководство](labs/lab4_steganography/image_bpcs/docs/manual.pdf) · [Теория](labs/lab4_steganography/image_bpcs/docs/theory.pdf) |
| 06 | [Обфускация кода](labs/lab6_obfuscation/) | Совпадают ли результаты пяти версий программы RSA | [Отчёт](labs/lab6_obfuscation/docs/report.pdf) · [Руководство](labs/lab6_obfuscation/docs/manual.pdf) · [Теория](labs/lab6_obfuscation/docs/theory.pdf) |

## Повторить пример с обложки

Проверенная среда для сборки — **Bash**, **JDK 21** и **Kotlin/JVM 2.3.10**. Для шестой работы также нужен **Python 3.9+**. Выполните команды из корня репозитория. При первом запуске скрипт соберёт выбранную программу.

```bash
./course 1 encrypt rail --rails 3 --text COPYRIGHT --explain
./course 1 decrypt rail --rails 3 --text CRTOYIHPG
```

Первая команда раскладывает буквы зигзагом на три строки. Если прочитать строки слева направо, получатся `CRT`, `OYIH` и `PG`. Вторая команда восстанавливает `COPYRIGHT`.

```bash
./course 2 demo     # Пошаговый пример из практикума
./course 3          # Интерактивное меню
./course 5 --help   # Справка по работе с изображениями
./course test 4     # Тесты одной работы
./course test       # Сборка и тесты всех шести работ
```

[По одному эксперименту на каждую работу →](labs/)

<details>
<summary><strong>Сборка, готовые JAR и Windows</strong></summary>

- В Linux, macOS и WSL добавьте `java` и `kotlinc` в `PATH` или укажите пути к ним через переменные `LAB_JAVA` и `KOTLINC`. Компилятор Kotlin нужен из полной поставки, с каталогом `lib`.
- Скрипты сохраняют JAR в `build/` внутри каждого модуля. Целевая версия JVM — 17. После сборки приложение можно запустить командой `java -Dfile.encoding=UTF-8 -jar labs/lab1_transposition/build/lab1.jar demo`.
- В некоторых PDF описан запуск из архива с готовыми программами. При клонировании из Git сначала выполните `./course test`. В Windows используйте WSL для сборки и `java -jar` или имеющиеся в модулях `run.cmd` для запуска.
- При успешном запуске [GitHub Actions](.github/workflows/course.yml) после отправки изменений в `main` архив `lab-jars` можно скачать из раздела **Actions** и распаковать в `labs/`.

</details>

## Исследование · эллиптические кривые

Как проверить, что подписанная лицензия относится именно к этому файлу? В [реферате](research/elliptic_curve_thesis.pdf) разобрана связь между хешем произведения, правами получателя и подписью Ed25519. [Эксперимент на Python](research/) включает 16 проверок, от арифметики точек до подмены документа.

> [!NOTE]
> Примеры используют учебные параметры и открыто опубликованные тестовые ключи. Для защиты реальных документов они непригодны.
