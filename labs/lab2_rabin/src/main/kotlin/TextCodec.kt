package lab2

import java.io.ByteArrayOutputStream
import java.math.BigInteger
import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction
import java.security.MessageDigest

/** Строгое декодирование не заменяет повреждённые байты символом U+FFFD. */
fun decodeUtf8(bytes: ByteArray): String = Charsets.UTF_8.newDecoder()
    .onMalformedInput(CodingErrorAction.REPORT)
    .onUnmappableCharacter(CodingErrorAction.REPORT)
    .decode(ByteBuffer.wrap(bytes)).toString()

data class TextResult(val text: String, val steps: List<String>)

/** Учебная избыточность для выбора корня; хеш не является MAC или электронной подписью. */
object TextCodec {
    const val HEADER = "RABIN-TEXT-1"
    const val OVERHEAD = 21
    const val MAX_BYTES = 1024 * 1024
    const val MAX_BLOCKS = 50_000

    fun frameSize(key: PublicKey): Int {
        val size = (key.n.bitLength() - 1) / 8
        require(size > OVERHEAD) { "Для текста n должно иметь не менее 177 бит. Малые ключи используйте с --numbers." }
        return size
    }

    private fun digest(data: ByteArray): ByteArray = MessageDigest.getInstance("SHA-256").digest(data).copyOf(8)

    fun encodeFrame(payload: ByteArray, index: Int, count: Int, size: Int): ByteArray {
        require(size in (OVERHEAD + 1)..511 && payload.size <= size - OVERHEAD)
        require(count in 1..MAX_BLOCKS && index in 0 until count)
        val frame = ByteArray(size)
        ByteBuffer.wrap(frame).put(0x52.toByte()).put(0x42.toByte()).put(1.toByte())
            .putInt(index).putInt(count).putShort(payload.size.toShort()).put(payload)
        digest(frame.copyOf(size - 8)).copyInto(frame, size - 8)
        return frame
    }

    private fun payload(candidate: BigInteger, index: Int, count: Int, size: Int): ByteArray? {
        val raw = candidate.toByteArray()
        val unsigned = if (raw.size > 1 && raw[0] == 0.toByte()) raw.copyOfRange(1, raw.size) else raw
        if (unsigned.size > size) return null
        val frame = ByteArray(size)
        unsigned.copyInto(frame, size - unsigned.size)
        if (frame[0] != 0x52.toByte() || frame[1] != 0x42.toByte() || frame[2] != 1.toByte()) return null
        val buffer = ByteBuffer.wrap(frame)
        buffer.position(3)
        if (buffer.int != index || buffer.int != count) return null
        val length = buffer.short.toInt() and 0xffff
        val capacity = size - OVERHEAD
        if (length > capacity || (index < count - 1 && length != capacity)) return null
        if (length == 0 && (count != 1 || index != 0)) return null
        if ((13 + length until size - 8).any { frame[it] != 0.toByte() }) return null
        if (!MessageDigest.isEqual(digest(frame.copyOf(size - 8)), frame.copyOfRange(size - 8, size))) return null
        return frame.copyOfRange(13, 13 + length)
    }

    fun encrypt(text: String, key: PublicKey, explain: Boolean = false): TextResult {
        val data = text.toByteArray(Charsets.UTF_8)
        require(data.size <= MAX_BYTES) { "Текст не должен превышать 1 МиБ UTF-8." }
        val size = frameSize(key)
        val capacity = size - OVERHEAD
        val count = maxOf(1, (data.size + capacity - 1) / capacity)
        require(count <= MAX_BLOCKS) { "Не более $MAX_BLOCKS блоков; увеличьте модуль или сократите текст." }
        require(!explain || count <= 20) { "Для --explain используйте до 20 блоков." }
        val steps = mutableListOf<String>()
        val blocks = (0 until count).map { index ->
            val chunk = data.copyOfRange(index * capacity, minOf(data.size, (index + 1) * capacity))
            val m = BigInteger(1, encodeFrame(chunk, index, count, size))
            val c = Rabin.encrypt(m, key)
            if (explain) steps += "Блок ${index + 1}/$count: UTF-8 байтов=${chunk.size}; m=$m; c=$c"
            c
        }
        val packet = "$HEADER\nn=${key.n}\nb=${key.b}\nblocks=$count\n${blocks.joinToString("\n")}\n"
        return TextResult(packet, steps)
    }

    fun decrypt(packet: String, key: PrivateKey, explain: Boolean = false): TextResult {
        val size = frameSize(key.public)
        var lines = packet.replace("\r\n", "\n").split('\n')
        if (lines.lastOrNull() == "") lines = lines.dropLast(1)
        require(lines.size >= 5 && lines[0] == HEADER) { "Ожидается текстовый контейнер $HEADER." }
        require(lines[1] == "n=${key.public.n}" && lines[2] == "b=${key.b}") { "Открытые параметры контейнера не совпадают с ключом." }
        require(lines[3].startsWith("blocks=")) { "Отсутствует число блоков." }
        val count = lines[3].removePrefix("blocks=").toIntOrNull()
            ?: throw IllegalArgumentException("Неверное число блоков.")
        require(count in 1..MAX_BLOCKS && lines.size == count + 4) { "Число блоков не совпадает с контейнером или превышает лимит." }
        require(!explain || count <= 20) { "Для --explain используйте до 20 блоков." }
        val bytes = ByteArrayOutputStream()
        val steps = mutableListOf<String>()
        for (index in 0 until count) {
            val c = decimal(lines[index + 4], "Блок ${index + 1}")
            val result = Rabin.decrypt(c, key)
            val matches = result.messages.mapNotNull { candidate -> payload(candidate, index, count, size)?.let { candidate to it } }
            require(matches.size == 1) {
                "Блок ${index + 1}: найдено ${matches.size} корректных корней; " +
                    "данные повреждены, ключ неверен или кодирование неоднозначно."
            }
            val (message, chunk) = matches.single()
            bytes.write(chunk)
            require(bytes.size() <= MAX_BYTES) { "Восстановленный текст превышает 1 МиБ." }
            if (explain) {
                steps += "Блок ${index + 1}/$count: кандидатов=${result.messages.size}; выбран m=$message; " +
                    "проверка структуры и SHA-256/64: OK"
            }
        }
        return TextResult(decodeUtf8(bytes.toByteArray()), steps)
    }
}

/** Ограниченное чтение десятичных чисел защищает CLI от непреднамеренно огромных аргументов. */
fun decimal(text: String, name: String): BigInteger {
    require(text.length <= 1235 && text.matches(Regex("[+-]?[0-9]+"))) { "$name: требуется десятичное целое до 4096 бит." }
    val number = BigInteger(text)
    require(number.abs().bitLength() <= 4096) { "$name: число длиннее 4096 бит." }
    return number
}
