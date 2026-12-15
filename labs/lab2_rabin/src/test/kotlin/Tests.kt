package lab2

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.PrintStream
import java.math.BigInteger
import java.nio.file.Files
import java.util.Random

private var checks = 0
private fun bi(value: Int): BigInteger = BigInteger.valueOf(value.toLong())
private fun verify(condition: Boolean, detail: String = "") { checks++; check(condition) { detail } }
private fun rejects(block: () -> Unit) {
    checks++
    try { block() } catch (_: IllegalArgumentException) { return }
    error("Ожидалась ошибка параметров")
}
private fun group(name: String, block: () -> Unit) {
    val before = checks
    block()
    println("OK · $name · ${checks - before} проверок")
}
private data class Run(val code: Int, val out: String, val err: String)
private fun cli(vararg args: String, bytes: ByteArray = ByteArray(0)): Run {
    val out = ByteArrayOutputStream()
    val err = ByteArrayOutputStream()
    val code = Cli.run(arrayOf(*args), ByteArrayInputStream(bytes), PrintStream(out, true, "UTF-8"), PrintStream(err, true, "UTF-8"))
    return Run(code, out.toString("UTF-8"), err.toString("UTF-8"))
}

fun main() {
    val random = Random(20261013)
    group("Быстрая степень — независимый оракул BigInteger.modPow") {
        repeat(1000) {
            val base = BigInteger(160, random) - BigInteger(160, random)
            val exponent = BigInteger(48, random)
            val modulus = BigInteger(120, random) + ONE
            verify(powMod(base, exponent, modulus) == base.modPow(exponent, modulus))
        }
        verify(powMod(ZERO, ZERO, ONE) == ZERO)
        verify(powMod(ZERO, ZERO, bi(13)) == ONE)
        verify(powMod(bi(4), bi(3), bi(11)) == bi(9))
        verify(powMod(bi(4), bi(5), bi(19)) == bi(17))
        rejects { powMod(ONE, -ONE, bi(11)) }
        rejects { powMod(ONE, ONE, ZERO) }
    }
    group("Расширенный Евклид и инверсия") {
        for (a in -25..25) for (b in -25..25) {
            val result = extendedGcd(bi(a), bi(b))
            verify(result.gcd == bi(a).gcd(bi(b)))
            verify(bi(a) * result.x + bi(b) * result.y == result.gcd)
        }
        verify(extendedGcd(bi(11), bi(19)) == Bezout(ONE, bi(7), bi(-4)))
        repeat(300) {
            val n = BigInteger(100, random) + TWO
            val a = BigInteger(100, random) - BigInteger(100, random)
            if (a.gcd(n) == ONE) verify(inverse(a, n) == a.modInverse(n)) else rejects { inverse(a, n) }
        }
        verify(inverse(TWO, bi(209)) == bi(105))
        rejects { inverse(ONE, ONE) }
    }
    group("Точный пример пособия") {
        val key = PrivateKey(bi(11), bi(19), bi(173))
        verify(Rabin.encrypt(bi(17), key.public) == bi(95))
        val result = Rabin.decrypt(bi(95), key, true)
        verify(result.discriminant == FOUR)
        verify(result.rootP == bi(9) && result.rootQ == bi(17))
        verify(result.roots == listOf(207, 2, 112, 97).map(::bi))
        verify(result.messages == listOf(17, 19, 74, 171).map(::bi))
        verify(result.steps.any { "Безу" in it } && result.steps.any { "Степень" in it })
    }
    group("Все шифротексты малого модуля — независимый полный перебор") {
        for (b in listOf(0, 1, 173, 208)) {
            val key = PrivateKey(bi(11), bi(19), bi(b))
            for (c in 0..208) {
                val expected = (0..208).filter { (it * (it + b)) % 209 == c }.map(::bi)
                if (expected.isEmpty()) rejects { Rabin.decrypt(bi(c), key) } else {
                    verify(Rabin.decrypt(bi(c), key).messages == expected, "b=$b c=$c")
                    verify(Rabin.decrypt(bi(c), PrivateKey(bi(19), bi(11), bi(b))).messages == expected)
                }
            }
        }
        val square = PrivateKey(bi(11), bi(19), ZERO)
        verify(Rabin.decrypt(ZERO, square).messages.size == 1)
        verify(Rabin.decrypt(Rabin.encrypt(bi(11), square.public), square).messages.size == 2)
        verify(Rabin.decrypt(Rabin.encrypt(bi(17), square.public), square).messages.size == 4)
    }
    group("Проверки ключей и диапазонов") {
        rejects { PrivateKey(bi(11), bi(11), ZERO) }
        rejects { PrivateKey(bi(15), bi(19), ZERO) }
        rejects { PrivateKey(bi(13), bi(19), ZERO) }
        rejects { PrivateKey(bi(-11), bi(19), ZERO) }
        rejects { PublicKey(bi(208), ZERO) }
        rejects { PublicKey(bi(209), bi(209)) }
        rejects { PublicKey(bi(209), -ONE) }
        rejects { Rabin.encrypt(bi(209), PublicKey(bi(209), ZERO)) }
        rejects { Rabin.encrypt(-ONE, PublicKey(bi(209), ZERO)) }
        rejects { Rabin.decrypt(bi(209), PrivateKey(bi(11), bi(19), ZERO)) }
        rejects { decimal("1e3", "a") }
        rejects { decimal("9".repeat(2000), "a") }
        rejects { TextCodec.encrypt("x", PublicKey(bi(209), ZERO)) }
        rejects { Rabin.generate(191) }
    }
    group("Генерация ключей и большие числовые блоки") {
        for (bits in listOf(192, 256, 512)) {
            val key = Rabin.generate(bits)
            verify(key.public.n.bitLength() == bits)
            verify(key.p != key.q && key.p.isProbablePrime(100) && key.q.isProbablePrime(100))
            verify(key.p.mod(FOUR) == bi(3) && key.q.mod(FOUR) == bi(3))
            repeat(100) {
                val m = BigInteger(bits, random).mod(key.public.n)
                val c = Rabin.encrypt(m, key.public)
                val result = Rabin.decrypt(c, key)
                verify(m in result.messages)
                verify(result.messages.all { Rabin.encrypt(it, key.public) == c })
            }
            val packet = TextCodec.encrypt("Граница и emoji 😀\r\n", key.public).text
            verify(TextCodec.decrypt(packet, key).text == "Граница и emoji 😀\r\n")
        }
    }
    group("Текст UTF-8, пустой блок, границы кадров, случайные строки") {
        val key = Cli.demoKey
        val capacity = TextCodec.frameSize(key.public) - TextCodec.OVERHEAD
        val examples = listOf("", "A", "Ёж 😀\n", "\u0000\t\r\n  ", "е\u0301", "Это лабораторная работа по КиОКИ") +
            (0..capacity * 4 + 1).map { "x".repeat(it) }
        for (text in examples) {
            val encrypted = TextCodec.encrypt(text, key.public)
            verify(TextCodec.decrypt(encrypted.text, key).text == text)
            verify(TextCodec.decrypt(encrypted.text.replace("\n", "\r\n"), key).text == text)
        }
        repeat(150) {
            val text = buildString {
                repeat(random.nextInt(250)) { appendCodePoint(listOf(0, 10, 13, 32, 65, 1105, 128512)[random.nextInt(7)]) }
            }
            verify(TextCodec.decrypt(TextCodec.encrypt(text, key.public).text, key).text == text)
        }
        rejects { TextCodec.encrypt("x".repeat(TextCodec.MAX_BYTES + 1), key.public) }
        rejects { TextCodec.encrypt("x".repeat(200), key.public, true) }
    }
    group("Повреждение контейнера, порядок, количество, неверный ключ") {
        val key = Cli.demoKey
        val packet = TextCodec.encrypt("Достаточно длинное сообщение для нескольких блоков", key.public).text
        rejects { TextCodec.decrypt(packet.replace("RABIN-TEXT-1", "RABIN-TEXT-2"), key) }
        rejects { TextCodec.decrypt(packet.replace("b=173", "b=174"), key) }
        rejects { TextCodec.decrypt(packet, PrivateKey(key.p, key.q, bi(174))) }
        rejects { TextCodec.decrypt(packet.substringBeforeLast('\n').substringBeforeLast('\n'), key) }
        rejects { TextCodec.decrypt(packet + "0\n", key) }
        val lines = packet.trimEnd('\n').split('\n').toMutableList()
        val swapped = lines.toMutableList()
        val temp = swapped[4]; swapped[4] = swapped[5]; swapped[5] = temp
        rejects { TextCodec.decrypt(swapped.joinToString("\n"), key) }
        val modified = lines.toMutableList(); modified[4] = "0"
        rejects { TextCodec.decrypt(modified.joinToString("\n"), key) }
        rejects { TextCodec.decrypt(packet.replace(Regex("blocks=\\d+"), "blocks=0"), key) }
        // Любой отправитель может создать новый допустимый контейнер: хеш не удостоверяет автора.
        verify(TextCodec.decrypt(TextCodec.encrypt("Подменённое сообщение", key.public).text, key).text == "Подменённое сообщение")
    }
    group("CLI — потоки, параметры, математическая трассировка") {
        val encrypted = cli("encrypt", "--n", "209", "--b", "173", "--numbers", "17", "--explain")
        verify(encrypted == Run(0, "95", "m=17 -> c=m(m+b) mod n=95\n"))
        val restored = cli("decrypt", "--p", "11", "--q", "19", "--b", "173", "--numeric", "--stdin", bytes = encrypted.out.toByteArray())
        verify(restored == Run(0, "17 19 74 171", ""))
        verify(cli("pow", "--a", "4", "--e", "5", "--n", "19").out == "17")
        verify(cli("egcd", "--a", "11", "--b", "19").out == "gcd=1\nx=7\ny=-4\n")
        verify(cli("--help").code == 0)
        for (args in listOf(
            arrayOf("unknown"), arrayOf("encrypt", "--numbers", "17"),
            arrayOf("encrypt", "--n", "209", "--b", "173", "--numbers", "17", "--text", "x"),
            arrayOf("encrypt", "--n", "209", "--b", "173", "--numbers", "17", "--n", "209"),
            arrayOf("keygen", "--bits", "x"), arrayOf("keygen", "--p", "11", "--q", "19", "--b", "173", "--bits", "512"),
            arrayOf("pow", "--a", "1", "--e", "-1", "--n", "19"),
        )) {
            val result = cli(*args)
            verify(result.code == 2 && result.out.isEmpty() && result.err.startsWith("Ошибка:"))
        }
        val invalid = cli("encrypt", "--n", "209", "--b", "173", "--stdin", bytes = byteArrayOf(0xc3.toByte(), 0x28))
        verify(invalid.code == 2 && invalid.out.isEmpty())
        verify(cli(bytes = "8\n4\n5\n19\n0\n".toByteArray()).out.contains("Готово."))
        verify(cli(bytes = ByteArray(0)).code == 0)
    }
    group("Файлы UTF-8, готовый ключ, запрет перезаписи") {
        val dir = Files.createTempDirectory("lab2-tests-")
        try {
            val key = dir.resolve("key.txt")
            val cipher = dir.resolve("cipher.txt")
            val plain = dir.resolve("plain.txt")
            val target = dir.resolve("restored.txt")
            val text = "Привет, мир! 😀\r\nЁж\t  \n"
            Files.writeString(plain, text)
            val dk = Cli.demoKey
            verify(cli("keygen", "--p", dk.p.toString(), "--q", dk.q.toString(), "--b", "173", "--output", key.toString()).code == 0)
            verify(cli("encrypt", "--key", key.toString(), "--input", plain.toString(), "--output", cipher.toString()).code == 0)
            verify(cli("decrypt", "--key", key.toString(), "--input", cipher.toString(), "--output", target.toString()).code == 0)
            verify(Files.readAllBytes(plain).contentEquals(Files.readAllBytes(target)))
            verify(cli("decrypt", "--key", key.toString(), "--input", cipher.toString(), "--output", target.toString()).code == 2)
            verify(Files.readString(target) == text)
            val publicKey = dir.resolve("public.txt")
            Files.writeString(publicKey, "RABIN-KEY-1\nn=${dk.public.n}\nb=173\n")
            verify(cli("encrypt", "--key", publicKey.toString(), "--text", "x").code == 0)
            verify(cli("decrypt", "--key", publicKey.toString(), "--text", "x").code == 2)
            Files.writeString(key, Files.readString(key).replace("n=${dk.public.n}", "n=209"))
            verify(cli("encrypt", "--key", key.toString(), "--text", "x").code == 2)
        } finally {
            Files.list(dir).use { stream -> stream.forEach { Files.delete(it) } }
            Files.delete(dir)
        }
    }
    println("\nИТОГ: $checks проверок, ошибок: 0. Все 10 групп пройдены.")
}
