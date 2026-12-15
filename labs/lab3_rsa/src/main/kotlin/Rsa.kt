package lab3

import java.math.BigInteger
import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction
import java.security.SecureRandom

const val ALPHABET = "АБВГДЕЁЖЗИЙКЛМНОПРСТУФХЦЧШЩЪЫЬЭЮЯ"
const val MAX_BITS = 4096
const val MAX_INPUT = 16 * 1024 * 1024

/** Открытый ключ проверяющего. Факторизация n для проверки подписи не нужна. */
data class PublicKey(val n: BigInteger, val e: BigInteger) {
    init {
        require(n > BigInteger.valueOf(3) && n.testBit(0)) { "n должен быть нечётным и больше 3." }
        require(n.bitLength() <= MAX_BITS) { "Допускается модуль до $MAX_BITS бит." }
        require(e > ONE && e < n && e.testBit(0)) { "Нужна нечётная экспонента 1 < e < n." }
    }
}

/** Учебная ключевая пара. p, q и d нельзя передавать проверяющему. */
@ConsistentCopyVisibility
data class KeyPair private constructor(
    val p: BigInteger,
    val q: BigInteger,
    val publicKey: PublicKey,
    val phi: BigInteger,
    val d: BigInteger,
) {
    companion object {
        fun create(p: BigInteger, q: BigInteger, e: BigInteger, trace: MutableList<String>? = null): KeyPair {
            require(p.bitLength() + q.bitLength() <= MAX_BITS + 1) { "Слишком большие p и q." }
            require(p > TWO && q > TWO && p.isProbablePrime(100) && q.isProbablePrime(100)) {
                "p и q должны быть нечётными простыми числами (проверка с certainty=100)."
            }
            require(p != q) { "p и q должны различаться." }
            val n = p * q
            val phi = (p - ONE) * (q - ONE)
            require(e > ONE && e < phi) { "Открытая экспонента должна удовлетворять 1 < e < φ(n)." }
            val d = inverse(e, phi, trace)
            val publicKey = PublicKey(n, e)
            trace?.add("n = p*q = $n; φ(n) = (p-1)*(q-1) = $phi")
            trace?.add("d = $d; e*d mod φ(n) = ${(e * d).mod(phi)}")
            return KeyPair(p, q, publicKey, phi, d)
        }

        /** SecureRandom используется только для генерации; вся схема остаётся учебной. */
        fun generate(bits: Int): KeyPair {
            require(bits in 32..MAX_BITS) { "Размер модуля должен быть от 32 до $MAX_BITS бит." }
            val random = SecureRandom()
            val e = BigInteger.valueOf(65537)
            while (true) {
                val p = BigInteger.probablePrime(bits / 2, random)
                val q = BigInteger.probablePrime(bits - bits / 2, random)
                if (p == q || (p * q).bitLength() != bits) continue
                val phi = (p - ONE) * (q - ONE)
                if (extendedGcd(e, phi).gcd == ONE) return create(p, q, e)
            }
        }
    }
}

/** Представление блоков: номера 33 русских букв либо исходные байты 0..255. */
enum class Encoding(val id: String) {
    ALPHABET33("alphabet"),
    BYTES("bytes"),
    ;

    companion object {
        fun parse(value: String): Encoding = entries.singleOrNull { it.id == value }
            ?: throw IllegalArgumentException("Кодирование: alphabet или bytes.")
    }
}

data class HashParameters(val encoding: Encoding = Encoding.ALPHABET33, val h0: BigInteger = BigInteger.valueOf(100))

fun strictUtf8(data: ByteArray): String = Charsets.UTF_8.newDecoder()
    .onMalformedInput(CodingErrorAction.REPORT)
    .onUnmappableCharacter(CodingErrorAction.REPORT)
    .decode(ByteBuffer.wrap(data)).toString()

fun blocks(data: ByteArray, encoding: Encoding): IntArray {
    require(data.size <= MAX_INPUT) { "Вход ограничен 16 МиБ." }
    if (encoding == Encoding.BYTES) return IntArray(data.size) { data[it].toInt() and 255 }
    val points = strictUtf8(data).codePoints().toArray()
    return IntArray(points.size) { index ->
        val value = if (points[index] <= Char.MAX_VALUE.code) ALPHABET.indexOf(points[index].toChar()) + 1 else 0
        require(value > 0) {
            "Блок ${index + 1}: в alphabet допустимы только А..Я и Ё в верхнем регистре. Для других данных выберите bytes."
        }
        value
    }
}

/** Формула (3.2) пособия: H_i = (H_(i-1) + m_i)^2 mod n. */
fun hash(data: ByteArray, n: BigInteger, parameters: HashParameters, trace: MutableList<String>? = null): BigInteger {
    require(n > ONE) { "Модуль хеширования должен быть больше 1." }
    require(n.bitLength() <= MAX_BITS) { "Допускается модуль до $MAX_BITS бит." }
    require(parameters.h0 >= ZERO && parameters.h0 < n) { "Начальное значение должно удовлетворять 0 <= H0 < n." }
    val message = blocks(data, parameters.encoding)
    if (trace != null) {
        require(message.size <= 128 && n.bitLength() <= 256) { "Трассировка: до 128 блоков и модуль до 256 бит." }
    }
    var state = parameters.h0
    trace?.add("Кодирование: ${parameters.encoding.id}; H0 = $state; n = $n")
    message.forEachIndexed { index, value ->
        val sum = state + BigInteger.valueOf(value.toLong())
        val next = (sum * sum).mod(n)
        trace?.add("H${index + 1} = ($state + $value)^2 mod $n = $next")
        state = next
    }
    trace?.add("h(M) = $state (${message.size} блоков)")
    return state
}

data class Signed(val hash: BigInteger, val signature: BigInteger)
data class Verified(val hash: BigInteger, val recovered: BigInteger) {
    val valid: Boolean get() = hash == recovered
}

fun sign(data: ByteArray, key: KeyPair, parameters: HashParameters, trace: MutableList<String>? = null): Signed {
    val digest = hash(data, key.publicKey.n, parameters, trace)
    val signature = powMod(digest, key.d, key.publicKey.n, trace)
    trace?.add("Подпись S = h(M)^d mod n = $signature")
    return Signed(digest, signature)
}

fun verify(
    data: ByteArray,
    signature: BigInteger,
    key: PublicKey,
    parameters: HashParameters,
    trace: MutableList<String>? = null,
): Verified {
    require(signature >= ZERO && signature < key.n) { "Подпись должна удовлетворять 0 <= S < n." }
    val digest = hash(data, key.n, parameters, trace)
    val recovered = powMod(signature, key.e, key.n, trace)
    val result = Verified(digest, recovered)
    trace?.add("h(M') = $digest; S^e mod n = $recovered; ${if (result.valid) "VALID" else "INVALID"}")
    return result
}
