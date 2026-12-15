package lab1

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.PrintStream
import java.nio.file.Files
import kotlin.random.Random

private var checks = 0

private fun equal(expected: Any?, actual: Any?) {
    checks++
    check(expected == actual) { "Ожидалось <$expected>, получено <$actual>" }
}

private fun invalid(block: () -> Unit) {
    checks++
    try {
        block()
    } catch (_: IllegalArgumentException) {
        return
    }
    error("Ожидалась ошибка валидации.")
}

private data class RunResult(val code: Int, val output: String, val error: String)

private fun cli(vararg args: String, input: String = ""): RunResult {
    val out = ByteArrayOutputStream()
    val err = ByteArrayOutputStream()
    val code = Cli.run(
        arrayOf(*args),
        ByteArrayInputStream(input.toByteArray(Charsets.UTF_8)),
        PrintStream(out, true, "UTF-8"),
        PrintStream(err, true, "UTF-8"),
    )
    return RunResult(code, out.toString("UTF-8"), err.toString("UTF-8"))
}

fun main() {
    val suites = linkedMapOf<String, () -> Unit>(
        "Эталонные шифротексты из пособия" to {
            val plain = "ЭТОЛАБОРАТОРНАЯРАБОТАПОКИОКИ"
            equal("ЭОНОИТБРРАБТКООААОЯААОКЛТРПИ", Ciphers.rail(plain, 4).text)
            equal(plain, Ciphers.rail("ЭОНОИТБРРАБТКООААОЯААОКЛТРПИ", 4, true).text)
            equal("ААОООЯКООЭНИББЛРИТАОРТААТПРК", Ciphers.columnar(plain, "КРИПТОГРАФИЯ").text)
            equal(plain, Ciphers.columnar("ААОООЯКООЭНИББЛРИТАОРТААТПРК", "КРИПТОГРАФИЯ", true).text)
            equal("КИРЯРПЭОАИТОАОТКОЛТОБАОБААНР", Ciphers.doubleColumnar(plain, "КРИПТОГРАФИЯ", "ШИФРОВАНИЕ").text)
            equal(plain, Ciphers.doubleColumnar("КИРЯРПЭОАИТОАОТКОЛТОБАОБААНР", "КРИПТОГРАФИЯ", "ШИФРОВАНИЕ", true).text)
            equal("ШВСОТТГИАЕФДЕРКБ", Ciphers.grille("ШИФРОТЕКСТАБВГДЕ").text)
            equal("ШИФРОТЕКСТАБВГДЕ", Ciphers.grille("ШВСОТТГИАЕФДЕРКБ", decrypt = true).text)
        },
        "Независимые малые примеры" to {
            equal("AEIBDFHCG", Ciphers.rail("ABCDEFGHI", 3).text)
            equal("BEHCFADG", Ciphers.columnar("ABCDEFGH", "CAB").text)
            // A,B,C,D: (1,1),(2,4),(3,3),(4,2); E,F,G,H: (1,4),(2,1),(3,2),(4,3).
            equal("AMIEFJNBKGCOPDHL", Ciphers.grille("ABCDEFGHIJKLMNOP").text)
            equal("ABDC", Ciphers.grille("ABCD", 2, listOf(Cell(0, 0))).text)
        },
        "Алфавит, Ё и повторяющиеся буквы ключа" to {
            equal(listOf(8, 6, 2, 10, 0, 5, 3, 1, 7, 4, 9, 11), Ciphers.columnOrder("КРИПТОГРАФИЯ"))
            equal(listOf(0, 3, 1, 2), Ciphers.columnOrder("ЕЁЖЕ"))
            equal(listOf(1, 3, 5, 0, 2, 4), Ciphers.columnOrder("banana"))
            for (key in listOf("", "BAD1", "КA", "KEY WORD", "ß", "é")) invalid { Ciphers.columnOrder(key) }
        },
        "Обратимость и частоты символов: длины 0..128" to {
            val random = Random(42)
            val alphabet = symbols("аAё🙂 \n\r\tХ\u0000e\u0301")
            for (length in 0..128) {
                val text = List(length) { alphabet.random(random) }.joinToString("")
                val algorithms: List<(String, Boolean) -> CipherResult> = listOf(
                    { t, d -> Ciphers.rail(t, 2, d) },
                    { t, d -> Ciphers.rail(t, 7, d) },
                    { t, d -> Ciphers.rail(t, Int.MAX_VALUE, d) },
                    { t, d -> Ciphers.columnar(t, "А", d) },
                    { t, d -> Ciphers.columnar(t, "БАНАН", d) },
                    { t, d -> Ciphers.doubleColumnar(t, "KEY", "БАНАН", d) },
                )
                for (cipher in algorithms) {
                    val encrypted = cipher(text, false).text
                    equal(symbols(text).groupingBy { it }.eachCount(), symbols(encrypted).groupingBy { it }.eachCount())
                    equal(text, cipher(encrypted, true).text)
                }
                val encrypted = Ciphers.grille(text).text
                equal(text, Ciphers.grille(encrypted, decrypt = true, length = length).text)
                equal(
                    symbols(text + "Х".repeat((16 - length % 16) % 16)).groupingBy {
                        it
                    }.eachCount(),
                    symbols(encrypted).groupingBy { it }.eachCount(),
                )
            }
        },
        "Решетка: орбиты, повороты и дополнение" to {
            equal((0..15).toList(), Ciphers.grilleRoute(4, Ciphers.defaultHoles).sorted())
            equal(Ciphers.grille("ABCDEFGHIJKLMNOP").text, Ciphers.grille("ABCDEFGHIJKLMNOP", holes = Ciphers.defaultHoles.reversed()).text)
            equal("ХХХ", Ciphers.grille(Ciphers.grille("ХХХ").text, decrypt = true, length = 3).text)
            equal("Х".repeat(16), Ciphers.grille(Ciphers.grille("ХХХ").text, decrypt = true).text)
            equal("🙂Х", Ciphers.grille(Ciphers.grille("🙂Х", pad = "🙂").text, decrypt = true, pad = "🙂", length = 2).text)
            invalid { Ciphers.grilleRoute(3, listOf(Cell(0, 0))) }
            invalid { Ciphers.grilleRoute(4, List(4) { Cell(0, 0) }) }
            invalid { Ciphers.grilleRoute(4, listOf(Cell(0, 0), Cell(0, 3), Cell(3, 0), Cell(3, 3))) }
            invalid { Ciphers.grilleRoute(4, Ciphers.defaultHoles.dropLast(1) + Cell(4, 1)) }
            invalid { Ciphers.grille("ABC", decrypt = true) }
            invalid { Ciphers.grille("A", pad = "XX") }
            invalid { Ciphers.grille("A", length = 1) }
            for (length in listOf(-1, 0, 1, 17, Int.MAX_VALUE)) {
                invalid { Ciphers.grille("A".repeat(16), decrypt = true, length = length) }
            }
        },
        "Большие тексты без трассировки" to {
            val text = "Текст🙂! ".repeat(5000)
            equal(text, Ciphers.rail(Ciphers.rail(text, 8).text, 8, true).text)
            equal(text, Ciphers.columnar(Ciphers.columnar(text, "ПЕРЕСТАНОВКА").text, "ПЕРЕСТАНОВКА", true).text)
            equal(text, Ciphers.grille(Ciphers.grille(text).text, decrypt = true, length = symbols(text).size).text)
        },
        "CLI: точный конвейер UTF-8 и stderr" to {
            val text = "Привет, мир!\r\n\tЁ🙂 Х "
            val encrypted = cli("encrypt", "columnar", "--key", "КЛЮЧ", "--stdin", "--explain", input = text)
            equal(0, encrypted.code)
            equal(true, encrypted.error.contains("Таблица"))
            val decrypted = cli("decrypt", "columnar", "--key", "КЛЮЧ", "--stdin", input = encrypted.output)
            equal(0, decrypted.code)
            equal(text, decrypted.output)
            equal("", decrypted.error)
        },
        "CLI: файлы и запрет перезаписи" to {
            val dir = Files.createTempDirectory("lab1-test-")
            val original = dir.resolve("source.txt")
            val encrypted = dir.resolve("encrypted.txt")
            val restored = dir.resolve("restored.txt")
            try {
                val text = "Привет\r\nХ🙂\t "
                Files.writeString(original, text)
                equal(0, cli("encrypt", "rail", "--rails", "4", "--input", original.toString(), "--output", encrypted.toString()).code)
                equal(0, cli("decrypt", "rail", "--rails", "4", "--input", encrypted.toString(), "--output", restored.toString()).code)
                equal(text, Files.readString(restored))
                equal(2, cli("encrypt", "rail", "--rails", "4", "--text", "overwrite", "--output", original.toString()).code)
                equal(text, Files.readString(original))
                Files.write(original, byteArrayOf(0xC3.toByte(), 0x28))
                equal(2, cli("encrypt", "rail", "--rails", "4", "--input", original.toString()).code)
            } finally {
                listOf(original, encrypted, restored, dir).forEach { Files.deleteIfExists(it) }
            }
        },
        "CLI: неверные параметры" to {
            val cases = listOf(
                arrayOf("encrypt", "rail", "--rails", "1", "--text", "ABC"),
                arrayOf("encrypt", "columnar", "--key", "BAD1", "--text", "ABC"),
                arrayOf("decrypt", "grille", "--text", "ABC"),
                arrayOf("encrypt", "grille", "--text", "ABC", "--holes", "1,2,3"),
                arrayOf("encrypt", "grille", "--text", "ABC", "--size", "2"),
                arrayOf("encrypt", "rail", "--rails", "2", "--text", "A".repeat(201), "--explain"),
                arrayOf("encrypt", "rail", "--rails", "2", "--text", "A", "--text", "B"),
                arrayOf("encrypt", "rail", "--rails", "2", "--text", "A", "--stdin"),
                arrayOf("decrypt", "rail", "--rails", "2", "--text", "A", "--normalize"),
                arrayOf("encrypt", "rail", "--text", "ABC"),
            )
            for (args in cases) {
                val result = cli(*args)
                equal(2, result.code)
                equal("", result.output)
                equal(true, result.error.startsWith("Ошибка"))
            }
        },
        "Демонстрация, меню и нормализация" to {
            val demo = cli("demo")
            equal(0, demo.code)
            equal(4, Regex("D\\(E\\(M\\)\\) = M: OK").findAll(demo.output).count())
            equal(true, cli(input = "2\nrail\n3\nABCDEFGHI\n0\n").output.contains("AEIBDFHCG"))
            equal(0, cli(input = "").code)
            equal("ЭТОЛАБОРАТОРНАЯРАБОТАПОКИОКИ", normalize("Это лабораторная работа по КиОКИ"))
            equal("ЁЖ,КОТ!", normalize("Ёж,\n кот!"))
            equal("AEIBDFHCG", cli("encrypt", "rail", "--rails", "3", "--normalize", "--text", "abc def ghi").output)
            equal(Ciphers.rail("--help", 3).text, cli("encrypt", "rail", "--rails", "3", "--text", "--help").output)
            equal(true, cli("encrypt", "rail", "--help").output.contains("Методы и ключи"))
        },
    )
    for ((name, suite) in suites) {
        suite()
        println("OK — $name")
    }
    println("ИТОГО: ${suites.size} групп тестов, $checks проверок, ошибок 0.")
}
