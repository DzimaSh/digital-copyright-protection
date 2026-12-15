package lab1

import java.util.Locale

/** Результат преобразования и необязательная учебная трассировка. */
data class CipherResult(val text: String, val steps: List<String> = emptyList())

/** Координаты отверстия; внутри программы индексы начинаются с нуля. */
data class Cell(val row: Int, val column: Int)

/** Символом считается Unicode code point, а не отдельная половина UTF-16 пары. */
fun symbols(text: String): List<String> = text.codePoints().toArray().map { String(Character.toChars(it)) }

/** Явная подготовка текста как в примерах пособия; исходное оформление теряется. */
fun normalize(text: String): String = text.uppercase(Locale.ROOT).filterNot { it.isWhitespace() }

/** Безопасное отображение пробелов и управляющих символов в трассировке. */
fun visible(text: String): String = symbols(text).joinToString("") {
    when (it) {
        " " -> "␠"
        "\n" -> "\\n"
        "\r" -> "\\r"
        "\t" -> "\\t"
        else -> if (Character.isISOControl(it.codePointAt(0))) {
            "\\u%04x".format(it.codePointAt(0))
        } else {
            it
        }
    }
}

private fun table(rows: List<List<String>>): String = rows.joinToString("\n") { row ->
    row.joinToString(" | ") { if (it.isEmpty()) "·" else visible(it) }
}

/** Применяет порядок чтения; обратная операция раскладывает символы по исходным местам. */
private fun permute(source: List<String>, order: List<Int>, decrypt: Boolean): List<String> {
    if (!decrypt) return order.map { source[it] }
    val restored = MutableList(source.size) { "" }
    order.forEachIndexed { index, position -> restored[position] = source[index] }
    return restored
}

/** Учебные шифры перестановки из раздела 1.1 методического пособия. */
object Ciphers {
    private const val RUSSIAN = "АБВГДЕЁЖЗИЙКЛМНОПРСТУФХЦЧШЩЪЫЬЭЮЯ"
    private const val LATIN = "ABCDEFGHIJKLMNOPQRSTUVWXYZ"
    val defaultHoles: List<Cell> = listOf(Cell(0, 0), Cell(1, 3), Cell(2, 2), Cell(3, 1))

    /** Зигзаг начинается с верхней строки и движется вниз; шифротекст читается по строкам. */
    fun rail(text: String, rails: Int, decrypt: Boolean = false, explain: Boolean = false): CipherResult {
        require(rails >= 2) { "Высота изгороди должна быть не меньше 2." }
        val source = symbols(text)
        val period = 2L * (rails - 1)
        val route = source.indices.map { index ->
            val position = index % period
            minOf(position, period - position).toInt()
        }
        val buckets = List(minOf(rails, source.size)) { mutableListOf<Int>() }
        route.forEachIndexed { index, row -> buckets[row].add(index) }
        val output = permute(source, buckets.flatten(), decrypt)
        val steps = if (explain) {
            val plain = if (decrypt) output else source
            listOf(
                "Высота: $rails; период зигзага: $period.",
                "Маршрут: ${route.joinToString(" ") { (it + 1).toString() }}",
                "Зигзаг открытого текста:\n" + table(
                    buckets.indices.map { row -> plain.indices.map { if (route[it] == row) plain[it] else "" } },
                ),
                if (decrypt) "Заполняем строки шифротекстом и читаем по зигзагу." else "Читаем строки сверху вниз.",
            )
        } else {
            emptyList()
        }
        return CipherResult(output.joinToString(""), steps)
    }

    /** Стабильная алфавитная сортировка; одинаковые буквы нумеруются слева направо. */
    fun columnOrder(key: String): List<Int> {
        require(key.isNotEmpty()) { "Ключевое слово не должно быть пустым." }
        // Проверяем до uppercase, чтобы не принимать символы с расширением вроде ß -> SS.
        val upper = key.map { it.uppercaseChar() }
        val alphabet = when {
            upper.all { it in RUSSIAN } -> RUSSIAN
            upper.all { it in LATIN } -> LATIN
            else -> throw IllegalArgumentException("Ключ: только русские или только латинские буквы без пробелов.")
        }
        return upper.indices.sortedWith(compareBy<Int> { alphabet.indexOf(upper[it]) }.thenBy { it })
    }

    /** Запись по строкам, чтение по столбцам; отсутствующие ячейки не дополняются. */
    fun columnar(text: String, key: String, decrypt: Boolean = false, explain: Boolean = false): CipherResult {
        val columns = columnOrder(key)
        val source = symbols(text)
        val width = key.length
        val order = columns.flatMap { column -> (column until source.size step width).toList() }
        val output = permute(source, order, decrypt)
        val steps = if (explain) {
            val ranks = IntArray(width)
            columns.forEachIndexed { rank, column -> ranks[column] = rank + 1 }
            val plain = if (decrypt) output else source
            val rows = plain.chunked(width).map { it + List(width - it.size) { "" } }
            listOf(
                "Ключ: ${key.uppercase(Locale.ROOT).toList().joinToString(" | ")}",
                "Ранги: ${ranks.joinToString(" | ")}",
                "Порядок столбцов: ${columns.joinToString(" → ") { (it + 1).toString() }}",
                "Длины столбцов: " + (0 until width).joinToString(", ") {
                    (source.size / width + if (it < source.size % width) 1 else 0).toString()
                },
                "Таблица открытого текста (· — пустая ячейка):\n${table(rows)}",
            ) + columns.map { column ->
                "Столбец ${column + 1}: " + (column until plain.size step width).joinToString("") { visible(plain[it]) }
            } + if (decrypt) "Восстанавливаем таблицу и читаем строки." else "Соединяем столбцы в порядке рангов."
        } else {
            emptyList()
        }
        return CipherResult(output.joinToString(""), steps)
    }

    /** При дешифровании порядок ключей обратный: сначала второй, затем первый. */
    fun doubleColumnar(text: String, key: String, key2: String, decrypt: Boolean = false, explain: Boolean = false): CipherResult {
        val keys = if (decrypt) listOf(key2, key) else listOf(key, key2)
        val first = columnar(text, keys[0], decrypt, explain)
        val second = columnar(first.text, keys[1], decrypt, explain)
        return CipherResult(
            second.text,
            if (explain) {
                listOf("Проход 1: ${keys[0]}") + first.steps +
                    listOf("Промежуточный текст: ${visible(first.text)}", "Проход 2: ${keys[1]}") + second.steps
            } else {
                emptyList()
            },
        )
    }

    /** Четная решетка; четыре поворота должны покрывать каждую ячейку ровно один раз. */
    fun grilleRoute(size: Int, holes: List<Cell>): List<Int> {
        require(size in 2..100 && size % 2 == 0) { "Размер решетки: четное число от 2 до 100." }
        require(holes.size == size * size / 4 && holes.distinct().size == holes.size) {
            "Нужно ровно N²/4 различных отверстий."
        }
        require(holes.all { it.row in 0 until size && it.column in 0 until size }) { "Отверстие вне решетки." }
        val route = mutableListOf<Int>()
        var current = holes
        repeat(4) {
            route += current.sortedWith(compareBy<Cell> { it.row }.thenBy { it.column }).map { it.row * size + it.column }
            current = current.map { Cell(it.column, size - 1 - it.row) }
        }
        require(route.distinct().size == size * size) { "Отверстия перекрываются при поворотах." }
        return route
    }

    /** Блоки N²; дополнение удаляется только по явно заданной исходной длине в code points. */
    fun grille(
        text: String,
        size: Int = 4,
        holes: List<Cell> = defaultHoles,
        decrypt: Boolean = false,
        pad: String = "Х",
        length: Int? = null,
        explain: Boolean = false,
    ): CipherResult {
        val route = grilleRoute(size, holes)
        require(symbols(pad).size == 1) { "Дополнение должно состоять из одного символа Unicode." }
        val source = symbols(text)
        val blockSize = size * size
        require(!decrypt || source.size % blockSize == 0) { "Длина шифротекста должна быть кратна N²." }
        if (length != null) {
            require(decrypt) { "--length применяется только при дешифровании." }
            require(length >= 0 && ((length.toLong() + blockSize - 1) / blockSize) * blockSize == source.size.toLong()) {
                "Исходная длина не соответствует числу блоков."
            }
        }
        val padded = if (decrypt) source else source + List((blockSize - source.size % blockSize) % blockSize) { pad }
        val steps = mutableListOf<String>()
        if (explain) {
            steps += "Решетка $size×$size; поворот по часовой стрелке. Координаты начинаются с 1."
            route.chunked(blockSize / 4).forEachIndexed { turn, cells ->
                steps += "Поворот ${turn * 90}°: " + cells.joinToString(", ") { "(${it / size + 1},${it % size + 1})" }
            }
            if (!decrypt) steps += "Исходная длина: ${source.size}; добавлено: ${padded.size - source.size}."
        }
        val output = padded.chunked(blockSize).flatMapIndexed { index, block ->
            // route — порядок записи через отверстия, поэтому направление permute обращено.
            val result = permute(block, route, !decrypt)
            if (explain) steps += "Блок ${index + 1}, таблица шифротекста:\n" + table((if (decrypt) block else result).chunked(size))
            result
        }
        val restored = if (decrypt && length != null) {
            require(output.drop(length).all { it == pad }) { "Дополнение не совпадает: проверьте ключ, длину и --pad." }
            output.take(length)
        } else {
            output
        }
        if (explain) steps += if (decrypt) "Читаем через отверстия в порядке поворотов." else "Читаем таблицу по строкам."
        return CipherResult(restored.joinToString(""), steps)
    }
}
