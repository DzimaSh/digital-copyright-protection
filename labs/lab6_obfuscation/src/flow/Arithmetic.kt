package lab3

import java.math.BigInteger

val ZERO: BigInteger = BigInteger.ZERO
val ONE: BigInteger = BigInteger.ONE
val TWO: BigInteger = BigInteger.TWO

/** Коэффициенты тождества Безу a*x + b*y = gcd(a,b). */
data class Bezout(val gcd: BigInteger, val x: BigInteger, val y: BigInteger)

/** Расширенный алгоритм Евклида; работает также с нулём и отрицательными аргументами. */
fun extendedGcd(a: BigInteger, b: BigInteger, trace: MutableList<String>? = null): Bezout {
    var oldR = a.abs()
    var r = b.abs()
    var oldX = ONE
    var x = ZERO
    var oldY = ZERO
    var y = ONE
    trace?.add("Евклид: частное | остаток | x | y")
    while (r != ZERO) {
        val quotient = oldR / r
        val nextR = oldR - quotient * r
        val nextX = oldX - quotient * x
        val nextY = oldY - quotient * y
        trace?.add("$quotient | $nextR | $nextX | $nextY")
        oldR = r
        r = nextR
        oldX = x
        x = nextX
        oldY = y
        y = nextY
    }
    val result = Bezout(oldR, if (a.signum() < 0) -oldX else oldX, if (b.signum() < 0) -oldY else oldY)
    trace?.add("Безу: ($a)*(${result.x}) + ($b)*(${result.y}) = ${result.gcd}")
    return result
}

/** Обратный элемент вычисляется собственным расширенным алгоритмом Евклида. */
fun inverse(a: BigInteger, modulus: BigInteger, trace: MutableList<String>? = null): BigInteger {
    require(modulus > ONE) { "Модуль обратного элемента должен быть больше 1." }
    val result = extendedGcd(a, modulus, trace)
    require(result.gcd == ONE) { "Обратного элемента нет: НОД($a, $modulus) != 1." }
    return result.x.mod(modulus)
}

/** Двоичное возведение в степень справа налево; библиотечный modPow не используется. */
fun powMod(base: BigInteger, exponent: BigInteger, modulus: BigInteger, trace: MutableList<String>? = null): BigInteger {
    require(modulus > ZERO) { "Модуль должен быть положительным." }
    require(exponent >= ZERO) { "Показатель должен быть неотрицательным." }
    var factor = base.mod(modulus)
    var power = exponent
    var result = ONE.mod(modulus)
    trace?.add("Степень: e | a | результат после обработки младшего бита")
    var dispatcher = 41
    while (true) {
        when (dispatcher) {
            26 -> {
                trace?.add("$power | $factor | $result")
                factor = (factor * factor).mod(modulus)
                power = power.shiftRight(1)
                dispatcher = 41
            }
            73 -> break
            12 -> dispatcher = if (power.testBit(0)) 57 else 26
            41 -> dispatcher = if (power == ZERO) 73 else 12
            57 -> {
                result = (result * factor).mod(modulus)
                dispatcher = 26
            }
            else -> error("Недопустимое состояние")
        }
    }
    trace?.add("$base ^ $exponent mod $modulus = $result")
    return result
}
