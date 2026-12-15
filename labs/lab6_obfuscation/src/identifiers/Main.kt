package lab3

import java.io.InputStream
import java.io.PrintStream
import java.math.BigInteger
import java.nio.file.Path
import kotlin.system.exitProcess

private val v34 = mapOf(
    "keygen" to setOf("p", "q", "e", "bits", "public-out", "private-out", "explain"),
    "hash" to setOf("n", "h0", "encoding", "text", "input", "stdin", "explain"),
    "sign" to setOf("p", "q", "e", "private", "h0", "encoding", "text", "input", "stdin", "output", "explain"),
    "verify" to setOf("n", "e", "public", "h0", "encoding", "text", "input", "stdin", "signature", "signature-file", "explain"),
)

private class C08(v60: List<String>, v33: String) {
    val values = linkedMapOf<String, String>()

    init {
        var v28 = 0
        while (v28 < v60.size) {
            val v31 = v60[v28++]
            require(v31.startsWith("--") && v31.drop(2) in v34.getValue(v33)) { "Неизвестный параметр: $v31." }
            val name = v31.drop(2)
            require(name !in values) { "Параметр --$name указан дважды." }
            if (name in setOf("stdin", "explain")) {
                values[name] = "true"
            } else {
                require(v28 < v60.size && !v60[v28].startsWith("--")) { "После --$name нужно значение." }
                values[name] = v60[v28++]
            }
        }
    }

    operator fun contains(name: String): Boolean = name in values
    operator fun get(name: String): String = values[name] ?: throw IllegalArgumentException("Не указан --$name.")
    fun f29(name: String): BigInteger = f08(get(name), name)
    fun f28(): C04 = C04(
        C03.f25(values["encoding"] ?: "alphabet"),
        f08(values["h0"] ?: "100", "H0"),
    )

    fun data(v59: InputStream): ByteArray {
        require(listOf("text", "input", "stdin").count { it in this } == 1) {
            "Укажите ровно один источник: --text, --input или --stdin."
        }
        return when {
            "text" in this -> get("text").toByteArray(Charsets.UTF_8).also {
                require(it.size <= K02) { "Вход ограничен 16 МиБ." }
            }
            "input" in this -> f10(get("input"))
            else -> f09(v59)
        }
    }

    fun f26(v07: MutableList<String>?): C02 {
        if ("private" in this) {
            require(listOf("p", "q", "e").none { it in this }) { "--private нельзя сочетать с p, q, e." }
            return f17(get("private"))
        }
        if (v07 != null) {
            require((f29("p") * f29("q")).bitLength() <= 256) {
                "Трассировка ключей ограничена 256 битами."
            }
        }
        return C02.f23(f29("p"), f29("q"), f29("e"), v07)
    }

    fun f27(): C01 {
        if ("public" in this) {
            require("n" !in this && "e" !in this) { "--public нельзя сочетать с n, e." }
            return f16(get("public"))
        }
        return C01(f29("n"), f29("e"))
    }
}

val K03 = """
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
fun f22(v60: Array<String>, v59: InputStream, out: PrintStream, err: PrintStream): Int {
    try {
        if (v60.isEmpty()) return f21(v59, out, err)
        val v33 = v60.first()
        if (v33 in setOf("--help", "help")) {
            require(v60.size == 1) { "После справки не нужны параметры." }
            out.println(K03)
            return 0
        }
        if (v33 == "demo") {
            require(v60.size == 1) { "demo не принимает параметры." }
            f20(out)
            return 0
        }
        require(v33 in v34) { "Неизвестная команда: $v33. Используйте --help." }
        val v32 = C08(v60.drop(1), v33)
        val v07 = if ("explain" in v32) mutableListOf<String>() else null
        when (v33) {
            "keygen" -> {
                val v20 = if ("bits" in v32) {
                    require(listOf("p", "q", "e", "explain").none { it in v32 }) {
                        "--bits нельзя сочетать с p, q, e или --explain."
                    }
                    C02.f24(v32.f29("bits").intValueExact())
                } else {
                    v32.f26(v07)
                }
                require(("public-out" in v32) == ("private-out" in v32)) {
                    "Для экспорта нужны оба пути --public-out и --private-out."
                }
                if ("public-out" in v32) {
                    f14(v20, v32["public-out"], v32["private-out"])
                    out.println("Ключи сохранены: ${v32["public-out"]}, ${v32["private-out"]}")
                } else {
                    out.println("p=${v20.p}\nq=${v20.q}\nn=${v20.f27.n}\nphi=${v20.v16}\ne=${v20.f27.e}\nd=${v20.d}")
                }
            }
            "hash" -> out.print(f04(v32.data(v59), v32.f29("n"), v32.f28(), v07))
            "sign" -> {
                val v20 = v32.f26(v07)
                val v11 = v32.f28()
                val v12 = f05(v32.data(v59), v20, v11, v07)
                if ("output" in v32) {
                    f11(Path.of(v32["output"]), f18(C07(v20.f27, v11, v12.v09)))
                }
                out.print(v12.v09)
            }
            "verify" -> {
                val v20 = v32.f27()
                require(("signature" in v32) != ("signature-file" in v32)) {
                    "Нужен ровно один параметр: --signature или --signature-file."
                }
                val file = if ("signature-file" in v32) f19(v32["signature-file"]) else null
                if (file != null) {
                    require("h0" !in v32 && "encoding" !in v32) {
                        "С --signature-file параметры H0 и encoding берутся только из файла."
                    }
                }
                val data = v32.data(v59)
                if (file != null && file.v20 != v20) {
                    out.print("INVALID")
                    err.println("Открытый ключ не совпадает с ключом, указанным в подписи.")
                    return 1
                }
                val v03 = f06(data, file?.v09 ?: v32.f29("signature"), v20, file?.v11 ?: v32.f28(), v07)
                v07?.forEach(err::println)
                out.print(if (v03.v13) "VALID" else "INVALID")
                return if (v03.v13) 0 else 1
            }
        }
        v07?.forEach(err::println)
        return 0
    } catch (error: Exception) {
        err.println("Ошибка: ${error.message ?: error.javaClass.simpleName}")
        return 2
    }
}

fun main(v60: Array<String>) {
    exitProcess(f22(v60, System.`in`, System.out, System.err))
}
