package lab3

import java.math.BigInteger

val ZERO: BigInteger = BigInteger.ZERO
val ONE: BigInteger = BigInteger.ONE
val TWO: BigInteger = BigInteger.TWO

/** Коэффициенты тождества Безу a*x + b*y = gcd(a,b). */
data class C00(val gcd: BigInteger, val x: BigInteger, val y: BigInteger)

/** Расширенный алгоритм Евклида; работает также с нулём и отрицательными аргументами. */
fun f00(a: BigInteger, b: BigInteger, v07: MutableList<String>? = null): C00 {
    var v25 = a.abs()
    var r = b.abs()
    var v26 = ONE
    var x = ZERO
    var v27 = ZERO
    var y = ONE
    v07?.add("Евклид: частное | остаток | x | y")
    while (r != ZERO) {
        val v21 = v25 / r
        val v22 = v25 - v21 * r
        val v23 = v26 - v21 * x
        val v24 = v27 - v21 * y
        v07?.add("$v21 | $v22 | $v23 | $v24")
        v25 = r
        r = v22
        v26 = x
        x = v23
        v27 = y
        y = v24
    }
    val v03 = C00(v25, if (a.signum() < 0) -v26 else v26, if (b.signum() < 0) -v27 else v27)
    v07?.add("Безу: ($a)*(${v03.x}) + ($b)*(${v03.y}) = ${v03.gcd}")
    return v03
}

/** Обратный элемент вычисляется собственным расширенным алгоритмом Евклида. */
fun f01(a: BigInteger, v04: BigInteger, v07: MutableList<String>? = null): BigInteger {
    require(v04 > ONE) { "Модуль обратного элемента должен быть больше 1." }
    val v03 = f00(a, v04, v07)
    require(v03.gcd == ONE) { "Обратного элемента нет: НОД($a, $v04) != 1." }
    return v03.x.mod(v04)
}

/** Двоичное возведение в степень справа налево; библиотечный modPow не используется. */
fun f02(v06: BigInteger, v05: BigInteger, v04: BigInteger, v07: MutableList<String>? = null): BigInteger {
    require(v04 > ZERO) { "Модуль должен быть положительным." }
    require(v05 >= ZERO) { "Показатель должен быть неотрицательным." }
    var v01 = v06.mod(v04)
    var v02 = v05
    var v03 = ONE.mod(v04)
    v07?.add("Степень: e | a | результат после обработки младшего бита")
    while (v02 != ZERO) {
        if (v02.testBit(0)) v03 = (v03 * v01).mod(v04)
        v07?.add("$v02 | $v01 | $v03")
        v01 = (v01 * v01).mod(v04)
        v02 = v02.shiftRight(1)
    }
    v07?.add("$v06 ^ $v05 mod $v04 = $v03")
    return v03
}
