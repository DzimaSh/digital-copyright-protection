package lab3

import java.io.InputStream
import java.io.PrintStream
import java.math.BigInteger

fun demo(out: PrintStream) {
    out.println("ЛАБОРАТОРНАЯ №3. ВАРИАНТ 1. ЭЦП RSA")
    val trace = mutableListOf<String>()
    val key = KeyPair.create(BigInteger.valueOf(17), BigInteger.valueOf(19), BigInteger.valueOf(43), trace)
    trace.forEach(out::println)
    val parameters = HashParameters()
    val message = "БГУИР".toByteArray(Charsets.UTF_8)
    trace.clear()
    out.println("\n1. Подписание БГУИР; блоки: 2, 4, 21, 10, 18")
    val signed = sign(message, key, parameters, trace)
    trace.forEach(out::println)
    out.println("\n2. Проверка подлинного сообщения")
    trace.clear()
    val original = verify(message, signed.signature, key.publicKey, parameters, trace)
    trace.forEach(out::println)
    check(signed.hash == BigInteger.valueOf(93) && signed.signature == BigInteger.valueOf(206) && original.valid)
    out.println("\n3. Подмена сообщения: БРУИР")
    trace.clear()
    val changed = verify("БРУИР".toByteArray(Charsets.UTF_8), signed.signature, key.publicKey, parameters, trace)
    trace.forEach(out::println)
    check(changed.hash == BigInteger.valueOf(123) && !changed.valid)
    out.println("\n4. Подмена подписи: S=207")
    val changedSignature = verify(message, BigInteger.valueOf(207), key.publicKey, parameters)
    out.println("h(M)=${changedSignature.hash}; S^e mod n=${changedSignature.recovered}; INVALID")
    check(!changedSignature.valid)
    out.println("\n5. Коллизия учебного хеша: АВ и АТ")
    val first = "АВ".toByteArray(Charsets.UTF_8)
    val second = "АТ".toByteArray(Charsets.UTF_8)
    val collision = sign(first, key, parameters)
    val accepted = verify(second, collision.signature, key.publicKey, parameters)
    out.println("h(АВ)=${collision.hash}; h(АТ)=${accepted.hash}; S=${collision.signature}; ${if (accepted.valid) "VALID" else "INVALID"}")
    check(accepted.valid && collision.hash == BigInteger.valueOf(305))
    out.println("Совпадение хешей позволяет перенести подпись. Схема предназначена только для обучения.")
}

/** Небольшое меню использует тот же CLI и те же проверки, что и пакетный запуск. */
fun menu(input: InputStream, out: PrintStream, err: PrintStream): Int {
    val reader = input.bufferedReader(Charsets.UTF_8)
    fun ask(label: String, default: String? = null): String? {
        out.print(if (default == null) "$label: " else "$label [$default]: ")
        out.flush()
        val answer = reader.readLine() ?: return null
        return if (answer.isEmpty() && default != null) default else answer
    }
    fun keys(secret: Boolean): List<String>? {
        val names = if (secret) listOf("p" to "17", "q" to "19", "e" to "43") else listOf("n" to "323", "e" to "43")
        return names.flatMap { (name, value) -> listOf("--$name", ask(name, value) ?: return null) }
    }
    out.println("ЭЦП RSA — лабораторная №3, вариант 1. Учебная схема.")
    while (true) {
        out.println("\n1 — демонстрация; 2 — ключи; 3 — хеш; 4 — подписать; 5 — проверить; 6 — справка; 0 — выход")
        val choice = ask("Выбор") ?: return 0
        if (choice == "0") return 0
        if (choice == "1") {
            demo(out)
            continue
        }
        if (choice == "6") {
            out.println(HELP)
            continue
        }
        val command = when (choice) {
            "2" -> "keygen"
            "3" -> "hash"
            "4" -> "sign"
            "5" -> "verify"
            else -> {
                err.println("Выберите пункт 0..6.")
                continue
            }
        }
        val args = mutableListOf(command)
        if (command == "hash") {
            args += listOf("--n", ask("n", "323") ?: return 0)
        } else {
            args += keys(command != "verify") ?: return 0
        }
        if (command != "keygen") {
            args += listOf("--encoding", ask("Кодирование alphabet или bytes", "alphabet") ?: return 0)
            args += listOf("--h0", ask("H0", "100") ?: return 0)
            val source = ask("Источник: 1 — текст, 2 — файл", "1") ?: return 0
            if (source !in setOf("1", "2")) {
                err.println("Источник должен быть 1 или 2.")
                continue
            }
            args += listOf(if (source == "2") "--input" else "--text", ask(if (source == "2") "Путь" else "Сообщение") ?: return 0)
            if (command == "verify") args += listOf("--signature", ask("S", "206") ?: return 0)
        }
        val explain = ask("Показать шаги? 1 — да, 0 — нет", "1") ?: return 0
        if (explain == "1") args += "--explain"
        execute(args.toTypedArray(), InputStream.nullInputStream(), out, err)
        out.println()
    }
}
