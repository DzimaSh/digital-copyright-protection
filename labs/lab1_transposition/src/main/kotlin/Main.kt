package lab1

import java.io.InputStream
import java.io.PrintStream
import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardOpenOption
import kotlin.system.exitProcess

private const val SAMPLE = "Это лабораторная работа по КиОКИ"
private val methods = setOf("rail", "columnar", "double", "grille")
private val flags = setOf("--stdin", "--normalize", "--explain")

/** CLI пригоден и для терминала, и для конвейеров: данные идут в stdout, шаги — в stderr. */
object Cli {
    fun run(
        args: Array<String>,
        input: InputStream = System.`in`,
        output: PrintStream = System.out,
        error: PrintStream = System.err,
    ): Int = try {
        when {
            args.isEmpty() || args.contentEquals(arrayOf("interactive")) -> interactive(input, output)
            args.contentEquals(arrayOf("demo")) -> demo(output)
            args.contentEquals(arrayOf("--help")) || args.contentEquals(arrayOf("-h")) -> output.println(help)
            args.size == 3 &&
                args[0] in setOf("encrypt", "decrypt") &&
                args[1] in methods &&
                args[2] in setOf("--help", "-h") -> output.println(help)
            else -> execute(args, input, output, error)
        }
        0
    } catch (exception: IllegalArgumentException) {
        error.println("Ошибка: ${exception.message}")
        2
    } catch (exception: java.io.IOException) {
        error.println("Ошибка ввода/вывода: ${exception.message}")
        2
    }

    private fun parse(args: Array<String>): Map<String, String> {
        require(args.size >= 2 && args[0] in setOf("encrypt", "decrypt") && args[1] in methods) {
            "Ожидается encrypt/decrypt и rail/columnar/double/grille. См. --help."
        }
        val allowed = mutableSetOf("--text", "--input", "--stdin", "--output", "--explain")
        if (args[0] == "encrypt") allowed += "--normalize"
        allowed += when (args[1]) {
            "rail" -> setOf("--rails")
            "columnar" -> setOf("--key")
            "double" -> setOf("--key", "--key2")
            else -> setOf("--size", "--holes", "--pad") + if (args[0] == "decrypt") setOf("--length") else emptySet()
        }
        val options = mutableMapOf<String, String>()
        var index = 2
        while (index < args.size) {
            val name = args[index++]
            require(name in allowed) { "Неизвестная или неприменимая опция: $name." }
            require(name !in options) { "Опция $name указана повторно." }
            options[name] = if (name in flags) {
                "true"
            } else {
                require(index < args.size) { "Не указано значение $name." }
                args[index++]
            }
        }
        require(listOf("--text", "--input", "--stdin").count { it in options } == 1) {
            "Укажите ровно один источник: --text, --input или --stdin."
        }
        return options
    }

    private fun number(options: Map<String, String>, name: String, default: Int? = null): Int =
        options[name]?.let { it.toIntOrNull() ?: throw IllegalArgumentException("$name: требуется целое число.") }
            ?: default ?: throw IllegalArgumentException("Укажите $name.")

    private fun required(options: Map<String, String>, name: String): String =
        options[name] ?: throw IllegalArgumentException("Укажите $name.")

    private fun transform(action: String, method: String, text: String, options: Map<String, String>): CipherResult {
        val decrypt = action == "decrypt"
        val explain = "--explain" in options
        if (explain) {
            require(symbols(text).size <= 200) { "Для --explain используйте до 200 символов текста." }
            require(listOf("--key", "--key2").all { (options[it]?.length ?: 0) <= 40 }) { "Для --explain ключ не длиннее 40 букв." }
        }
        return when (method) {
            "rail" -> Ciphers.rail(text, number(options, "--rails"), decrypt, explain)
            "columnar" -> Ciphers.columnar(text, required(options, "--key"), decrypt, explain)
            "double" -> Ciphers.doubleColumnar(text, required(options, "--key"), required(options, "--key2"), decrypt, explain)
            else -> {
                val size = number(options, "--size", 4)
                require(!explain || size <= 16) { "Для --explain решетка не больше 16×16." }
                val holes = options["--holes"]?.split(";")?.map { pair ->
                    val coordinates = pair.split(",").map { it.trim().toIntOrNull() }
                    require(coordinates.size == 2 && coordinates.all { it != null && it > 0 }) {
                        "Формат --holes: 1,1;2,4;3,3;4,2 (координаты с 1)."
                    }
                    Cell(coordinates[0]!! - 1, coordinates[1]!! - 1)
                } ?: run {
                    require(size == 4) { "Для размера, отличного от 4, укажите --holes." }
                    Ciphers.defaultHoles
                }
                Ciphers.grille(
                    text,
                    size,
                    holes,
                    decrypt,
                    options["--pad"] ?: "Х",
                    if ("--length" in options) number(options, "--length") else null,
                    explain,
                )
            }
        }
    }

    private fun execute(args: Array<String>, input: InputStream, output: PrintStream, error: PrintStream) {
        val options = parse(args)
        val text = options["--text"] ?: run {
            val bytes = options["--input"]?.let { Files.readAllBytes(Path.of(it)) } ?: input.readBytes()
            Charsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(bytes)).toString()
        }
        val prepared = if ("--normalize" in options) normalize(text) else text
        val result = transform(args[0], args[1], prepared, options)
        if (result.steps.isNotEmpty()) error.println(result.steps.joinToString("\n\n"))
        options["--output"]?.let {
            Files.writeString(Path.of(it), result.text, Charsets.UTF_8, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE)
        } ?: output.print(result.text)
    }

    fun demo(output: PrintStream) {
        output.println("ЛАБОРАТОРНАЯ №1 · ШИФРЫ ПЕРЕСТАНОВКИ · KOTLIN")
        output.println("Примеры пособия: убраны пробелы, буквы переведены в верхний регистр.")
        val text = normalize(SAMPLE)
        val cases: List<Triple<String, String, (String, Boolean) -> CipherResult>> = listOf(
            Triple("ЖЕЛЕЗНОДОРОЖНАЯ ИЗГОРОДЬ", text) { t, d -> Ciphers.rail(t, 4, d, true) },
            Triple("СТОЛБЦОВЫЙ МЕТОД", text) { t, d -> Ciphers.columnar(t, "КРИПТОГРАФИЯ", d, true) },
            Triple("ДВОЙНОЙ СТОЛБЦОВЫЙ МЕТОД", text) { t, d -> Ciphers.doubleColumnar(t, "КРИПТОГРАФИЯ", "ШИФРОВАНИЕ", d, true) },
            Triple("ПОВОРАЧИВАЮЩАЯСЯ РЕШЕТКА", "ШИФРОТЕКСТ") { t, d ->
                Ciphers.grille(t, decrypt = d, length = if (d) 10 else null, explain = true)
            },
        )
        for ((title, source, cipher) in cases) {
            output.println("\n${"=".repeat(64)}\n$title\nОткрытый текст: $source\n\nШИФРОВАНИЕ")
            val encrypted = cipher(source, false)
            output.println(encrypted.steps.joinToString("\n\n"))
            output.println("\nШифротекст: ${encrypted.text}")
            output.println(
                "Группы по 5 (только для показа): ${symbols(encrypted.text).chunked(5).joinToString(" ") {
                    it.joinToString("")
                }}",
            )
            val decrypted = cipher(encrypted.text, true)
            output.println("\nДЕШИФРОВАНИЕ\n${decrypted.steps.joinToString("\n\n")}")
            output.println("\nВосстановлено: ${decrypted.text}")
            check(decrypted.text == source) { "Ошибка обратного преобразования." }
            output.println("Проверка D(E(M)) = M: OK")
        }
        output.println("\nРис. 1.3 пособия с дополнением АБВГДЕ: " + Ciphers.grille("ШИФРОТЕКСТАБВГДЕ").text)
    }

    private fun interactive(input: InputStream, output: PrintStream) {
        val reader = input.bufferedReader(Charsets.UTF_8)
        fun ask(prompt: String): String? {
            output.print(prompt)
            output.flush()
            return reader.readLine()
        }
        output.println("Лабораторная №1 — шифры перестановки на Kotlin")
        while (true) {
            output.println("\n1. Демонстрация всех методов\n2. Зашифровать\n3. Расшифровать\n0. Выход")
            val choice = ask("Выбор: ") ?: return
            if (choice == "0") return
            if (choice == "1") {
                demo(output)
                continue
            }
            try {
                require(choice in setOf("2", "3")) { "Введите 0, 1, 2 или 3." }
                val method = ask("Метод: rail / columnar / double / grille: ") ?: return
                require(method in methods) { "Неизвестный метод." }
                val options = mutableMapOf("--explain" to "true")
                when (method) {
                    "rail" -> options["--rails"] = ask("Высота изгороди: ") ?: return
                    "columnar", "double" -> {
                        options["--key"] = ask("Ключевое слово: ") ?: return
                        if (method == "double") options["--key2"] = ask("Второй ключ: ") ?: return
                    }
                    "grille" -> {
                        output.println("Решетка 4×4: 1,1;2,4;3,3;4,2. Дополнение — кириллическая Х.")
                        if (choice == "3") {
                            val length = ask("Исходная длина (Enter — сохранить дополнение): ") ?: return
                            if (length.isNotEmpty()) options["--length"] = length
                        }
                    }
                }
                val text = ask("Текст (регистр и пробелы сохраняются): ") ?: return
                val result = transform(if (choice == "2") "encrypt" else "decrypt", method, text, options)
                output.println(result.steps.joinToString("\n\n"))
                output.println("\nРезультат: ${visible(result.text)}")
                if (method == "grille" && choice == "2") output.println("Исходная длина: ${symbols(text).size}.")
            } catch (exception: IllegalArgumentException) {
                output.println("Ошибка: ${exception.message}")
            }
        }
    }

    private val help = """
        Лабораторная №1: шифры перестановки (Kotlin/JVM)
        ./run.sh                         Интерактивное меню
        ./run.sh demo                    Все примеры с таблицами и расшифрованием
        ./run.sh encrypt|decrypt МЕТОД ОПЦИИ

        Методы и ключи:
          rail      --rails 4
          columnar  --key КРИПТОГРАФИЯ
          double    --key КРИПТОГРАФИЯ --key2 ШИФРОВАНИЕ
          grille    [--size 4] [--holes '1,1;2,4;3,3;4,2'] [--pad Х]
                    При decrypt: [--length 10] — длина до дополнения
        Ввод (ровно один): --text 'Текст' | --input файл | --stdin
        Вывод: [--output новый-файл] (по умолчанию stdout, без завершающего перевода строки)
        --explain    Шаги в stderr: до 200 символов, ключ до 40 букв, решетка до 16×16
        --normalize  Только encrypt: верхний регистр и удаление пробелов, как в пособии
        --help       Эта справка

        По умолчанию оформление сохраняется. Тексты и файлы — UTF-8.
        Для решетки без --length дополнение сохраняется. Длина измеряется в Unicode code points.
        Учебные методы не обеспечивают современную криптографическую защиту.
    """.trimIndent()
}

fun main(args: Array<String>) {
    exitProcess(Cli.run(args))
}
