package lab2

import java.math.BigInteger

val ZERO: BigInteger = BigInteger.ZERO
val ONE: BigInteger = BigInteger.ONE
val TWO: BigInteger = BigInteger.TWO
val FOUR: BigInteger = BigInteger.valueOf(4)

/** Коэффициенты тождества Безу: a*x + b*y = gcd(a,b). */
data class Bezout(val gcd: BigInteger, val x: BigInteger, val y: BigInteger)

/** Учебная реализация расширенного алгоритма Евклида, включая нулевые и отрицательные аргументы. */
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
    val result = Bezout(oldR, oldX * BigInteger.valueOf(a.signum().toLong()), oldY * BigInteger.valueOf(b.signum().toLong()))
    trace?.add("Безу: ($a)*(${result.x}) + ($b)*(${result.y}) = ${result.gcd}")
    return result
}

/** Мультипликативная инверсия через собственный расширенный алгоритм Евклида. */
fun inverse(a: BigInteger, modulus: BigInteger): BigInteger {
    require(modulus > ONE) { "Модуль обратного элемента должен быть больше 1." }
    val result = extendedGcd(a, modulus)
    require(result.gcd == ONE) { "Обратный элемент не существует: НОД($a, $modulus) != 1." }
    return result.x.mod(modulus)
}

/** Двоичное возведение в степень справа налево; modPow намеренно не используется. */
fun powMod(base: BigInteger, exponent: BigInteger, modulus: BigInteger, trace: MutableList<String>? = null): BigInteger {
    require(modulus > ZERO) { "Модуль должен быть положительным." }
    require(exponent >= ZERO) { "Показатель степени должен быть неотрицательным." }
    var factor = base.mod(modulus)
    var power = exponent
    var result = ONE.mod(modulus)
    trace?.add("Степень: e | a | результат после обработки младшего бита")
    while (power != ZERO) {
        if (power.testBit(0)) result = (result * factor).mod(modulus)
        trace?.add("$power | $factor | $result")
        factor = (factor * factor).mod(modulus)
        power = power.shiftRight(1)
    }
    trace?.add("$base ^ $exponent mod $modulus = $result")
    return result
}
