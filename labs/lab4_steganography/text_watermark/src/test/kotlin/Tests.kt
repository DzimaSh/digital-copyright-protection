package lab4.text

import lab4.common.FRAME_HEADER
import lab4.common.utf8
import java.io.ByteArrayOutputStream
import java.io.PrintStream
import java.nio.file.Files
import kotlin.random.Random

private var checks = 0

private fun expect(value: Boolean) {
    checks++
    check(value) { "Проверка $checks не пройдена" }
}

private fun fails(block: () -> Unit) {
    var rejected = false
    try {
        block()
    } catch (_: Exception) {
        rejected = true
    }
    expect(rejected)
}

fun main() {
    val random = Random(417)
    val cover = "\uFEFF  " + List(5000) { "слово$it" }.joinToString(" ") + "\r\nКонец.\t\n"
    expect(gaps("А Б  В   Г").map { it.end - it.start } == listOf(1, 2, 3))
    expect(gaps(" А\tБ\nВ, Г\u00a0Д \r\n Е ").isEmpty())
    expect(gaps("𐐀 𐐁").size == 1) // supplementary Unicode letters
    expect(capacity("word ".repeat(351) + "word").fitsHeader == false)
    expect(capacity("word ".repeat(352) + "word").fitsHeader)
    for (size in listOf(0, 1, 7, 8, 31, 256, capacity(cover).payloadBytes)) {
        val message = random.nextBytes(size)
        val marked = embed(cover, message)
        expect(extract(marked).contentEquals(message))
        expect(cover.replace(Regex(" +"), " ") == marked.replace(Regex(" +"), " "))
        expect(marked.startsWith("\uFEFF  ") && marked.endsWith("\r\nКонец.\t\n"))
    }
    val binary = ByteArray(256) { it.toByte() }
    expect(extract(embed(cover, binary)).contentEquals(binary))
    val exactCover = List(353) { "a" }.joinToString(" ")
    expect(extract(embed(exactCover, byteArrayOf())).isEmpty())
    fails { embed(exactCover, byteArrayOf(1)) }
    fails { embed(cover, ByteArray(capacity(cover).payloadBytes + 1)) }
    fails { extract("a b") }
    fails { extract(cover) }
    fails { utf8(byteArrayOf(0xC3.toByte(), 0x28)) }
    val marked = embed(cover, "Автор\n".toByteArray())
    val slots = gaps(marked)
    val damage = slots[FRAME_HEADER * 8]
    val changed = marked.replaceRange(damage.start, damage.end, if (damage.end - damage.start == 1) "  " else " ")
    fails { extract(changed) }
    fails { extract(marked.replace(Regex(" +"), " ")) }
    fails { extract(marked.replaceRange(slots[0].start, slots[0].end, "   ")) }
    val directory = Files.createTempDirectory("lab4-text-tests-")
    try {
        val source = directory.resolve("cover.txt")
        val output = directory.resolve("marked.txt")
        val recovered = directory.resolve("recovered.bin")
        Files.writeString(source, cover)
        val stdout = ByteArrayOutputStream()
        val stderr = ByteArrayOutputStream()

        fun run(vararg args: String): Int = execute(arrayOf(*args), PrintStream(stdout), PrintStream(stderr))
        expect(run("embed", "--input", source.toString(), "--text", "Автор", "--output", output.toString()) == 0)
        expect(run("extract", "--input", output.toString(), "--output", recovered.toString()) == 0)
        expect(Files.readAllBytes(recovered).contentEquals("Автор".toByteArray()))
        expect(run("verify", "--input", output.toString(), "--text", "Автор") == 0)
        expect(run("verify", "--input", output.toString(), "--text", "Другой") == 1)
        expect(run("embed", "--input", source.toString(), "--text", "X", "--output", source.toString()) == 2)
        expect(Files.readString(source) == cover)
        expect(run("embed", "--input", source.toString(), "--text", "X", "--message", source.toString(), "--output", "unused") == 2)
        expect(run("capacity", "--input", source.toString(), "--input", source.toString()) == 2)
        expect(run("capacity", "--unknown", "x") == 2)
        expect(run("extract", "--input", source.toString(), "--output", directory.resolve("absent").toString()) == 2)
        expect(!Files.exists(directory.resolve("absent")))
        stdout.reset()
        expect(run("extract", "--input", output.toString()) == 0)
        expect(stdout.toByteArray().contentEquals("Автор".toByteArray()))
        expect(run("embed", "--input", source.toString(), "--text", "", "--output", directory.resolve("empty").toString()) == 0)
    } finally {
        Files.walk(directory).use { paths -> paths.sorted(Comparator.reverseOrder()).forEach { Files.delete(it) } }
    }
    println("TEXT: $checks проверок, ошибок 0. Границы ёмкости, UTF-8, двоичные данные, повреждения, CLI и файлы.")
}
