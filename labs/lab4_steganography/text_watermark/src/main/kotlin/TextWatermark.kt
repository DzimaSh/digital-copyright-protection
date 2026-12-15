package lab4.text

import lab4.common.FRAME_HEADER
import lab4.common.bit
import lab4.common.checkDigest
import lab4.common.headerLength
import lab4.common.makeHeader
import lab4.common.putBit

const val TEXT_MAGIC = "STXT4V1!"

data class Gap(
    val start: Int,
    val end: Int,
)

data class TextCapacity(
    val gaps: Int,
) {
    val rawBytes: Int get() = gaps / 8
    val fitsHeader: Boolean get() = gaps >= FRAME_HEADER * 8
    val payloadBytes: Int get() = (rawBytes - FRAME_HEADER).coerceAtLeast(0)
}

/** Only U+0020 runs with a letter/digit on both sides carry one bit each. */
fun gaps(text: String): List<Gap> {
    val result = mutableListOf<Gap>()
    var i = 0
    while (i < text.length) {
        if (text[i] != ' ') {
            i++
            continue
        }
        val start = i
        while (i < text.length && text[i] == ' ') i++
        if (start > 0 && i < text.length &&
            Character.isLetterOrDigit(text.codePointBefore(start)) &&
            Character.isLetterOrDigit(text.codePointAt(i))
        ) {
            result += Gap(start, i)
        }
    }
    return result
}

fun capacity(text: String): TextCapacity = TextCapacity(gaps(text).size)

/** 0 is one space, 1 is two spaces; unused gaps and all other characters stay intact. */
fun embed(
    text: String,
    payload: ByteArray,
): String {
    val slots = gaps(text)
    val frame = makeHeader(TEXT_MAGIC, payload) + payload
    require(frame.size.toLong() * 8 <= slots.size) {
        "Недостаточная ёмкость: нужно ${frame.size * 8} промежутков, доступно ${slots.size}."
    }
    val result = StringBuilder(text.length + frame.size * 8)
    var previous = 0
    for (i in 0 until frame.size * 8) {
        val gap = slots[i]
        result.append(text, previous, gap.start)
        result.append(if (bit(frame, i) == 0) " " else "  ")
        previous = gap.end
    }
    result.append(text, previous, text.length)
    return result.toString()
}

fun extract(text: String): ByteArray {
    val slots = gaps(text)

    fun decode(bytes: Int): ByteArray {
        require(bytes.toLong() * 8 <= slots.size) { "Контейнер обрезан." }
        val result = ByteArray(bytes)
        for (i in 0 until bytes * 8) {
            val length = slots[i].end - slots[i].start
            require(length in 1..2) { "Недопустимая длина пробела в занятом промежутке ${i + 1}." }
            putBit(result, i, length - 1)
        }
        return result
    }
    val header = decode(FRAME_HEADER)
    val length = headerLength(header, TEXT_MAGIC, capacity(text).payloadBytes.toLong())
    return checkDigest(header, decode(FRAME_HEADER + length).copyOfRange(FRAME_HEADER, FRAME_HEADER + length))
}
