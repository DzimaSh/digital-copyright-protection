package lab2

import java.math.BigInteger
import java.security.SecureRandom

/** Открытый ключ обобщённой схемы Рабина из раздела 2.3 пособия. */
data class PublicKey(val n: BigInteger, val b: BigInteger) {
    init {
        require(n > FOUR && n.testBit(0) && n.bitLength() <= 4096) { "n должно быть нечётным, больше 4 и не длиннее 4096 бит." }
        require(b >= ZERO && b < n) { "Требуется 0 <= b < n." }
    }
}

/** Закрытый ключ с проверкой простоты и условий для извлечения корней. */
class PrivateKey(val p: BigInteger, val q: BigInteger, val b: BigInteger) {
    val public: PublicKey
    val bezout: Bezout

    init {
        require(p.bitLength() <= 4096 && q.bitLength() <= 4096) { "Слишком длинные множители." }
        require(p != q) { "p и q должны различаться." }
        require(listOf(p, q).all { it >= BigInteger.valueOf(3) && it.mod(FOUR) == BigInteger.valueOf(3) }) {
            "Требуется p = q = 3 (mod 4)."
        }
        require(p.isProbablePrime(100) && q.isProbablePrime(100)) { "p и q должны быть простыми (проверка с certainty=100)." }
        public = PublicKey(p * q, b)
        bezout = extendedGcd(p, q)
        check(bezout.gcd == ONE)
    }
}

/** Полный результат дешифрования числа, без произвольного выбора одного кандидата. */
data class Decryption(
    val discriminant: BigInteger,
    val rootP: BigInteger,
    val rootQ: BigInteger,
    val roots: List<BigInteger>,
    val messages: List<BigInteger>,
    val steps: List<String>,
)

/** Шифрование и извлечение всех решений уравнения m(m+b)=c mod n. */
object Rabin {
    fun encrypt(message: BigInteger, key: PublicKey): BigInteger {
        require(message >= ZERO && message < key.n) { "Блок сообщения должен лежать в [0, n-1]." }
        return (message * (message + key.b)).mod(key.n)
    }

    fun decrypt(cipher: BigInteger, key: PrivateKey, explain: Boolean = false): Decryption {
        val (n, b) = key.public
        require(cipher >= ZERO && cipher < n) { "Блок шифротекста должен лежать в [0, n-1]." }
        val steps = if (explain) mutableListOf<String>() else null
        val d = (b * b + FOUR * cipher).mod(n)
        steps?.add("c=$cipher; n=$n; b=$b; D=(b²+4c) mod n=$d")
        val s = powMod(d, (key.p + ONE) / FOUR, key.p, steps)
        val r = powMod(d, (key.q + ONE) / FOUR, key.q, steps)
        require((s * s).mod(key.p) == d.mod(key.p) && (r * r).mod(key.q) == d.mod(key.q)) {
            "D не является квадратным вычетом по p или q: допустимых сообщений нет."
        }
        val (gcd, yp, yq) = key.bezout
        check(gcd == ONE)
        if (explain) extendedGcd(key.p, key.q, steps)
        val a = yp * key.p * r
        val z = yq * key.q * s
        val roots = listOf(a + z, -(a + z), a - z, -(a - z)).map { it.mod(n) }.distinct()
        val inv2 = inverse(TWO, n)
        steps?.add("КТО: A=yp*p*r=$a; B=yq*q*s=$z; корни ±(A+B), ±(A-B) mod n")
        steps?.add("2^(-1) mod n=$inv2; 2*$inv2 mod n=${(TWO * inv2).mod(n)}")
        val messages = roots.map { root ->
            check((root * root).mod(n) == d)
            val message = ((root - b) * inv2).mod(n)
            check(encrypt(message, key.public) == cipher)
            steps?.add("d=$root -> m=(d-b)*2^(-1) mod n=$message; E(m)=$cipher: OK")
            message
        }.distinct().sorted()
        return Decryption(d, s, r, roots, messages, steps.orEmpty())
    }

    /** SecureRandom используется для простых множителей и публичного параметра b. */
    fun generate(bits: Int = 512, random: SecureRandom = SecureRandom()): PrivateKey {
        require(bits in 192..4096) { "Размер модуля --bits: от 192 до 4096 бит." }
        fun prime(size: Int): BigInteger {
            while (true) {
                val value = BigInteger.probablePrime(size, random)
                if (value.mod(FOUR) == BigInteger.valueOf(3)) return value
            }
        }
        while (true) {
            val p = prime(bits / 2)
            val q = prime(bits - bits / 2)
            val n = p * q
            if (p == q || n.bitLength() != bits) continue
            var b: BigInteger
            do { b = BigInteger(bits, random) } while (b >= n)
            return PrivateKey(p, q, b)
        }
    }
}
