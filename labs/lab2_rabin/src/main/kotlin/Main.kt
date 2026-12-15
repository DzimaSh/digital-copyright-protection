package lab2

import java.io.InputStream
import java.io.PrintStream
import java.math.BigInteger
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardOpenOption
import kotlin.system.exitProcess

/** Консольный интерфейс с отдельными потоками данных и пояснений. */
object Cli {
    private val flags = setOf("--stdin", "--numeric", "--explain")
    private val actions = setOf("encrypt", "decrypt", "keygen", "egcd", "pow")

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
            args.size == 2 && args[0] in actions && args[1] in setOf("--help", "-h") -> output.println(help)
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
        require(args.isNotEmpty() && args[0] in actions) { "Неизвестная команда. См. --help." }
        val common = setOf("--output", "--explain")
        val allowed = common + when (args[0]) {
            "encrypt" -> setOf("--n", "--b", "--key", "--numbers", "--text", "--input", "--stdin", "--numeric")
            "decrypt" -> setOf("--p", "--q", "--b", "--key", "--numbers", "--text", "--input", "--stdin", "--numeric")
            "keygen" -> setOf("--p", "--q", "--b", "--bits")
            "egcd" -> setOf("--a", "--b")
            else -> setOf("--a", "--e", "--n")
        }
        val options = linkedMapOf<String, String>()
        var i = 1
        while (i < args.size) {
            val name = args[i++]
            require(name in allowed && name !in options) { "Неизвестная, неприменимая или повторная опция $name." }
            options[name] = if (name in flags) "true" else {
                require(i < args.size && !args[i].startsWith("--")) { "Не указано значение $name." }
                args[i++]
            }
        }
        if (args[0] in setOf("encrypt", "decrypt")) {
            require(listOf("--numbers", "--text", "--input", "--stdin").count { it in options } == 1) {
                "Укажите ровно один источник: --numbers, --text, --input или --stdin."
            }
            require("--numeric" !in options || "--numbers" !in options) { "--numbers уже задаёт числовой режим; --numeric избыточна." }
            require("--key" !in options || setOf("--p", "--q", "--n", "--b").none { it in options }) {
                "--key нельзя сочетать с параметрами ключа вручную."
            }
        }
        return options
    }

    private fun required(options: Map<String, String>, name: String): String = options[name]
        ?: throw IllegalArgumentException("Укажите $name.")

    private fun number(options: Map<String, String>, name: String): BigInteger = decimal(required(options, name), name)

    private fun readLimited(input: InputStream, limit: Int): ByteArray {
        val data = input.readNBytes(limit + 1)
        require(data.size <= limit) { "Вход превышает лимит $limit байт." }
        return data
    }

    private fun readFile(path: String, limit: Int): String = Files.newInputStream(Path.of(path)).use { decodeUtf8(readLimited(it, limit)) }

    private fun loadKey(options: Map<String, String>): Map<String, String> {
        val name = options["--key"] ?: return options
        val lines = readFile(name, 16 * 1024).trimEnd('\r', '\n').replace("\r\n", "\n").split('\n')
        require(lines.firstOrNull() == "RABIN-KEY-1") { "Ожидается файл ключа RABIN-KEY-1." }
        val result = linkedMapOf<String, String>()
        for (line in lines.drop(1)) {
            val pair = line.split('=', limit = 2)
            require(pair.size == 2 && pair[0] in setOf("n", "b", "p", "q") && "--${pair[0]}" !in result) {
                "Неверное или повторное поле файла ключа."
            }
            result["--${pair[0]}"] = pair[1]
        }
        val public = PublicKey(number(result, "--n"), number(result, "--b"))
        require(("--p" in result) == ("--q" in result)) { "В закрытом ключе нужны оба множителя." }
        if ("--p" in result) {
            val private = PrivateKey(number(result, "--p"), number(result, "--q"), public.b)
            require(private.public == public) { "n не совпадает с p*q в файле ключа." }
        }
        return result
    }

    private fun writeResult(text: String, options: Map<String, String>, output: PrintStream) {
        options["--output"]?.let {
            Files.writeString(Path.of(it), text, Charsets.UTF_8, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE)
        } ?: output.print(text)
    }

    private fun execute(args: Array<String>, input: InputStream, output: PrintStream, error: PrintStream) {
        val options = parse(args)
        val steps = mutableListOf<String>()
        val explain = "--explain" in options
        val result = when (args[0]) {
            "egcd" -> {
                val result = extendedGcd(number(options, "--a"), number(options, "--b"), if (explain) steps else null)
                "gcd=${result.gcd}\nx=${result.x}\ny=${result.y}\n"
            }
            "pow" -> {
                val exponent = number(options, "--e")
                require(!explain || exponent.bitLength() <= 64) { "Для трассировки степени используйте показатель до 64 бит." }
                powMod(number(options, "--a"), exponent, number(options, "--n"), if (explain) steps else null).toString()
            }
            "keygen" -> {
                val explicit = listOf("--p", "--q", "--b").any { it in options }
                require(!explicit || "--bits" !in options) { "--bits нельзя сочетать с p, q, b." }
                val key = if (explicit) PrivateKey(number(options, "--p"), number(options, "--q"), number(options, "--b")) else {
                    val bits = options["--bits"]?.toIntOrNull() ?: if ("--bits" in options) {
                        throw IllegalArgumentException("--bits: требуется целое число.")
                    } else 512
                    Rabin.generate(bits)
                }
                if (explain) steps += "p и q простые, различны, равны 3 mod 4; n=p*q (${key.public.n.bitLength()} бит)."
                "RABIN-KEY-1\nn=${key.public.n}\nb=${key.b}\np=${key.p}\nq=${key.q}\n"
            }
            else -> {
                val values = loadKey(options)
                val private = if (args[0] == "decrypt") {
                    PrivateKey(number(values, "--p"), number(values, "--q"), number(values, "--b"))
                } else null
                val public = private?.public ?: PublicKey(number(values, "--n"), number(values, "--b"))
                val source = options["--numbers"] ?: options["--text"] ?: options["--input"]?.let { readFile(it, 64 * 1024 * 1024) }
                    ?: decodeUtf8(readLimited(input, 64 * 1024 * 1024))
                if ("--numbers" in options || "--numeric" in options) {
                    val parts = source.trim().split(Regex("[\\s,;]+"))
                    require(source.isNotBlank() && parts.size <= TextCodec.MAX_BLOCKS) {
                        "Нужен непустой список до ${TextCodec.MAX_BLOCKS} чисел."
                    }
                    require(!explain || parts.size <= 20 && public.n.bitLength() <= 256) {
                        "Для числовой трассировки используйте до 20 блоков и n до 256 бит."
                    }
                    parts.joinToString("\n") { part ->
                        val value = decimal(part, "Блок")
                        if (private == null) {
                            val cipher = Rabin.encrypt(value, public)
                            if (explain) steps += "m=$value -> c=m(m+b) mod n=$cipher"
                            cipher.toString()
                        } else {
                            val decrypted = Rabin.decrypt(value, private, explain)
                            steps += decrypted.steps
                            decrypted.messages.joinToString(" ")
                        }
                    }
                } else {
                    val transformed = if (private == null) {
                        TextCodec.encrypt(source, public, explain)
                    } else TextCodec.decrypt(source, private, explain)
                    steps += transformed.steps
                    transformed.text
                }
            }
        }
        if (steps.isNotEmpty()) error.println(steps.joinToString("\n"))
        writeResult(result, options, output)
    }

    val demoKey: PrivateKey get() = PrivateKey(
        BigInteger("170141183460469231731687303715884105727"),
        BigInteger("162259276829213363391578010288127"),
        BigInteger.valueOf(173),
    )

    fun demo(output: PrintStream) {
        output.println("ЛАБОРАТОРНАЯ №2 · ВАРИАНТ 3 · КРИПТОСИСТЕМА РАБИНА · KOTLIN")
        output.println("\n1. Пример пособия: p=11, q=19, n=209, b=173, m=17 ('Р', нумерация без Ё).")
        val key = PrivateKey(BigInteger.valueOf(11), BigInteger.valueOf(19), BigInteger.valueOf(173))
        val c = Rabin.encrypt(BigInteger.valueOf(17), key.public)
        output.println("c=17*(17+173) mod 209=$c")
        val decrypted = Rabin.decrypt(c, key, true)
        output.println(decrypted.steps.joinToString("\n"))
        output.println("Все кандидаты: ${decrypted.messages.joinToString(" ")}")
        check(BigInteger.valueOf(17) in decrypted.messages)
        output.println("Исходное m содержится в решениях: OK")
        output.println("\n2. Особые случаи (b=0):")
        val plain = PrivateKey(key.p, key.q, ZERO)
        for (m in listOf(0, 11, 17)) {
            val cipher = Rabin.encrypt(BigInteger.valueOf(m.toLong()), plain.public)
            output.println("m=$m; c=$cipher; кандидаты=${Rabin.decrypt(cipher, plain).messages}")
        }
        output.println("\n3. Текст UTF-8 с проверяемой избыточностью:")
        val textKey = demoKey
        val text = "Это лабораторная работа по КиОКИ\nВариант 3. Ёж и символы: 123!"
        output.println("Демонстрационный ключ известен: p=${textKey.p}; q=${textKey.q}; b=${textKey.b}")
        output.println("n=${textKey.public.n}; размер кадра=${TextCodec.frameSize(textKey.public)} байт")
        val encrypted = TextCodec.encrypt(text, textKey.public, true)
        output.println(encrypted.steps.joinToString("\n"))
        output.println("Контейнер:\n${encrypted.text}")
        val restored = TextCodec.decrypt(encrypted.text, textKey, true)
        output.println(restored.steps.joinToString("\n"))
        output.println("Восстановлено:\n${restored.text}")
        check(restored.text == text)
        output.println("Проверка D(E(M)) = M (UTF-8 побайтно): OK")
    }

    private fun interactive(input: InputStream, output: PrintStream) {
        val reader = input.bufferedReader(Charsets.UTF_8)
        fun ask(prompt: String): String? {
            output.print(prompt)
            output.flush()
            return reader.readLine()
        }
        output.println("Лабораторная №2 — вариант 3 — криптосистема Рабина")
        while (true) {
            output.println(
                "\n1. Демонстрация\n2. Зашифровать числа\n3. Расшифровать числа\n4. Зашифровать текст" +
                    "\n5. Расшифровать контейнер из файла\n6. Создать ключ\n7. Расширенный Евклид\n8. Быстрая степень\n0. Выход",
            )
            val choice = ask("Выбор: ") ?: return
            if (choice == "0") return
            if (choice == "1") { demo(output); continue }
            try {
                val args = mutableListOf<String>()
                fun field(option: String, prompt: String): Boolean {
                    val answer = ask(prompt) ?: return false
                    args += listOf(option, answer)
                    return true
                }
                when (choice) {
                    "2", "3", "4", "5" -> {
                        val decrypt = choice in setOf("3", "5")
                        args += if (decrypt) "decrypt" else "encrypt"
                        val keyFile = ask("Файл ключа (Enter — параметры вручную): ") ?: return
                        if (keyFile.isNotBlank()) args += listOf("--key", keyFile) else {
                            if (decrypt) {
                                if (!field("--p", "p: ") || !field("--q", "q: ")) return
                            } else if (!field("--n", "n: ")) return
                            if (!field("--b", "b: ")) return
                        }
                        val sourceOption = when (choice) {
                            "2", "3" -> "--numbers"
                            "4" -> "--text"
                            else -> "--input"
                        }
                        val prompt = if (choice == "5") "Данные (путь к контейнеру): " else "Данные: "
                        if (!field(sourceOption, prompt)) return
                        val target = ask("Выходной файл (Enter — экран): ") ?: return
                        if (target.isNotBlank()) args += listOf("--output", target)
                        if (choice in setOf("2", "3")) {
                            val explain = ask("Показать шаги (д/y; Enter — без шагов): ") ?: return
                            if (explain.lowercase() in setOf("д", "да", "y", "yes")) args += "--explain"
                        }
                    }
                    "6" -> {
                        args += "keygen"
                        if (!field("--bits", "Размер n в битах (192..4096, например 512): ")) return
                        val target = ask("Файл закрытого ключа (Enter — экран): ") ?: return
                        if (target.isNotBlank()) args += listOf("--output", target)
                    }
                    "7", "8" -> {
                        args += if (choice == "7") "egcd" else "pow"
                        if (!field("--a", "a: ")) return
                        if (choice == "7") { if (!field("--b", "b: ")) return } else {
                            if (!field("--e", "Показатель e: ") || !field("--n", "Модуль n: ")) return
                        }
                        args += "--explain"
                    }
                    else -> throw IllegalArgumentException("Введите число от 0 до 8.")
                }
                val code = run(args.toTypedArray(), input, output, output)
                output.println(if (code == 0) "\nГотово." else "Исправьте параметры и повторите.")
            } catch (exception: IllegalArgumentException) { output.println("Ошибка: ${exception.message}") }
        }
    }

    private val help = """
        Лабораторная №2, вариант 3: криптосистема Рабина (Kotlin/JVM)
        ./run.sh                    Интерактивное меню
        ./run.sh demo               Пособие, все корни, особые случаи, текст UTF-8
        ./run.sh keygen [--bits 512] [--output key.txt]
        ./run.sh keygen --p 11 --q 19 --b 173
        ./run.sh encrypt --n 209 --b 173 --numbers '17' [--explain]
        ./run.sh decrypt --p 11 --q 19 --b 173 --numbers '95' [--explain]
        ./run.sh encrypt --key key.txt --text 'Текст' [--output cipher.txt]
        ./run.sh decrypt --key key.txt --input cipher.txt [--output restored.txt]
        ./run.sh egcd --a 11 --b 19 [--explain]
        ./run.sh pow --a 4 --e 5 --n 19 [--explain]

        Источник (ровно один): --numbers '1 2' | --text 'Текст' | --input файл | --stdin
        --numeric: числовой режим для --text/--input/--stdin; --numbers задаёт его сам.
        Ключ encrypt: --n N --b B; decrypt: --p P --q Q --b B; либо --key файл.
        --explain: шаги в stderr; числовой режим до 20 блоков и n до 256 бит.
        Числа: десятичные; разделители — пробелы, запятые, точки с запятой.
        Вывод decrypt чисел: отдельная строка ВСЕХ кандидатов для каждого c.
        Файлы UTF-8, результат без добавленного перевода строки (контейнер имеет LF).
        Выходной файл должен быть новым. Код 0 — успех, 2 — ошибка.
        Текст: до 1 МиБ UTF-8 и 50 000 блоков; n от 177 бит, трассировка до 20 блоков.
        Учебная детерминированная схема; контроль кадра не удостоверяет отправителя.
    """.trimIndent()
}

fun main(args: Array<String>) { exitProcess(Cli.run(args)) }
