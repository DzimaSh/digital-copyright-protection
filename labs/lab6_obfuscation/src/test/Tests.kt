package lab3

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.PrintStream
import java.math.BigInteger
import java.nio.file.Files
import java.nio.file.Path
import java.util.Random

private var checks = 0
private var groups = 0
private fun bi(value: Long) = BigInteger.valueOf(value)
private fun bytes(value: String) = value.toByteArray(Charsets.UTF_8)
private fun expect(value: Boolean, label: String = "Проверка") {
    checks++
    check(value) { label }
}
private fun rejects(action: () -> Unit) {
    var rejected = false
    try {
        action()
    } catch (_: IllegalArgumentException) {
        rejected = true
    }
    expect(rejected, "Ожидалось отклонение некорректного ввода")
}
private fun group(label: String, action: () -> Unit) {
    val before = checks
    action()
    groups++
    println("OK: $label — ${checks - before} проверок")
}
private data class Run(val code: Int, val out: String, val err: String)
private fun cli(vararg args: String, input: ByteArray = byteArrayOf()): Run {
    val out = ByteArrayOutputStream()
    val err = ByteArrayOutputStream()
    val code = execute(
        args.toList().toTypedArray(),
        ByteArrayInputStream(input),
        PrintStream(out, true, Charsets.UTF_8),
        PrintStream(err, true, Charsets.UTF_8),
    )
    return Run(code, out.toString(Charsets.UTF_8), err.toString(Charsets.UTF_8))
}

fun main() {
    val key = KeyPair.create(bi(17), bi(19), bi(43))
    val params = HashParameters()
    group("Точный пример пособия, трассировка и подмена") {
        expect(key.publicKey == PublicKey(bi(323), bi(43)))
        expect(key.phi == bi(288) && key.d == bi(67))
        expect(blocks(bytes("БГУИР"), Encoding.ALPHABET33).contentEquals(intArrayOf(2, 4, 21, 10, 18)))
        val trace = mutableListOf<String>()
        expect(sign(bytes("БГУИР"), key, params, trace) == Signed(bi(93), bi(206)))
        listOf(68, 16, 77, 140, 93).forEachIndexed { i, value ->
            expect(trace.any { it.startsWith("H${i + 1} =") && it.endsWith("= $value") })
        }
        expect(verify(bytes("БГУИР"), bi(206), key.publicKey, params).valid)
        val changed = verify(bytes("БРУИР"), bi(206), key.publicKey, params)
        expect(!changed.valid && changed.hash == bi(123) && changed.recovered == bi(93))
        expect(verify(bytes("БГУИР"), bi(207), key.publicKey, params) == Verified(bi(93), bi(24)))
    }
    group("Евклид и инверсия против BigInteger, seed=42") {
        val random = Random(42)
        repeat(400) {
            val a = BigInteger(128, random) - BigInteger(127, random)
            val b = BigInteger(128, random) - BigInteger(127, random)
            val result = extendedGcd(a, b)
            expect(result.gcd == a.gcd(b))
            expect(a * result.x + b * result.y == result.gcd)
            val modulus = b.abs() + TWO
            if (a.gcd(modulus) == ONE) expect(inverse(a, modulus) == a.modInverse(modulus))
        }
        listOf(ZERO to ZERO, ZERO to bi(-7), bi(-12) to ZERO, bi(-12) to bi(-18)).forEach { (a, b) ->
            val r = extendedGcd(a, b)
            expect(r.gcd == a.gcd(b) && a * r.x + b * r.y == r.gcd)
        }
        rejects { inverse(bi(6), bi(9)) }
        rejects { inverse(ONE, ONE) }
    }
    group("Быстрая степень против BigInteger.modPow") {
        val random = Random(43)
        repeat(500) {
            val base = BigInteger(256, random) - BigInteger(256, random)
            val exponent = BigInteger(128, random)
            val modulus = BigInteger(128, random) + ONE
            expect(powMod(base, exponent, modulus) == base.modPow(exponent, modulus))
        }
        expect(powMod(ZERO, ZERO, ONE) == ZERO)
        expect(powMod(ZERO, ZERO, bi(323)) == ONE)
        rejects { powMod(TWO, -ONE, bi(323)) }
        rejects { powMod(TWO, ONE, ZERO) }
    }
    group("Все 323 вычета, включая 0 и кратные p либо q") {
        for (m in 0L..322L) {
            val signature = powMod(bi(m), key.d, key.publicKey.n)
            expect(signature == bi(m).modPow(key.d, key.publicKey.n))
            expect(powMod(signature, key.publicKey.e, key.publicKey.n) == bi(m))
        }
    }
    group("Хеш против независимой реализации на Long и коллизия") {
        val random = Random(44)
        for (length in 0..256) {
            val data = ByteArray(length).also(random::nextBytes)
            var reference = 100L
            data.forEach { b ->
                val sum = reference + (b.toInt() and 255)
                reference = sum * sum % 323
            }
            val p = HashParameters(Encoding.BYTES)
            expect(hash(data, bi(323), p) == bi(reference))
            val s = sign(data, key, p)
            expect(verify(data, s.signature, key.publicKey, p).valid)
        }
        expect(hash(byteArrayOf(), bi(323), params) == bi(100))
        expect(hash(bytes("АВ"), bi(323), params) == bi(305))
        val s = sign(bytes("АВ"), key, params)
        expect(verify(bytes("АТ"), s.signature, key.publicKey, params).valid)
        expect(hash(bytes("Ё"), bi(323), params) == bi(144))
    }
    group("Ошибки ключей, параметров, кодирования и ограничения") {
        listOf(15L to 19L, 17L to 17L, 2L to 19L, 0L to 19L).forEach { (p, q) -> rejects { KeyPair.create(bi(p), bi(q), bi(43)) } }
        listOf(0L, 1L, 2L, 3L, 288L, 289L).forEach { e -> rejects { KeyPair.create(bi(17), bi(19), bi(e)) } }
        rejects { PublicKey(bi(324), bi(43)) }
        rejects { PublicKey(bi(323), bi(324)) }
        rejects { KeyPair.generate(31) }
        rejects { KeyPair.generate(4097) }
        listOf("Бгуир", "БГУИР\n", "А А", "A", "😀", "\uFEFFА").forEach { s -> rejects { hash(bytes(s), bi(323), params) } }
        expect(runCatching { hash(byteArrayOf(0xC3.toByte()), bi(323), params) }.isFailure)
        expect(blocks(ByteArray(256) { it.toByte() }, Encoding.BYTES).toList() == (0..255).toList())
        rejects { hash(bytes("А"), bi(323), HashParameters(h0 = bi(323))) }
        rejects { hash(bytes("А"), bi(323), HashParameters(h0 = -ONE)) }
        rejects { verify(bytes("А"), -ONE, key.publicKey, params) }
        rejects { verify(bytes("А"), bi(323), key.publicKey, params) }
        rejects { hash(bytes("А".repeat(129)), bi(323), params, mutableListOf()) }
        rejects { readLimited(ByteArrayInputStream(ByteArray(20)), 19) }
        expect(readLimited(ByteArrayInputStream(ByteArray(19)), 19).size == 19)
    }
    group("Случайные ключи и большие целые") {
        listOf(32, 64, 256, 1024).forEach { size ->
            val generated = KeyPair.generate(size)
            expect(generated.publicKey.n.bitLength() == size)
            expect((generated.publicKey.e * generated.d).mod(generated.phi) == ONE)
            val data = bytes("Привет, RSA!\r\n\u0000😀")
            val p = HashParameters(Encoding.BYTES)
            val s = sign(data, generated, p)
            expect(s.signature == s.hash.modPow(generated.d, generated.publicKey.n))
            expect(verify(data, s.signature, generated.publicKey, p).valid)
        }
    }
    group("CLI: stdout/stderr, коды возврата, stdin и ошибочные опции") {
        val s = cli("sign", "--p", "17", "--q", "19", "--e", "43", "--text", "БГУИР", "--explain")
        expect(s.code == 0 && s.out == "206" && "H5 =" in s.err)
        val v = cli("verify", "--n", "323", "--e", "43", "--stdin", "--signature", "206", input = bytes("БГУИР"))
        expect(v == Run(0, "VALID", ""))
        expect(cli("verify", "--n", "323", "--e", "43", "--text", "БРУИР", "--signature", "206") == Run(1, "INVALID", ""))
        expect(cli("hash", "--n", "323", "--text", "").out == "100")
        val bad = listOf(
            arrayOf("unknown"), arrayOf("hash", "--n"), arrayOf("hash", "--n", "-1", "--text", "А"),
            arrayOf("hash", "--n", "323", "--text", "А", "--stdin"), arrayOf("hash", "--n", "323", "--n", "323", "--text", "А"),
            arrayOf("hash", "--n", "323", "--unknown", "x"), arrayOf("hash", "--n", "323"),
            arrayOf("keygen", "--bits", "9999999999999999999"),
            arrayOf("keygen", "--bits", "32", "--p", "17"),
            arrayOf("sign", "--private", "missing", "--p", "17", "--text", "А"),
            arrayOf("verify", "--n", "323", "--e", "43", "--signature", "323", "--text", "А"),
        )
        bad.forEach { args ->
            val r = cli(*args)
            expect(r.code == 2 && r.out.isEmpty() && r.err.startsWith("Ошибка:"))
        }
    }
    group("Файлы: отдельный открытый ключ, подпись и точные байты") {
        val dir = Files.createTempDirectory("lab3-tests-")
        try {
            val pub = dir.resolve("public.key").toString()
            val secret = dir.resolve("private.key").toString()
            exportKeys(key, pub, secret)
            expect(readPublic(pub) == key.publicKey && readPrivate(secret) == key)
            expect(!Files.readString(Path.of(pub)).contains("d="))
            val data = ByteArray(2048) { it.toByte() }
            val message = dir.resolve("сообщение.bin")
            val sig = dir.resolve("message.sig").toString()
            Files.write(message, data)
            expect(cli("sign", "--private", secret, "--input", message.toString(), "--encoding", "bytes", "--output", sig).code == 0)
            val command = arrayOf("verify", "--public", pub, "--input", message.toString(), "--signature-file", sig)
            expect(cli(*command) == Run(0, "VALID", ""))
            expect(Files.readAllBytes(message).contentEquals(data))
            expect(cli(*command, "--encoding", "bytes").code == 2)
            val saved = Files.readString(Path.of(sig))
            expect(cli("sign", "--private", secret, "--text", "БГУИР", "--output", sig).code == 2)
            expect(Files.readString(Path.of(sig)) == saved)
            rejects { exportKeys(key, pub, secret) }
            rejects { exportKeys(key, dir.resolve("same").toString(), dir.resolve("same").toString()) }
            expect(readPrivate(secret) == key)
            val otherPub = dir.resolve("other.key")
            writeNew(otherPub, publicText(KeyPair.create(bi(23), bi(29), bi(5)).publicKey))
            expect(cli("verify", "--public", otherPub.toString(), "--input", message.toString(), "--signature-file", sig).code == 1)
            val broken = dir.resolve("broken.key")
            Files.writeString(broken, publicText(key.publicKey) + "n=323\n")
            rejects { readPublic(broken.toString()) }
            Files.writeString(broken, privateText(key).replace("d=67", "d=68"))
            rejects { readPrivate(broken.toString()) }
            Files.writeString(broken, saved.replace("RSA-LAB3-SIGNATURE-V1", "RSA-LAB3-SIGNATURE-V2"))
            rejects { readSignature(broken.toString()) }
            Files.writeString(broken, saved.replace("s=", "unknown="))
            rejects { readSignature(broken.toString()) }
            val rollback = dir.resolve("rollback.key")
            expect(runCatching { exportKeys(key, dir.resolve("absent/public.key").toString(), rollback.toString()) }.isFailure)
            expect(!Files.exists(rollback))
            // При alphabet перевод строки отклоняется, в bytes он участвует в подписи.
            Files.write(message, bytes("БГУИР\r\n"))
            expect(cli("hash", "--n", "323", "--input", message.toString()).code == 2)
            expect(cli("hash", "--n", "323", "--input", message.toString(), "--encoding", "bytes").code == 0)
        } finally {
            Files.walk(dir).use { paths -> paths.sorted(Comparator.reverseOrder()).forEach(Files::delete) }
        }
    }
    group("Демонстрация и интерактивное меню, включая EOF") {
        val demo = cli("demo")
        expect(demo.code == 0 && "h(АВ)=305; h(АТ)=305" in demo.out)
        expect(cli().code == 0)
        val menu = cli(input = bytes("4\n\n\n\n\n\n1\nБГУИР\n0\n0\n"))
        expect(menu.code == 0 && "206" in menu.out && menu.err.isEmpty())
        expect(cli(input = bytes("9\n0\n")).err.contains("Выберите пункт"))
    }
    println("ИТОГО: $groups групп, $checks проверок, ошибок 0.")
}
