package lab4.common

import java.io.PrintStream
import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardOpenOption
import java.security.MessageDigest

const val MAX_BYTES = 16 * 1024 * 1024
const val FRAME_HEADER = 44

/** All payload bytes, including trailing newlines and NUL, are preserved. */
fun digest(data: ByteArray): ByteArray = MessageDigest.getInstance("SHA-256").digest(data)

fun hex(data: ByteArray): String = data.joinToString("") { "%02x".format(it.toInt() and 255) }

fun utf8(data: ByteArray): String =
    Charsets.UTF_8
        .newDecoder()
        .onMalformedInput(CodingErrorAction.REPORT)
        .onUnmappableCharacter(CodingErrorAction.REPORT)
        .decode(ByteBuffer.wrap(data))
        .toString()

fun readFile(name: String): ByteArray {
    val path = Path.of(name)
    Files.newInputStream(path).use { input ->
        val bytes = input.readNBytes(MAX_BYTES + 1)
        require(bytes.size <= MAX_BYTES) { "Файл ограничен 16 МиБ: $name" }
        return bytes
    }
}

/** CREATE_NEW prevents overwriting an input file, including through a symbolic link. */
fun writeNew(
    name: String,
    bytes: ByteArray,
) {
    Files.write(Path.of(name), bytes, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE)
}

fun makeHeader(
    magic: String,
    payload: ByteArray,
): ByteArray {
    require(magic.length == 8 && payload.size <= MAX_BYTES)
    return ByteBuffer
        .allocate(FRAME_HEADER)
        .put(magic.toByteArray(Charsets.US_ASCII))
        .putInt(payload.size)
        .put(digest(payload))
        .array()
}

fun headerLength(
    header: ByteArray,
    magic: String,
    capacity: Long,
): Int {
    require(header.size >= FRAME_HEADER) { "Недостаточно данных для заголовка." }
    require(header.copyOfRange(0, 8).contentEquals(magic.toByteArray(Charsets.US_ASCII))) {
        "Водяной знак не найден или параметры извлечения неверны."
    }
    val length = ByteBuffer.wrap(header, 8, 4).int
    require(length in 0..MAX_BYTES && length.toLong() <= capacity) { "Повреждена длина водяного знака." }
    return length
}

fun checkDigest(
    header: ByteArray,
    data: ByteArray,
): ByteArray {
    require(MessageDigest.isEqual(header.copyOfRange(12, 44), digest(data))) {
        "Контрольная сумма не совпала: водяной знак повреждён."
    }
    return data
}

fun bit(
    data: ByteArray,
    index: Int,
): Int = (data[index / 8].toInt() ushr (7 - index % 8)) and 1

fun putBit(
    data: ByteArray,
    index: Int,
    value: Int,
) {
    if (value != 0) data[index / 8] = (data[index / 8].toInt() or (1 shl (7 - index % 8))).toByte()
}

class Options(
    args: List<String>,
    allowed: Set<String>,
) {
    private val values = linkedMapOf<String, String>()

    init {
        require(args.size % 2 == 0) { "Каждому параметру --имя нужно значение." }
        for (i in args.indices step 2) {
            val key = args[i].removePrefix("--")
            require(args[i].startsWith("--") && key in allowed) { "Неизвестный параметр: ${args[i]}" }
            require(key !in values) { "Повторный параметр --$key." }
            values[key] = args[i + 1]
        }
    }

    fun required(key: String): String = values[key] ?: error("Не указан --$key.")

    fun optional(
        key: String,
        default: String,
    ): String = values[key] ?: default

    fun has(key: String): Boolean = key in values

    fun payload(): ByteArray {
        require(has("text") xor has("message")) { "Укажите ровно один источник: --text или --message." }
        return if (has("message")) {
            readFile(required("message"))
        } else {
            required("text").toByteArray(Charsets.UTF_8).also {
                require(it.size <= MAX_BYTES) { "Сообщение ограничено 16 МиБ." }
            }
        }
    }
}

/** The menu delegates to the same validated commands as the CLI. */
fun menu(
    title: String,
    image: Boolean,
    execute: (Array<String>) -> Int,
) {
    fun ask(prompt: String): String {
        print("$prompt: ")
        return readlnOrNull() ?: throw IllegalStateException("Ввод завершён.")
    }
    println(title)
    while (true) {
        println("1 — ёмкость; 2 — внедрить; 3 — извлечь; 4 — проверить автора; 5 — демо; 0 — выход")
        val choice = readlnOrNull()?.trim() ?: return
        try {
            val args = mutableListOf<String>()
            when (choice) {
                "0" -> return
                "5" -> args += "demo"
                "1", "2", "3", "4" -> {
                    args +=
                        when (choice) {
                            "1" -> "capacity"
                            "2" -> "embed"
                            "3" -> "extract"
                            else -> "verify"
                        }
                    args += listOf("--input", ask("Путь контейнера"))
                    if (image) {
                        args += listOf("--threshold", ask("Порог 0 < α ≤ 0.5 [0.3]").ifBlank { "0.3" })
                        args += listOf("--planes", ask("Количество младших CGC-плоскостей [4]").ifBlank { "4" })
                    }
                    if (choice in setOf("2", "4")) args += listOf("--text", ask("Текст водяного знака"))
                    if (choice in setOf("2", "3")) args += listOf("--output", ask("Новый выходной файл"))
                }
                else -> {
                    println("Выберите номер пункта.")
                    continue
                }
            }
            execute(args.toTypedArray())
        } catch (e: Exception) {
            System.err.println("Ошибка: ${e.message ?: e.javaClass.simpleName}")
        }
    }
}

fun guarded(
    error: PrintStream = System.err,
    block: () -> Int,
): Int =
    try {
        block()
    } catch (e: Exception) {
        error.println("Ошибка: ${e.message ?: e.javaClass.simpleName}")
        2
    }
