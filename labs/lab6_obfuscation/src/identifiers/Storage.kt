package lab3

import java.math.BigInteger
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.Path
import java.nio.file.StandardOpenOption.CREATE_NEW
import java.nio.file.StandardOpenOption.WRITE
import java.nio.file.attribute.PosixFilePermissions

fun f08(value: String, name: String): BigInteger {
    require(value.length in 1..1234 && value.all { it in '0'..'9' }) { "$name: нужно неотрицательное десятичное целое до 1234 цифр." }
    return BigInteger(value)
}

/** Ограничение проверяется и до чтения, и в процессе чтения изменяемого файла/потока. */
fun f09(v59: java.io.InputStream, limit: Int = K02): ByteArray {
    val data = v59.readNBytes(limit + 1)
    require(data.size <= limit) { "Превышен допустимый размер входных данных: $limit байт." }
    return data
}

fun f10(v56: String, limit: Int = K02): ByteArray = Files.newInputStream(Path.of(v56)).use { f09(it, limit) }

/** Никогда не перезаписывает существующий файл, включая символические ссылки. */
fun f11(v56: Path, data: String, private: Boolean = false) {
    val v50 = if (private && Files.getFileStore(v56.toAbsolutePath().parent).supportsFileAttributeView("posix")) {
        arrayOf(PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rw-------")))
    } else {
        emptyArray()
    }
    var v51 = false
    try {
        Files.newByteChannel(v56, setOf(CREATE_NEW, WRITE), *v50).use { v53 ->
            v51 = true
            val v52 = Charsets.UTF_8.encode(data)
            while (v52.hasRemaining()) v53.write(v52)
        }
    } catch (error: Exception) {
        if (v51) Files.deleteIfExists(v56)
        throw error
    }
}

fun f12(v20: C01): String = "RSA-LAB3-PUBLIC-V1\nn=${v20.n}\ne=${v20.e}\n"
fun f13(v20: C02): String =
    "RSA-LAB3-PRIVATE-V1\np=${v20.p}\nq=${v20.q}\nn=${v20.f27.n}\ne=${v20.f27.e}\nd=${v20.d}\n"

/** При ошибке второго экспорта удаляется только созданный здесь первый файл. */
fun f14(v20: C02, v45: String, v46: String) {
    val v57 = Path.of(v45).toAbsolutePath().normalize()
    val v47 = Path.of(v46).toAbsolutePath().normalize()
    require(v57 != v47) { "Пути открытого и закрытого ключей должны различаться." }
    require(!Files.exists(v57, LinkOption.NOFOLLOW_LINKS) && !Files.exists(v47, LinkOption.NOFOLLOW_LINKS)) {
        "Файлы ключей уже существуют; укажите новые пути."
    }
    f11(v47, f13(v20), private = true)
    try {
        f11(v57, f12(v20.f27))
    } catch (error: Exception) {
        Files.deleteIfExists(v47)
        throw error
    }
}

/** Строгий формат без Properties.load: дубликаты и лишние поля запрещены. */
private fun f15(v56: String, v48: String, v49: Set<String>): Map<String, String> {
    val v54 = f07(f10(v56, 65536)).replace("\r\n", "\n").trimEnd('\n').split('\n')
    require(v54.firstOrNull() == v48) { "Неверный тип или версия файла: $v56." }
    val v03 = linkedMapOf<String, String>()
    for (line in v54.drop(1)) {
        val v55 = line.split('=', limit = 2)
        require(v55.size == 2 && v55[0] in v49 && v55[0] !in v03) { "Неизвестное или повторное поле: $line." }
        v03[v55[0]] = v55[1]
    }
    require(v03.keys == v49) { "Неполный набор полей в $v56." }
    return v03
}

fun f16(v56: String): C01 {
    val data = f15(v56, "RSA-LAB3-PUBLIC-V1", setOf("n", "e"))
    return C01(f08(data.getValue("n"), "n"), f08(data.getValue("e"), "e"))
}

fun f17(v56: String): C02 {
    val data = f15(v56, "RSA-LAB3-PRIVATE-V1", setOf("p", "q", "n", "e", "d"))
    val v20 = C02.f23(f08(data.getValue("p"), "p"), f08(data.getValue("q"), "q"), f08(data.getValue("e"), "e"))
    require(v20.f27.n == f08(data.getValue("n"), "n") && v20.d == f08(data.getValue("d"), "d")) {
        "Несогласованные n или d в файле закрытого ключа."
    }
    return v20
}

data class C07(val v20: C01, val v11: C04, val v09: BigInteger)

fun f18(value: C07): String = "RSA-LAB3-SIGNATURE-V1\nn=${value.v20.n}\ne=${value.v20.e}\n" +
    "encoding=${value.v11.v14.id}\nh0=${value.v11.v15}\ns=${value.v09}\n"

fun f19(v56: String): C07 {
    val data = f15(v56, "RSA-LAB3-SIGNATURE-V1", setOf("n", "e", "encoding", "h0", "s"))
    val v20 = C01(f08(data.getValue("n"), "n"), f08(data.getValue("e"), "e"))
    val v11 = C04(C03.f25(data.getValue("encoding")), f08(data.getValue("h0"), "H0"))
    val v09 = f08(data.getValue("s"), "S")
    require(v11.v15 < v20.n && v09 < v20.n) { "В файле подписи H0 и S должны быть меньше n." }
    return C07(v20, v11, v09)
}
