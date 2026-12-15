package lab3

import java.io.InputStream
import java.io.PrintStream
import java.math.BigInteger
import java.nio.file.Path
import kotlin.system.exitProcess

private val allowed = mapOf(
    "keygen" to setOf("p", "q", "e", "bits", "public-out", "private-out", "explain"),
    "hash" to setOf("n", "h0", "encoding", "text", "input", "stdin", "explain"),
    "sign" to setOf("p", "q", "e", "private", "h0", "encoding", "text", "input", "stdin", "output", "explain"),
    "verify" to setOf("n", "e", "public", "h0", "encoding", "text", "input", "stdin", "signature", "signature-file", "explain"),
)

private class Options(args: List<String>, command: String) {
    val values = linkedMapOf<String, String>()

    init {
        var index = 0
        while (index < args.size) {
            val option = args[index++]
            require(option.startsWith("--") && option.drop(2) in allowed.getValue(command)) { "Неизвестный параметр: $option." }
            val name = option.drop(2)
            require(name !in values) { "Параметр --$name указан дважды." }
            if (name in setOf("stdin", "explain")) {
                values[name] = "true"
            } else {
                require(index < args.size && !args[index].startsWith("--")) { "После --$name нужно значение." }
                values[name] = args[index++]
            }
        }
    }

    operator fun contains(name: String): Boolean = name in values
    operator fun get(name: String): String = values[name] ?: throw IllegalArgumentException("Не указан --$name.")
    fun number(name: String): BigInteger = decimal(get(name), name)
    fun params(): HashParameters = HashParameters(
        Encoding.parse(values["encoding"] ?: "alphabet"),
        decimal(values["h0"] ?: "100", "H0"),
    )

    fun data(input: InputStream): ByteArray {
        require(listOf("text", "input", "stdin").count { it in this } == 1) {
            "Укажите ровно один источник: --text, --input или --stdin."
        }
        return when {
            "text" in this -> get("text").toByteArray(Charsets.UTF_8).also {
                require(it.size <= MAX_INPUT) { "Вход ограничен 16 МиБ." }
            }
            "input" in this -> readFile(get("input"))
            else -> readLimited(input)
        }
    }

    fun privateKey(trace: MutableList<String>?): KeyPair {
        if ("private" in this) {
            require(listOf("p", "q", "e").none { it in this }) { "--private нельзя сочетать с p, q, e." }
            return readPrivate(get("private"))
        }
        if (trace != null) {
            require((number("p") * number("q")).bitLength() <= 256) {
                "Трассировка ключей ограничена 256 битами."
            }
        }
        return KeyPair.create(number("p"), number("q"), number("e"), trace)
    }

    fun publicKey(): PublicKey {
        if ("public" in this) {
            require("n" !in this && "e" !in this) { "--public нельзя сочетать с n, e." }
            return readPublic(get("public"))
        }
        return PublicKey(number("n"), number("e"))
    }
}

val HELP = """
Лабораторная №3, вариант 1 — электронная цифровая подпись RSA

./run.sh                         интерактивное меню
./run.sh demo                    пример БГУИР и проверки подмены
./run.sh keygen --p 17 --q 19 --e 43 [--explain]
./run.sh keygen --bits 1024 --public-out public.key --private-out private.key
./run.sh hash --n 323 --text БГУИР [--h0 100] [--encoding alphabet|bytes]
./run.sh sign --p 17 --q 19 --e 43 --text БГУИР [--output message.sig]
./run.sh sign --private private.key --input message.bin --encoding bytes --output message.sig
./run.sh verify --n 323 --e 43 --text БГУИР --signature 206
./run.sh verify --public public.key --input message.bin --signature-file message.sig

Вместо --text: --input ПУТЬ или --stdin (ровно один источник).
--explain: шаги в stderr; до 128 блоков и n до 256 бит.
По умолчанию alphabet: А=1, Б=2, ..., Ё=7, ..., Я=33; H0=100.
Регистр, пробелы, BOM и переводы строк не удаляются; для них выберите bytes.
bytes: исходные байты 0..255; --text кодируется UTF-8. Вход до 16 МиБ.
Проверка по файлу подписи использует записанные encoding/H0; переопределение запрещено.
Открытый ключ всегда задаётся независимо от подписи. Экспорт не перезаписывает файлы.
stdout: число для hash/sign; VALID/INVALID для verify. Код 0/1/2: успех/отказ подписи/ошибка.
Это учебная схема с хешем (3.2) и без RSA-PSS. Для реальной защиты она непригодна.
""".trimIndent()

/** Точка входа без завершения JVM позволяет выполнять настоящие интеграционные проверки CLI. */
fun execute(args: Array<String>, input: InputStream, out: PrintStream, err: PrintStream): Int {
    try {
        if (args.isEmpty()) return menu(input, out, err)
        val command = args.first()
        if (command in setOf("--help", "help")) {
            require(args.size == 1) { "После справки не нужны параметры." }
            out.println(HELP)
            return 0
        }
        if (command == "demo") {
            require(args.size == 1) { "demo не принимает параметры." }
            demo(out)
            return 0
        }
        require(command in allowed) { "Неизвестная команда: $command. Используйте --help." }
        val options = Options(args.drop(1), command)
        val trace = if ("explain" in options) mutableListOf<String>() else null
        when (command) {
            "keygen" -> {
                val key = if ("bits" in options) {
                    require(listOf("p", "q", "e", "explain").none { it in options }) {
                        "--bits нельзя сочетать с p, q, e или --explain."
                    }
                    KeyPair.generate(options.number("bits").intValueExact())
                } else {
                    options.privateKey(trace)
                }
                require(("public-out" in options) == ("private-out" in options)) {
                    "Для экспорта нужны оба пути --public-out и --private-out."
                }
                if ("public-out" in options) {
                    exportKeys(key, options["public-out"], options["private-out"])
                    out.println("Ключи сохранены: ${options["public-out"]}, ${options["private-out"]}")
                } else {
                    out.println("p=${key.p}\nq=${key.q}\nn=${key.publicKey.n}\nphi=${key.phi}\ne=${key.publicKey.e}\nd=${key.d}")
                }
            }
            "hash" -> out.print(hash(options.data(input), options.number("n"), options.params(), trace))
            "sign" -> {
                val key = options.privateKey(trace)
                val parameters = options.params()
                val signed = sign(options.data(input), key, parameters, trace)
                if ("output" in options) {
                    writeNew(Path.of(options["output"]), signatureText(SignatureFile(key.publicKey, parameters, signed.signature)))
                }
                out.print(signed.signature)
            }
            "verify" -> {
                val key = options.publicKey()
                require(("signature" in options) != ("signature-file" in options)) {
                    "Нужен ровно один параметр: --signature или --signature-file."
                }
                val file = if ("signature-file" in options) readSignature(options["signature-file"]) else null
                if (file != null) {
                    require("h0" !in options && "encoding" !in options) {
                        "С --signature-file параметры H0 и encoding берутся только из файла."
                    }
                }
                val data = options.data(input)
                if (file != null && file.key != key) {
                    out.print("INVALID")
                    err.println("Открытый ключ не совпадает с ключом, указанным в подписи.")
                    return 1
                }
                val result = verify(data, file?.signature ?: options.number("signature"), key, file?.parameters ?: options.params(), trace)
                trace?.forEach(err::println)
                out.print(if (result.valid) "VALID" else "INVALID")
                return if (result.valid) 0 else 1
            }
        }
        trace?.forEach(err::println)
        return 0
    } catch (error: Exception) {
        err.println("Ошибка: ${error.message ?: error.javaClass.simpleName}")
        return 2
    }
}

fun main(args: Array<String>) {
    exitProcess(execute(args, System.`in`, System.out, System.err))
}
