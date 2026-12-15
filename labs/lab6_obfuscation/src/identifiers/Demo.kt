package lab3

import java.io.InputStream
import java.io.PrintStream
import java.math.BigInteger

fun f20(out: PrintStream) {
    out.println("ЛАБОРАТОРНАЯ №3. ВАРИАНТ 1. ЭЦП RSA")
    val v07 = mutableListOf<String>()
    val v20 = C02.f23(BigInteger.valueOf(17), BigInteger.valueOf(19), BigInteger.valueOf(43), v07)
    v07.forEach(out::println)
    val v11 = C04()
    val message = "БГУИР".toByteArray(Charsets.UTF_8)
    v07.clear()
    out.println("\n1. Подписание БГУИР; блоки: 2, 4, 21, 10, 18")
    val v12 = f05(message, v20, v11, v07)
    v07.forEach(out::println)
    out.println("\n2. Проверка подлинного сообщения")
    v07.clear()
    val v42 = f06(message, v12.v09, v20.f27, v11, v07)
    v07.forEach(out::println)
    check(v12.f04 == BigInteger.valueOf(93) && v12.v09 == BigInteger.valueOf(206) && v42.v13)
    out.println("\n3. Подмена сообщения: БРУИР")
    v07.clear()
    val v43 = f06("БРУИР".toByteArray(Charsets.UTF_8), v12.v09, v20.f27, v11, v07)
    v07.forEach(out::println)
    check(v43.f04 == BigInteger.valueOf(123) && !v43.v13)
    out.println("\n4. Подмена подписи: S=207")
    val v44 = f06(message, BigInteger.valueOf(207), v20.f27, v11)
    out.println("h(M)=${v44.f04}; S^e mod n=${v44.v10}; INVALID")
    check(!v44.v13)
    out.println("\n5. Коллизия учебного хеша: АВ и АТ")
    val first = "АВ".toByteArray(Charsets.UTF_8)
    val second = "АТ".toByteArray(Charsets.UTF_8)
    val v40 = f05(first, v20, v11)
    val v41 = f06(second, v40.v09, v20.f27, v11)
    out.println("h(АВ)=${v40.f04}; h(АТ)=${v41.f04}; S=${v40.v09}; ${if (v41.v13) "VALID" else "INVALID"}")
    check(v41.v13 && v40.f04 == BigInteger.valueOf(305))
    out.println("Совпадение хешей позволяет перенести подпись. Схема предназначена только для обучения.")
}

/** Небольшое меню использует тот же CLI и те же проверки, что и пакетный запуск. */
fun f21(v59: InputStream, out: PrintStream, err: PrintStream): Int {
    val v39 = v59.bufferedReader(Charsets.UTF_8)
    fun ask(label: String, default: String? = null): String? {
        out.print(if (default == null) "$label: " else "$label [$default]: ")
        out.flush()
        val v35 = v39.readLine() ?: return null
        return if (v35.isEmpty() && default != null) default else v35
    }
    fun keys(v47: Boolean): List<String>? {
        val v38 = if (v47) listOf("p" to "17", "q" to "19", "e" to "43") else listOf("n" to "323", "e" to "43")
        return v38.flatMap { (name, value) -> listOf("--$name", ask(name, value) ?: return null) }
    }
    out.println("ЭЦП RSA — лабораторная №3, вариант 1. Учебная схема.")
    while (true) {
        out.println("\n1 — демонстрация; 2 — ключи; 3 — хеш; 4 — подписать; 5 — проверить; 6 — справка; 0 — выход")
        val v36 = ask("Выбор") ?: return 0
        if (v36 == "0") return 0
        if (v36 == "1") {
            f20(out)
            continue
        }
        if (v36 == "6") {
            out.println(K03)
            continue
        }
        val v33 = when (v36) {
            "2" -> "keygen"
            "3" -> "hash"
            "4" -> "sign"
            "5" -> "verify"
            else -> {
                err.println("Выберите пункт 0..6.")
                continue
            }
        }
        val v60 = mutableListOf(v33)
        if (v33 == "hash") {
            v60 += listOf("--n", ask("n", "323") ?: return 0)
        } else {
            v60 += keys(v33 != "verify") ?: return 0
        }
        if (v33 != "keygen") {
            v60 += listOf("--encoding", ask("Кодирование alphabet или bytes", "alphabet") ?: return 0)
            v60 += listOf("--h0", ask("H0", "100") ?: return 0)
            val v37 = ask("Источник: 1 — текст, 2 — файл", "1") ?: return 0
            if (v37 !in setOf("1", "2")) {
                err.println("Источник должен быть 1 или 2.")
                continue
            }
            v60 += listOf(if (v37 == "2") "--input" else "--text", ask(if (v37 == "2") "Путь" else "Сообщение") ?: return 0)
            if (v33 == "verify") v60 += listOf("--signature", ask("S", "206") ?: return 0)
        }
        val explain = ask("Показать шаги? 1 — да, 0 — нет", "1") ?: return 0
        if (explain == "1") v60 += "--explain"
        f22(v60.toTypedArray(), InputStream.nullInputStream(), out, err)
        out.println()
    }
}
