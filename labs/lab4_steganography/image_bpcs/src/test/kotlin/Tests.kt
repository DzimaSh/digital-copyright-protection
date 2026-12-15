package lab4.image

import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.io.PrintStream
import java.nio.file.Files
import javax.imageio.ImageIO
import kotlin.math.abs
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
    for (v in 0..255) expect(ungray(gray(v)) == v)
    expect(transitions(IntArray(64)) == 0)
    expect(transitions(conjugate(IntArray(64))) == 112)
    for (trial in 0 until 150) {
        val block = IntArray(64) { random.nextInt(2) }
        expect(transitions(block) + transitions(conjugate(block)) == 112)
        expect(conjugate(conjugate(block)).contentEquals(block))
        for (minimum in listOf(1, 23, 34, 56)) {
            val bits = block.copyOfRange(1, 64)
            val encoded = controlEncode(bits, minimum)
            expect(transitions(encoded) >= minimum)
            expect(controlDecode(encoded).contentEquals(bits))
        }
    }
    for (b in 0..200) {
        val cap = ImageCapacity(b, b)
        val n = cap.maxDataBlocks
        if (b >= HEADER_BLOCKS) {
            expect(HEADER_BLOCKS + n + (n + 62) / 63 <= b)
            expect(HEADER_BLOCKS + n + 1 + (n + 63) / 63 > b)
        } else {
            expect(!cap.fitsHeader)
        }
    }
    fails { Parameters(0.0) }
    fails { Parameters(Double.NaN) }
    fails { Parameters(0.51) }
    fails { Parameters(0.3, 0) }
    val flat = Raster(64, 64, IntArray(4096) { -1 })
    expect(capacity(flat, Parameters()).eligibleBlocks == 0)
    fails { embed(flat, byteArrayOf(), Parameters()) }
    expect(capacity(sample(7, 9), Parameters()).totalBlocks == 0)
    val cover = sample(71, 73)
    for (params in listOf(Parameters(0.2, 1), Parameters(0.3, 4), Parameters(0.5, 8))) {
        for (size in listOf(0, 1, 7, 8, 9, 63 * 8, 64 * 8, 65 * 8)) {
            val payload = random.nextBytes(size)
            val result = embed(cover, payload, params)
            expect(extract(result.raster, params).contentEquals(payload))
            val originalSlots = Planes(cover, params).slots()
            val resultSlots = Planes(result.raster, params).slots()
            expect(originalSlots == resultSlots)
            val occupied = originalSlots.take(HEADER_BLOCKS + result.dataBlocks + result.mapBlocks).toSet()
            val before = Planes(cover, params)
            val after = Planes(result.raster, params)
            expect(originalSlots.filter { it !in occupied }.all { before.read(it).contentEquals(after.read(it)) })
            val stats = metrics(cover, result.raster)
            expect(stats.maxDelta <= (1 shl params.planes) - 1)
            expect(
                cover.pixels.indices
                    .filter { it % cover.width >= 64 || it / cover.width >= 72 }
                    .all { cover.pixels[it] == result.raster.pixels[it] },
            )
        }
    }
    val small = sample(16, 16)
    val params = Parameters(0.3, 2)
    val cap = capacity(small, params)
    expect(extract(embed(small, random.nextBytes(cap.payloadBytes), params).raster, params).size == cap.payloadBytes)
    fails { embed(small, ByteArray(cap.payloadBytes + 1), params) }
    val zeros = embed(cover, ByteArray(512), Parameters())
    expect(zeros.conjugated == 64)
    expect(extract(zeros.raster, Parameters()).contentEquals(ByteArray(512)))
    val corrupted = Planes(zeros.raster, Parameters())
    val slot = corrupted.slots()[HEADER_BLOCKS]
    val block = corrupted.read(slot)
    block[10] = block[10] xor 1
    corrupted.write(slot, block)
    fails { extract(corrupted.toRaster(), Parameters()) }
    fails { extract(zeros.raster, Parameters(0.3, 3)) }
    expect(metrics(cover, cover).mse == 0.0 && metrics(cover, cover).psnr == Double.POSITIVE_INFINITY)
    val one = Raster(1, 1, intArrayOf(-0x1000000))
    val delta = Raster(1, 1, intArrayOf(-0x1000000 or (1 shl 16)))
    expect(abs(metrics(one, delta).mse - 1.0 / 3) < 1e-12)
    val directory = Files.createTempDirectory("lab4-bpcs-tests-")
    try {
        for (format in listOf("png", "bmp")) {
            val source = directory.resolve("cover.$format")
            val output = directory.resolve("marked.$format")
            saveImage(source.toString(), cover)
            expect(loadImage(source.toString()).pixels.contentEquals(cover.pixels))
            saveImage(output.toString(), zeros.raster)
            expect(extract(loadImage(output.toString()), Parameters()).contentEquals(ByteArray(512)))
            fails { saveImage(output.toString(), cover) }
        }
        val alpha =
            Raster(
                cover.width,
                cover.height,
                cover.pixels
                    .mapIndexed { i, value ->
                        (value and 0xFFFFFF) or ((i % 256) shl 24)
                    }.toIntArray(),
            )
        val markedAlpha = embed(alpha, "Автор\n".toByteArray(), Parameters()).raster
        val alphaFile = directory.resolve("alpha.png").toString()
        saveImage(alphaFile, markedAlpha)
        expect(loadImage(alphaFile).pixels.contentEquals(markedAlpha.pixels))
        expect(alpha.pixels.indices.all { alpha.pixels[it] ushr 24 == markedAlpha.pixels[it] ushr 24 })
        fails { saveImage(directory.resolve("alpha.bmp").toString(), markedAlpha) }
        val indexed = BufferedImage(16, 16, BufferedImage.TYPE_BYTE_INDEXED)
        ImageIO.write(indexed, "png", directory.resolve("palette.png").toFile())
        fails { loadImage(directory.resolve("palette.png").toString()) }
        val stdout = ByteArrayOutputStream()
        val stderr = ByteArrayOutputStream()

        fun run(vararg args: String): Int = execute(arrayOf(*args), PrintStream(stdout), PrintStream(stderr))
        val source = directory.resolve("cover.png").toString()
        val output = directory.resolve("cli.png").toString()
        expect(run("embed", "--input", source, "--text", "Автор", "--output", output) == 0)
        expect(run("verify", "--input", output, "--text", "Автор") == 0)
        expect(run("verify", "--input", output, "--text", "Другой") == 1)
        expect(run("embed", "--input", source, "--text", "X", "--output", source) == 2)
        expect(run("capacity", "--input", source, "--threshold", "0.6") == 2)
        expect(run("capacity", "--input", source, "--planes", "9") == 2)
        expect(run("capacity", "--input", source, "--unknown", "X") == 2)
        stdout.reset()
        expect(run("extract", "--input", output) == 0)
        expect(stdout.toByteArray().contentEquals("Автор".toByteArray()))
    } finally {
        Files.walk(directory).use { paths -> paths.sorted(Comparator.reverseOrder()).forEach { Files.delete(it) } }
    }
    println("BPCS: $checks проверок, ошибок 0. CGC, сопряжение, карта, ёмкость, PNG/BMP/RGBA, края, CLI и повреждения.")
}
