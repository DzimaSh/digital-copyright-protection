package lab3

import java.math.BigInteger
import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction
import java.security.SecureRandom

const val K00 = "АБВГДЕЁЖЗИЙКЛМНОПРСТУФХЦЧШЩЪЫЬЭЮЯ"
const val K01 = 4096
const val K02 = 16 * 1024 * 1024

/** Открытый ключ проверяющего. Факторизация n для проверки подписи не нужна. */
data class C01(val n: BigInteger, val e: BigInteger) {
    init {
        require(n > BigInteger.valueOf(3) && n.testBit(0)) { "n должен быть нечётным и больше 3." }
        require(n.bitLength() <= K01) { "Допускается модуль до $K01 бит." }
        require(e > ONE && e < n && e.testBit(0)) { "Нужна нечётная экспонента 1 < e < n." }
    }
}

/** Учебная ключевая пара. p, q и d нельзя передавать проверяющему. */
@ConsistentCopyVisibility
data class C02 private constructor(
    val p: BigInteger,
    val q: BigInteger,
    val f27: C01,
    val v16: BigInteger,
    val d: BigInteger,
) {
    companion object {
        fun f23(p: BigInteger, q: BigInteger, e: BigInteger, v07: MutableList<String>? = null): C02 {
            require(p.bitLength() + q.bitLength() <= K01 + 1) { "Слишком большие p и q." }
            require(p > TWO && q > TWO && p.isProbablePrime(100) && q.isProbablePrime(100)) {
                "p и q должны быть нечётными простыми числами (проверка с certainty=100)."
            }
            require(p != q) { "p и q должны различаться." }
            val n = p * q
            val v16 = (p - ONE) * (q - ONE)
            require(e > ONE && e < v16) { "Открытая экспонента должна удовлетворять 1 < e < φ(n)." }
            val d = f01(e, v16, v07)
            val f27 = C01(n, e)
            v07?.add("n = p*q = $n; φ(n) = (p-1)*(q-1) = $v16")
            v07?.add("d = $d; e*d mod φ(n) = ${(e * d).mod(v16)}")
            return C02(p, q, f27, v16, d)
        }

        /** SecureRandom используется только для генерации; вся схема остаётся учебной. */
        fun f24(v30: Int): C02 {
            require(v30 in 32..K01) { "Размер модуля должен быть от 32 до $K01 бит." }
            val v58 = SecureRandom()
            val e = BigInteger.valueOf(65537)
            while (true) {
                val p = BigInteger.probablePrime(v30 / 2, v58)
                val q = BigInteger.probablePrime(v30 - v30 / 2, v58)
                if (p == q || (p * q).bitLength() != v30) continue
                val v16 = (p - ONE) * (q - ONE)
                if (f00(e, v16).gcd == ONE) return f23(p, q, e)
            }
        }
    }
}

/** Представление блоков: номера 33 русских букв либо исходные байты 0..255. */
enum class C03(val id: String) {
    K04("alphabet"),
    K05("bytes"),
    ;

    companion object {
        fun f25(value: String): C03 = entries.singleOrNull { it.id == value }
            ?: throw IllegalArgumentException("Кодирование: alphabet или bytes.")
    }
}

data class C04(val v14: C03 = C03.K04, val v15: BigInteger = BigInteger.valueOf(100))

fun f07(data: ByteArray): String = Charsets.UTF_8.newDecoder()
    .onMalformedInput(CodingErrorAction.REPORT)
    .onUnmappableCharacter(CodingErrorAction.REPORT)
    .decode(ByteBuffer.wrap(data)).toString()

fun f03(data: ByteArray, v14: C03): IntArray {
    require(data.size <= K02) { "Вход ограничен 16 МиБ." }
    if (v14 == C03.K05) return IntArray(data.size) { data[it].toInt() and 255 }
    val v29 = f07(data).codePoints().toArray()
    return IntArray(v29.size) { v28 ->
        val value = if (v29[v28] <= Char.MAX_VALUE.code) K00.indexOf(v29[v28].toChar()) + 1 else 0
        require(value > 0) {
            "Блок ${v28 + 1}: в alphabet допустимы только А..Я и Ё в верхнем регистре. Для других данных выберите bytes."
        }
        value
    }
}

/** Формула (3.2) пособия: H_i = (H_(i-1) + m_i)^2 mod n. */
fun f04(data: ByteArray, n: BigInteger, v11: C04, v07: MutableList<String>? = null): BigInteger {
    require(n > ONE) { "Модуль хеширования должен быть больше 1." }
    require(n.bitLength() <= K01) { "Допускается модуль до $K01 бит." }
    require(v11.v15 >= ZERO && v11.v15 < n) { "Начальное значение должно удовлетворять 0 <= H0 < n." }
    val message = f03(data, v11.v14)
    if (v07 != null) {
        require(message.size <= 128 && n.bitLength() <= 256) { "Трассировка: до 128 блоков и модуль до 256 бит." }
    }
    var v17 = v11.v15
    v07?.add("Кодирование: ${v11.v14.id}; H0 = $v17; n = $n")
    message.forEachIndexed { v28, value ->
        val v19 = v17 + BigInteger.valueOf(value.toLong())
        val v18 = (v19 * v19).mod(n)
        v07?.add("H${v28 + 1} = ($v17 + $value)^2 mod $n = $v18")
        v17 = v18
    }
    v07?.add("h(M) = $v17 (${message.size} блоков)")
    return v17
}

data class C05(val f04: BigInteger, val v09: BigInteger)
data class C06(val f04: BigInteger, val v10: BigInteger) {
    val v13: Boolean get() = f04 == v10
}

fun f05(data: ByteArray, v20: C02, v11: C04, v07: MutableList<String>? = null): C05 {
    val v08 = f04(data, v20.f27.n, v11, v07)
    val v09 = f02(v08, v20.d, v20.f27.n, v07)
    v07?.add("Подпись S = h(M)^d mod n = $v09")
    return C05(v08, v09)
}

fun f06(
    data: ByteArray,
    v09: BigInteger,
    v20: C01,
    v11: C04,
    v07: MutableList<String>? = null,
): C06 {
    require(v09 >= ZERO && v09 < v20.n) { "Подпись должна удовлетворять 0 <= S < n." }
    val v08 = f04(data, v20.n, v11, v07)
    val v10 = f02(v09, v20.e, v20.n, v07)
    val v03 = C06(v08, v10)
    v07?.add("h(M') = $v08; S^e mod n = $v10; ${if (v03.v13) "VALID" else "INVALID"}")
    return v03
}
