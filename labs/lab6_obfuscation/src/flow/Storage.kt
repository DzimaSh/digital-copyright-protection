package lab3

import java.math.BigInteger
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.Path
import java.nio.file.StandardOpenOption.CREATE_NEW
import java.nio.file.StandardOpenOption.WRITE
import java.nio.file.attribute.PosixFilePermissions

fun decimal(value: String, name: String): BigInteger {
    require(value.length in 1..1234 && value.all { it in '0'..'9' }) { "$name: нужно неотрицательное десятичное целое до 1234 цифр." }
    return BigInteger(value)
}

/** Ограничение проверяется и до чтения, и в процессе чтения изменяемого файла/потока. */
fun readLimited(input: java.io.InputStream, limit: Int = MAX_INPUT): ByteArray {
    val data = input.readNBytes(limit + 1)
    require(data.size <= limit) { "Превышен допустимый размер входных данных: $limit байт." }
    return data
}

fun readFile(path: String, limit: Int = MAX_INPUT): ByteArray = Files.newInputStream(Path.of(path)).use { readLimited(it, limit) }

/** Никогда не перезаписывает существующий файл, включая символические ссылки. */
fun writeNew(path: Path, data: String, private: Boolean = false) {
    val attributes = if (private && Files.getFileStore(path.toAbsolutePath().parent).supportsFileAttributeView("posix")) {
        arrayOf(PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rw-------")))
    } else {
        emptyArray()
    }
    var created = false
    try {
        Files.newByteChannel(path, setOf(CREATE_NEW, WRITE), *attributes).use { channel ->
            created = true
            val buffer = Charsets.UTF_8.encode(data)
            while (buffer.hasRemaining()) channel.write(buffer)
        }
    } catch (error: Exception) {
        if (created) Files.deleteIfExists(path)
        throw error
    }
}

fun publicText(key: PublicKey): String = "RSA-LAB3-PUBLIC-V1\nn=${key.n}\ne=${key.e}\n"
fun privateText(key: KeyPair): String =
    "RSA-LAB3-PRIVATE-V1\np=${key.p}\nq=${key.q}\nn=${key.publicKey.n}\ne=${key.publicKey.e}\nd=${key.d}\n"

/** При ошибке второго экспорта удаляется только созданный здесь первый файл. */
fun exportKeys(key: KeyPair, publicPath: String, privatePath: String) {
    val pub = Path.of(publicPath).toAbsolutePath().normalize()
    val secret = Path.of(privatePath).toAbsolutePath().normalize()
    require(pub != secret) { "Пути открытого и закрытого ключей должны различаться." }
    require(!Files.exists(pub, LinkOption.NOFOLLOW_LINKS) && !Files.exists(secret, LinkOption.NOFOLLOW_LINKS)) {
        "Файлы ключей уже существуют; укажите новые пути."
    }
    writeNew(secret, privateText(key), private = true)
    try {
        writeNew(pub, publicText(key.publicKey))
    } catch (error: Exception) {
        Files.deleteIfExists(secret)
        throw error
    }
}

/** Строгий формат без Properties.load: дубликаты и лишние поля запрещены. */
private fun fields(path: String, header: String, expected: Set<String>): Map<String, String> {
    val lines = strictUtf8(readFile(path, 65536)).replace("\r\n", "\n").trimEnd('\n').split('\n')
    require(lines.firstOrNull() == header) { "Неверный тип или версия файла: $path." }
    val result = linkedMapOf<String, String>()
    for (line in lines.drop(1)) {
        val pair = line.split('=', limit = 2)
        require(pair.size == 2 && pair[0] in expected && pair[0] !in result) { "Неизвестное или повторное поле: $line." }
        result[pair[0]] = pair[1]
    }
    require(result.keys == expected) { "Неполный набор полей в $path." }
    return result
}

fun readPublic(path: String): PublicKey {
    val data = fields(path, "RSA-LAB3-PUBLIC-V1", setOf("n", "e"))
    return PublicKey(decimal(data.getValue("n"), "n"), decimal(data.getValue("e"), "e"))
}

fun readPrivate(path: String): KeyPair {
    val data = fields(path, "RSA-LAB3-PRIVATE-V1", setOf("p", "q", "n", "e", "d"))
    val key = KeyPair.create(decimal(data.getValue("p"), "p"), decimal(data.getValue("q"), "q"), decimal(data.getValue("e"), "e"))
    require(key.publicKey.n == decimal(data.getValue("n"), "n") && key.d == decimal(data.getValue("d"), "d")) {
        "Несогласованные n или d в файле закрытого ключа."
    }
    return key
}

data class SignatureFile(val key: PublicKey, val parameters: HashParameters, val signature: BigInteger)

fun signatureText(value: SignatureFile): String = "RSA-LAB3-SIGNATURE-V1\nn=${value.key.n}\ne=${value.key.e}\n" +
    "encoding=${value.parameters.encoding.id}\nh0=${value.parameters.h0}\ns=${value.signature}\n"

fun readSignature(path: String): SignatureFile {
    val data = fields(path, "RSA-LAB3-SIGNATURE-V1", setOf("n", "e", "encoding", "h0", "s"))
    val key = PublicKey(decimal(data.getValue("n"), "n"), decimal(data.getValue("e"), "e"))
    val parameters = HashParameters(Encoding.parse(data.getValue("encoding")), decimal(data.getValue("h0"), "H0"))
    val signature = decimal(data.getValue("s"), "S")
    require(parameters.h0 < key.n && signature < key.n) { "В файле подписи H0 и S должны быть меньше n." }
    return SignatureFile(key, parameters, signature)
}
