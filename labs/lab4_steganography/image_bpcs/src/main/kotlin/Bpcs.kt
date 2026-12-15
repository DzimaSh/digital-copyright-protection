package lab4.image

import lab4.common.MAX_BYTES
import lab4.common.bit
import lab4.common.checkDigest
import lab4.common.headerLength
import lab4.common.makeHeader
import lab4.common.putBit
import lab4.common.readFile
import lab4.common.writeNew
import java.awt.image.BufferedImage
import java.awt.image.IndexColorModel
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import javax.imageio.ImageIO
import kotlin.math.ceil
import kotlin.math.log10

const val IMAGE_MAGIC = "BPCS4V1!"
const val IMAGE_HEADER = 48
const val CONTROL_BITS = 63
const val HEADER_BLOCKS = 7 // ceil(48 * 8 / 63)
const val MAX_PIXELS = 16_000_000

data class Parameters(
    val threshold: Double = 0.3,
    val planes: Int = 4,
) {
    init {
        require(threshold.isFinite() && threshold > 0 && threshold <= 0.5) { "Порог должен быть 0 < α ≤ 0.5." }
        require(planes in 1..8) { "Число младших CGC-плоскостей: 1..8." }
    }

    val minChanges: Int get() = ceil(threshold * 112).toInt()
}

data class Raster(
    val width: Int,
    val height: Int,
    val pixels: IntArray,
) {
    init {
        require(width > 0 && height > 0 && width.toLong() * height <= MAX_PIXELS) { "Изображение ограничено 16 млн пикселей." }
        require(pixels.size == width * height)
    }
}

fun loadImage(name: String): Raster {
    val bytes = readFile(name)
    ImageIO.createImageInputStream(ByteArrayInputStream(bytes)).use { stream ->
        val readers = ImageIO.getImageReaders(stream)
        require(readers.hasNext()) { "Неизвестный формат изображения." }
        val reader = readers.next()
        try {
            require(reader.formatName.lowercase() in setOf("png", "bmp")) { "Нужен PNG или BMP с RGB/RGBA 8 бит." }
            reader.input = stream
            val width = reader.getWidth(0)
            val height = reader.getHeight(0)
            require(width > 0 && height > 0 && width.toLong() * height <= MAX_PIXELS) { "Изображение ограничено 16 млн пикселей." }
            val image = reader.read(0)
            require(
                image.colorModel !is IndexColorModel && image.colorModel.numColorComponents == 3 &&
                    image.colorModel.componentSize.all { it <= 8 },
            ) { "Палитровые, серые и 16-битные изображения не поддерживаются; преобразуйте в RGB 8 бит." }
            return Raster(width, height, image.getRGB(0, 0, width, height, null, 0, width))
        } finally {
            reader.dispose()
        }
    }
}

fun saveImage(
    name: String,
    raster: Raster,
) {
    val format = name.substringAfterLast('.', "").lowercase()
    require(format in setOf("png", "bmp")) { "Выходное расширение должно быть .png или .bmp." }
    val opaque = raster.pixels.all { (it ushr 24) == 255 }
    require(format != "bmp" || opaque) { "Для изображения с прозрачностью используйте PNG." }
    val image = BufferedImage(raster.width, raster.height, if (opaque) BufferedImage.TYPE_INT_RGB else BufferedImage.TYPE_INT_ARGB)
    image.setRGB(0, 0, raster.width, raster.height, raster.pixels, 0, raster.width)
    val buffer = ByteArrayOutputStream()
    require(ImageIO.write(image, format, buffer)) { "Не найден кодировщик $format." }
    require(buffer.size() <= MAX_BYTES) { "Выходное изображение превышает 16 МиБ." }
    writeNew(name, buffer.toByteArray())
}

fun gray(value: Int): Int = value xor (value ushr 1)

fun ungray(value: Int): Int {
    var result = value
    result = result xor (result ushr 1)
    result = result xor (result ushr 2)
    return result xor (result ushr 4)
}

fun transitions(block: IntArray): Int {
    require(block.size == 64 && block.all { it == 0 || it == 1 })
    var count = 0
    for (y in 0..7) {
        for (x in 0..7) {
            val i = y * 8 + x
            if (x < 7 && block[i] != block[i + 1]) count++
            if (y < 7 && block[i] != block[i + 8]) count++
        }
    }
    return count
}

/** This checkerboard has bit (0,0)=1, allowing a self-describing control flag. */
fun conjugate(block: IntArray): IntArray = IntArray(64) { i -> block[i] xor (1 - ((i / 8 + i % 8) and 1)) }

fun controlEncode(
    bits: IntArray,
    minChanges: Int,
): IntArray {
    require(bits.size == CONTROL_BITS)
    val block = IntArray(64) { if (it == 0) 0 else bits[it - 1] }
    return if (transitions(block) < minChanges) conjugate(block) else block
}

fun controlDecode(block: IntArray): IntArray {
    val decoded = if (block[0] == 1) conjugate(block) else block
    return decoded.copyOfRange(1, 64)
}

data class Slot(
    val x: Int,
    val y: Int,
    val channel: Int,
    val plane: Int,
)

/** Work in CGC so replacing one plane cannot alter the other CGC planes. */
class Planes(
    val raster: Raster,
    val params: Parameters,
) {
    private val channels =
        Array(3) { c ->
            ByteArray(raster.pixels.size) { i ->
                gray((raster.pixels[i] ushr (16 - 8 * c)) and 255).toByte()
            }
        }

    fun read(slot: Slot): IntArray =
        IntArray(64) { i ->
            (channels[slot.channel][(slot.y + i / 8) * raster.width + slot.x + i % 8].toInt() ushr slot.plane) and 1
        }

    fun write(
        slot: Slot,
        block: IntArray,
    ) {
        for (i in 0..63) {
            val index = (slot.y + i / 8) * raster.width + slot.x + i % 8
            val old = channels[slot.channel][index].toInt() and 255
            channels[slot.channel][index] = ((old and (1 shl slot.plane).inv()) or (block[i] shl slot.plane)).toByte()
        }
    }

    fun slots(): List<Slot> =
        buildList {
            for (c in 0..2) {
                for (plane in 0 until params.planes) {
                    for (y in 0 until raster.height - 7 step 8) {
                        for (x in 0 until raster.width - 7 step 8) {
                            val slot = Slot(x, y, c, plane)
                            if (transitions(read(slot)) >= params.minChanges) add(slot)
                        }
                    }
                }
            }
        }

    fun toRaster(): Raster =
        Raster(
            raster.width,
            raster.height,
            IntArray(raster.pixels.size) { i ->
                var rgb = raster.pixels[i] and -0x1000000
                for (c in 0..2) rgb = rgb or (ungray(channels[c][i].toInt() and 255) shl (16 - 8 * c))
                rgb
            },
        )
}

data class ImageCapacity(
    val totalBlocks: Int,
    val eligibleBlocks: Int,
) {
    val fitsHeader: Boolean get() = eligibleBlocks >= HEADER_BLOCKS

    // n data blocks + ceil(n/63) map blocks fit in the remaining carriers.
    val maxDataBlocks: Int get() = ((eligibleBlocks - HEADER_BLOCKS).coerceAtLeast(0).toLong() * 63 / 64).toInt()
    val payloadBytes: Int get() = (maxDataBlocks.toLong() * 8).coerceAtMost(MAX_BYTES.toLong()).toInt()
    val rawBits: Long get() = eligibleBlocks.toLong() * 64
}

fun capacity(
    raster: Raster,
    params: Parameters,
): ImageCapacity =
    ImageCapacity(
        (raster.width / 8) * (raster.height / 8) * 3 * params.planes,
        Planes(raster, params).slots().size,
    )

data class Embedded(
    val raster: Raster,
    val dataBlocks: Int,
    val mapBlocks: Int,
    val conjugated: Int,
)

fun embed(
    raster: Raster,
    payload: ByteArray,
    params: Parameters,
): Embedded {
    require(payload.size <= MAX_BYTES) { "Сообщение ограничено 16 МиБ." }
    val planes = Planes(raster, params)
    val slots = planes.slots()
    val n = (payload.size + 7) / 8
    val mapCount = (n + 62) / 63
    val needed = HEADER_BLOCKS + n + mapCount
    require(needed <= slots.size) { "Недостаточная ёмкость: нужно $needed блоков, доступно ${slots.size}." }
    val header = makeHeader(IMAGE_MAGIC, payload) + byteArrayOf(params.planes.toByte(), params.minChanges.toByte(), 0, 0)
    for (b in 0 until HEADER_BLOCKS) {
        val bits = IntArray(63) { i -> (b * 63 + i).let { if (it < header.size * 8) bit(header, it) else 0 } }
        planes.write(slots[b], controlEncode(bits, params.minChanges))
    }
    val map = IntArray(n)
    for (b in 0 until n) {
        var block = IntArray(64) { i -> (b * 64 + i).let { if (it < payload.size * 8) bit(payload, it) else 0 } }
        if (transitions(block) < params.minChanges) {
            block = conjugate(block)
            map[b] = 1
        }
        planes.write(slots[HEADER_BLOCKS + b], block)
    }
    for (b in 0 until mapCount) {
        val bits = IntArray(63) { i -> map.getOrElse(b * 63 + i) { 0 } }
        planes.write(slots[HEADER_BLOCKS + n + b], controlEncode(bits, params.minChanges))
    }
    return Embedded(planes.toRaster(), n, mapCount, map.sum())
}

fun extract(
    raster: Raster,
    params: Parameters,
): ByteArray {
    val planes = Planes(raster, params)
    val slots = planes.slots()
    require(slots.size >= HEADER_BLOCKS) { "Недостаточно блоков для заголовка." }
    val header = ByteArray(IMAGE_HEADER)
    for (b in 0 until HEADER_BLOCKS) {
        val bits = controlDecode(planes.read(slots[b]))
        for (i in bits.indices) if (b * 63 + i < header.size * 8) putBit(header, b * 63 + i, bits[i])
    }
    val cap = ImageCapacity(0, slots.size)
    val length = headerLength(header, IMAGE_MAGIC, cap.payloadBytes.toLong())
    require(
        header[44].toInt() == params.planes && header[45].toInt() == params.minChanges &&
            header[46].toInt() == 0 && header[47].toInt() == 0,
    ) { "Параметры/версия заголовка не совпали." }
    val n = (length + 7) / 8
    val mapCount = (n + 62) / 63
    require(HEADER_BLOCKS + n + mapCount <= slots.size) { "Карта сопряжений обрезана." }
    val map = IntArray(n)
    for (b in 0 until mapCount) {
        val bits = controlDecode(planes.read(slots[HEADER_BLOCKS + n + b]))
        for (i in bits.indices) if (b * 63 + i < n) map[b * 63 + i] = bits[i]
    }
    val payload = ByteArray(length)
    for (b in 0 until n) {
        val encoded = planes.read(slots[HEADER_BLOCKS + b])
        val decoded = if (map[b] == 1) conjugate(encoded) else encoded
        for (i in 0..63) if (b * 64 + i < length * 8) putBit(payload, b * 64 + i, decoded[i])
    }
    return checkDigest(header, payload)
}

data class Metrics(
    val mse: Double,
    val psnr: Double,
    val maxDelta: Int,
    val changedPixels: Int,
)

fun metrics(
    original: Raster,
    marked: Raster,
): Metrics {
    require(original.width == marked.width && original.height == marked.height) { "Размеры изображений различаются." }
    var sum = 0.0
    var max = 0
    var changed = 0
    for (i in original.pixels.indices) {
        if (original.pixels[i] != marked.pixels[i]) changed++
        for (shift in listOf(16, 8, 0)) {
            val delta = kotlin.math.abs(((original.pixels[i] ushr shift) and 255) - ((marked.pixels[i] ushr shift) and 255))
            sum += delta.toDouble() * delta
            max = maxOf(max, delta)
        }
    }
    val mse = sum / (original.pixels.size.toLong() * 3)
    return Metrics(mse, if (mse == 0.0) Double.POSITIVE_INFINITY else 10 * log10(255.0 * 255 / mse), max, changed)
}

/** Deterministic test texture; not a photograph and not evidence about all images. */
fun sample(
    width: Int = 512,
    height: Int = 384,
): Raster {
    val random = java.util.Random(20261117)
    return Raster(
        width,
        height,
        IntArray(width * height) { i ->
            val x = i % width
            val y = i / width
            val r = ((x * 180 / width + y * 50 / height) and 240) or random.nextInt(16)
            val g = ((y * 180 / height + 32) and 240) or random.nextInt(16)
            val b = (((x + y) * 120 / (width + height) + 64) and 240) or random.nextInt(16)
            (255 shl 24) or (r shl 16) or (g shl 8) or b
        },
    )
}
