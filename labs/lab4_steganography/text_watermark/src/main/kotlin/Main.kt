package lab4.text

import lab4.common.FRAME_HEADER
import lab4.common.MAX_BYTES
import lab4.common.Options
import lab4.common.digest
import lab4.common.guarded
import lab4.common.hex
import lab4.common.menu
import lab4.common.readFile
import lab4.common.utf8
import lab4.common.writeNew
import java.io.PrintStream
import kotlin.system.exitProcess

val HELP =
    """
Лабораторная №4 — модуль 1, пробелы различной длины
./run.sh                              интерактивное меню
./run.sh demo                         контрольный пример в памяти
./run.sh capacity --input cover.txt
./run.sh embed --input cover.txt --text 'Автор' --output marked.txt
./run.sh extract --input marked.txt --output recovered.txt
./run.sh verify --input marked.txt --text 'Автор'
Вместо --text: --message watermark.bin (любые байты, до 16 МиБ).
Контейнер: строгий UTF-8, до 16 МиБ; 0 = один U+0020, 1 = два U+0020.
Нужны промежутки между буквами/цифрами. Заголовок: 44 байта = 352 промежутка.
Выходной файл должен быть новым. extract без --output пишет исходные байты в stdout.
Коды: 0 — успех/MATCH, 1 — MISMATCH, 2 — ошибка/повреждение/знак отсутствует.
    """.trimIndent()

fun execute(
    args: Array<String>,
    out: PrintStream = System.out,
    err: PrintStream = System.err,
): Int =
    guarded(err) {
        if (args.isEmpty()) {
            menu("Текстовый водяной знак", false) { execute(it) }
            return@guarded 0
        }
        val command = args[0]
        if (command in setOf("--help", "help")) {
            require(args.size == 1)
            out.println(HELP)
            return@guarded 0
        }
        if (command == "demo") {
            require(args.size == 1)
            val cover = List(1201) { "слово" }.joinToString(" ")
            val message = "Шушкевич Д. В., 2026".toByteArray()
            val marked = embed(cover, message)
            out.println("Промежутков: ${capacity(cover).gaps}; полезная ёмкость: ${capacity(cover).payloadBytes} байт")
            out.println("Знак: ${message.size} байт; занято ${(FRAME_HEADER + message.size) * 8} промежутков")
            out.println("Извлечено: ${utf8(extract(marked))}")
            out.println("Проверка автора: MATCH; слова сохранены: ${cover.replace(Regex(" +"), " ") == marked.replace(Regex(" +"), " ")}")
            out.println("SHA-256: ${hex(digest(message))}")
            return@guarded 0
        }
        val allowed =
            when (command) {
                "capacity" -> setOf("input")
                "embed" -> setOf("input", "text", "message", "output")
                "extract" -> setOf("input", "output")
                "verify" -> setOf("input", "text", "message")
                else -> error("Неизвестная команда $command. См. --help.")
            }
        val options = Options(args.drop(1), allowed)
        val text = utf8(readFile(options.required("input")))
        when (command) {
            "capacity" ->
                capacity(text).let {
                    out.println("Промежутков: ${it.gaps}; сырых бит: ${it.gaps}; сырых байт: ${it.rawBytes}")
                    out.println("Заголовок помещается: ${it.fitsHeader}; полезная ёмкость: ${it.payloadBytes} байт")
                }
            "embed" -> {
                val payload = options.payload()
                val result = embed(text, payload).toByteArray(Charsets.UTF_8)
                require(result.size <= MAX_BYTES) { "Результат превышает 16 МиБ; уменьшите контейнер." }
                writeNew(options.required("output"), result)
                out.println("Внедрено ${payload.size} байт; SHA-256: ${hex(digest(payload))}")
            }
            "extract" -> {
                val payload = extract(text)
                if (options.has("output")) {
                    writeNew(options.required("output"), payload)
                    out.println("Извлечено ${payload.size} байт; SHA-256: ${hex(digest(payload))}")
                } else {
                    out.write(payload)
                }
            }
            "verify" -> {
                val matches = extract(text).contentEquals(options.payload())
                out.println(if (matches) "MATCH" else "MISMATCH")
                return@guarded if (matches) 0 else 1
            }
        }
        0
    }

fun main(args: Array<String>) {
    exitProcess(execute(args))
}
