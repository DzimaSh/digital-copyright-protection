package lab4.image

import lab4.common.Options
import lab4.common.digest
import lab4.common.guarded
import lab4.common.hex
import lab4.common.menu
import lab4.common.utf8
import lab4.common.writeNew
import java.io.PrintStream
import java.util.Locale
import kotlin.system.exitProcess

val HELP =
    """
Лабораторная №4 — модуль 2, BPCS
./run.sh                                  интерактивное меню
./run.sh demo                             контрольный пример в памяти
./run.sh sample --output cover.png         воспроизводимая тестовая текстура
./run.sh capacity --input cover.png [--threshold 0.3 --planes 4]
./run.sh embed --input cover.png --text 'Автор' --output marked.png
./run.sh extract --input marked.png --output recovered.txt
./run.sh verify --input marked.png --text 'Автор'
./run.sh metrics --original cover.png --input marked.png
Вместо --text: --message watermark.bin. extract без --output пишет исходные байты.
Для embed/extract/verify/capacity: --threshold (0;0.5], --planes 1..8.
При извлечении нужны те же параметры; по умолчанию 0.3 и 4 младшие CGC-плоскости.
Вход/выход PNG или BMP RGB 8 бит (PNG также RGBA); до 16 МиБ и 16 млн пикселей.
Блок 8×8; карта сопряжений и заголовок находятся внутри изображения.
Выходной файл должен быть новым. Коды: 0 — успех/MATCH; 1 — MISMATCH; 2 — ошибка.
    """.trimIndent()

fun describe(
    raster: Raster,
    params: Parameters,
    out: PrintStream,
) {
    val cap = capacity(raster, params)
    out.println("Размер: ${raster.width}×${raster.height}; RGB-байт: ${raster.width.toLong() * raster.height * 3}")
    out.println("CGC-плоскостей: ${params.planes}; порог: ${params.threshold}; минимум переходов: ${params.minChanges}/112")
    out.println("Блоков: ${cap.totalBlocks}; пригодных: ${cap.eligibleBlocks}; сырых бит: ${cap.rawBits}")
    out.println("Заголовок помещается: ${cap.fitsHeader}; полезная ёмкость: ${cap.payloadBytes} байт")
}

fun printMetrics(
    value: Metrics,
    out: PrintStream,
) {
    out.printf(
        Locale.ROOT,
        "MSE: %.8f; PSNR: %.4f dB; максимальное изменение канала: %d; изменено пикселей: %d%n",
        value.mse,
        value.psnr,
        value.maxDelta,
        value.changedPixels,
    )
}

fun execute(
    args: Array<String>,
    out: PrintStream = System.out,
    err: PrintStream = System.err,
): Int =
    guarded(err) {
        if (args.isEmpty()) {
            menu("BPCS водяной знак изображения", true) { execute(it) }
            return@guarded 0
        }
        val command = args[0]
        if (command in setOf("--help", "help")) {
            require(args.size == 1)
            out.println(HELP)
            return@guarded 0
        }
        if (command == "demo") {
            require(args.size == 1)
            val cover = sample()
            val params = Parameters()
            val message = "Шушкевич Д. В., 2026".toByteArray()
            describe(cover, params, out)
            val marked = embed(cover, message, params)
            out.println(
                "Знак: ${message.size} байт; блоков данных: ${marked.dataBlocks}; карты: ${marked.mapBlocks}; сопряжено: ${marked.conjugated}",
            )
            out.println("Извлечено: ${utf8(extract(marked.raster, params))}; проверка автора: MATCH")
            printMetrics(metrics(cover, marked.raster), out)
            out.println("SHA-256: ${hex(digest(message))}")
            return@guarded 0
        }
        val config = setOf("threshold", "planes")
        val allowed =
            when (command) {
                "sample" -> setOf("output")
                "capacity" -> config + "input"
                "embed" -> config + setOf("input", "text", "message", "output")
                "extract" -> config + setOf("input", "output")
                "verify" -> config + setOf("input", "text", "message")
                "metrics" -> setOf("original", "input")
                else -> error("Неизвестная команда $command. См. --help.")
            }
        val options = Options(args.drop(1), allowed)
        if (command ==
            "sample"
        ) {
            saveImage(options.required("output"), sample())
            out.println("Создана тестовая текстура 512×384.")
            return@guarded 0
        }
        val raster = loadImage(options.required("input"))
        val params = Parameters(options.optional("threshold", "0.3").toDouble(), options.optional("planes", "4").toInt())
        when (command) {
            "capacity" -> describe(raster, params, out)
            "embed" -> {
                val payload = options.payload()
                val result = embed(raster, payload, params)
                saveImage(options.required("output"), result.raster)
                out.println(
                    "Внедрено ${payload.size} байт; блоков данных: ${result.dataBlocks}; карты: ${result.mapBlocks}; сопряжено: ${result.conjugated}",
                )
                printMetrics(metrics(raster, result.raster), out)
            }
            "extract" -> {
                val payload = extract(raster, params)
                if (options.has("output")) {
                    writeNew(options.required("output"), payload)
                    out.println("Извлечено ${payload.size} байт; SHA-256: ${hex(digest(payload))}")
                } else {
                    out.write(payload)
                }
            }
            "verify" -> {
                val matches = extract(raster, params).contentEquals(options.payload())
                out.println(if (matches) "MATCH" else "MISMATCH")
                return@guarded if (matches) 0 else 1
            }
            "metrics" -> printMetrics(metrics(loadImage(options.required("original")), raster), out)
        }
        0
    }

fun main(args: Array<String>) {
    exitProcess(execute(args))
}
