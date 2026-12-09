package com.example.core

import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import java.util.Locale
import kotlin.math.abs

/**
 * Pure-Kotlin ISO/IEC 18004:2015 QR Code encoder (Versions 1..10, Error Correction Level M, Byte mode)
 * and NPCI UPI QR payload builder for AnalyTube checkout.
 */
object QrCodeGenerator {

    private data class EcBlockSpec(
        val version: Int,
        val ecCodewordsPerBlock: Int,
        val numBlocksGroup1: Int,
        val dataCodewordsGroup1: Int,
        val numBlocksGroup2: Int,
        val dataCodewordsGroup2: Int
    ) {
        val totalDataCodewords: Int
            get() = numBlocksGroup1 * dataCodewordsGroup1 + numBlocksGroup2 * dataCodewordsGroup2
    }

    // Error Correction Level M specs for Versions 1..10 (ISO/IEC 18004 Table 9)
    private val ECC_M_SPECS = listOf(
        EcBlockSpec(1, 10, 1, 16, 0, 0),
        EcBlockSpec(2, 16, 1, 28, 0, 0),
        EcBlockSpec(3, 26, 1, 44, 0, 0),
        EcBlockSpec(4, 18, 2, 32, 0, 0),
        EcBlockSpec(5, 24, 2, 43, 0, 0),
        EcBlockSpec(6, 16, 4, 27, 0, 0),
        EcBlockSpec(7, 18, 4, 31, 0, 0),
        EcBlockSpec(8, 22, 2, 38, 2, 39),
        EcBlockSpec(9, 22, 3, 36, 2, 37),
        EcBlockSpec(10, 26, 4, 43, 1, 44)
    )

    private val ALIGNMENT_POSITIONS = mapOf(
        1 to intArrayOf(),
        2 to intArrayOf(6, 18),
        3 to intArrayOf(6, 22),
        4 to intArrayOf(6, 26),
        5 to intArrayOf(6, 30),
        6 to intArrayOf(6, 34),
        7 to intArrayOf(6, 22, 38),
        8 to intArrayOf(6, 24, 42),
        9 to intArrayOf(6, 26, 46),
        10 to intArrayOf(6, 28, 50)
    )

    private val GF_EXP = IntArray(512)
    private val GF_LOG = IntArray(256)

    init {
        var x = 1
        for (i in 0 until 255) {
            GF_EXP[i] = x
            GF_LOG[x] = i
            x = x shl 1
            if ((x and 0x100) != 0) {
                x = x xor 0x11D
            }
        }
        for (i in 255 until 512) {
            GF_EXP[i] = GF_EXP[i - 255]
        }
    }

    private fun gfMul(a: Int, b: Int): Int {
        if (a == 0 || b == 0) return 0
        return GF_EXP[GF_LOG[a] + GF_LOG[b]]
    }

    private fun reedSolomonComputeDivisor(degree: Int): IntArray {
        var result = IntArray(degree)
        result[degree - 1] = 1
        var root = 1
        for (i in 0 until degree) {
            val next = IntArray(degree)
            for (j in 0 until degree) {
                next[j] = gfMul(result[j], root)
                if (j + 1 < degree) {
                    next[j] = next[j] xor result[j + 1]
                }
            }
            result = next
            root = gfMul(root, 0x02)
        }
        return result
    }

    private fun reedSolomonComputeRemainder(data: ByteArray, divisor: IntArray): ByteArray {
        val result = IntArray(divisor.size)
        for (b in data) {
            val factor = (b.toInt() and 0xFF) xor result[0]
            System.arraycopy(result, 1, result, 0, result.size - 1)
            result[result.size - 1] = 0
            for (i in divisor.indices) {
                result[i] = result[i] xor gfMul(divisor[i], factor)
            }
        }
        return ByteArray(divisor.size) { result[it].toByte() }
    }

    fun buildUpiPaymentUri(
        merchantUpiId: String,
        merchantName: String,
        amountInr: Double,
        paymentReference: String,
        transactionNote: String
    ): String {
        val formattedAmount = String.format(Locale.US, "%.2f", amountInr)
        return buildString {
            append("upi://pay?")
            append("pa=").append(Uri.encode(merchantUpiId.trim()))
            append("&pn=").append(Uri.encode(merchantName.trim()))
            append("&tr=").append(Uri.encode(paymentReference.trim()))
            append("&tn=").append(Uri.encode(transactionNote.trim()))
            append("&am=").append(formattedAmount)
            append("&cu=INR")
        }
    }

    fun generateQrBitmap(payload: String, pixelSize: Int = 640): ImageBitmap {
        val matrix = encodeMatrix(payload)
        val moduleCount = matrix.size
        val quietZone = 4
        val totalModules = moduleCount + quietZone * 2
        val scale = maxOf(4, pixelSize / totalModules)
        val imgDim = totalModules * scale

        val bitmap = Bitmap.createBitmap(imgDim, imgDim, Bitmap.Config.ARGB_8888)
        val pixels = IntArray(imgDim * imgDim) { Color.WHITE }

        for (my in 0 until moduleCount) {
            for (mx in 0 until moduleCount) {
                if (matrix[my][mx]) {
                    val startX = (mx + quietZone) * scale
                    val startY = (my + quietZone) * scale
                    for (py in startY until startY + scale) {
                        val rowOffset = py * imgDim
                        for (px in startX until startX + scale) {
                            pixels[rowOffset + px] = Color.BLACK
                        }
                    }
                }
            }
        }
        bitmap.setPixels(pixels, 0, imgDim, 0, 0, imgDim, imgDim)
        return bitmap.asImageBitmap()
    }

    internal fun encodeMatrix(payload: String): Array<BooleanArray> {
        val rawBytes = payload.toByteArray(Charsets.UTF_8)

        val spec = ECC_M_SPECS.firstOrNull { spec ->
            val charCountBits = if (spec.version <= 9) 8 else 16
            val neededBits = 4 + charCountBits + rawBytes.size * 8
            neededBits <= spec.totalDataCodewords * 8
        } ?: throw IllegalArgumentException("Payload exceeds supported QR capacity (${rawBytes.size} bytes).")

        val dataCodewords = buildDataCodewords(rawBytes, spec)
        val fullCodewords = addEccAndInterleave(dataCodewords, spec)

        val size = spec.version * 4 + 17
        val modules = Array(size) { BooleanArray(size) }
        val isFunction = Array(size) { BooleanArray(size) }

        drawFunctionPatterns(spec.version, size, modules, isFunction)
        drawCodewords(fullCodewords, size, modules, isFunction)

        var bestMask = 0
        var minPenalty = Int.MAX_VALUE
        for (mask in 0..7) {
            applyMask(mask, size, modules, isFunction)
            drawFormatBits(mask, size, modules, isFunction)
            val penalty = getPenaltyScore(size, modules)
            if (penalty < minPenalty) {
                minPenalty = penalty
                bestMask = mask
            }
            applyMask(mask, size, modules, isFunction) // revert
        }

        applyMask(bestMask, size, modules, isFunction)
        drawFormatBits(bestMask, size, modules, isFunction)
        return modules
    }

    private fun buildDataCodewords(rawBytes: ByteArray, spec: EcBlockSpec): ByteArray {
        val totalBitsCapacity = spec.totalDataCodewords * 8
        val bits = ArrayList<Boolean>(totalBitsCapacity)

        fun appendBits(value: Int, len: Int) {
            for (i in len - 1 downTo 0) {
                bits.add(((value ushr i) and 1) != 0)
            }
        }

        // Byte mode = 0100
        appendBits(0b0100, 4)
        val charCountBits = if (spec.version <= 9) 8 else 16
        appendBits(rawBytes.size, charCountBits)
        for (b in rawBytes) {
            appendBits(b.toInt() and 0xFF, 8)
        }

        // Terminator (up to 4 zeros)
        val terminatorLen = minOf(4, totalBitsCapacity - bits.size)
        appendBits(0, terminatorLen)

        // Pad to byte boundary
        while (bits.size % 8 != 0) {
            bits.add(false)
        }

        // Pad codewords 0xEC, 0x11 alternating
        var padByte = 0xEC
        while (bits.size < totalBitsCapacity) {
            appendBits(padByte, 8)
            padByte = if (padByte == 0xEC) 0x11 else 0xEC
        }

        return ByteArray(spec.totalDataCodewords) { idx ->
            var byteVal = 0
            for (b in 0 until 8) {
                if (bits[idx * 8 + b]) {
                    byteVal = byteVal or (1 shl (7 - b))
                }
            }
            byteVal.toByte()
        }
    }

    private fun addEccAndInterleave(data: ByteArray, spec: EcBlockSpec): ByteArray {
        val divisor = reedSolomonComputeDivisor(spec.ecCodewordsPerBlock)
        val totalBlocks = spec.numBlocksGroup1 + spec.numBlocksGroup2
        val blocks = ArrayList<ByteArray>(totalBlocks)
        val eccBlocks = ArrayList<ByteArray>(totalBlocks)

        var offset = 0
        for (i in 0 until spec.numBlocksGroup1) {
            val block = data.copyOfRange(offset, offset + spec.dataCodewordsGroup1)
            offset += spec.dataCodewordsGroup1
            blocks.add(block)
            eccBlocks.add(reedSolomonComputeRemainder(block, divisor))
        }
        for (i in 0 until spec.numBlocksGroup2) {
            val block = data.copyOfRange(offset, offset + spec.dataCodewordsGroup2)
            offset += spec.dataCodewordsGroup2
            blocks.add(block)
            eccBlocks.add(reedSolomonComputeRemainder(block, divisor))
        }

        val totalOutput = spec.totalDataCodewords + totalBlocks * spec.ecCodewordsPerBlock
        val result = ByteArray(totalOutput)
        var outIdx = 0

        val maxDataLen = maxOf(spec.dataCodewordsGroup1, spec.dataCodewordsGroup2)
        for (i in 0 until maxDataLen) {
            for (block in blocks) {
                if (i < block.size) {
                    result[outIdx++] = block[i]
                }
            }
        }
        for (i in 0 until spec.ecCodewordsPerBlock) {
            for (ecc in eccBlocks) {
                result[outIdx++] = ecc[i]
            }
        }
        return result
    }

    private fun drawFunctionPatterns(
        version: Int,
        size: Int,
        modules: Array<BooleanArray>,
        isFunction: Array<BooleanArray>
    ) {
        // Timing patterns
        for (i in 0 until size) {
            setFunctionModule(6, i, i % 2 == 0, modules, isFunction)
            setFunctionModule(i, 6, i % 2 == 0, modules, isFunction)
        }

        // Three finder patterns
        drawFinderPattern(3, 3, size, modules, isFunction)
        drawFinderPattern(size - 4, 3, size, modules, isFunction)
        drawFinderPattern(3, size - 4, size, modules, isFunction)

        // Alignment patterns
        val alignCoords = ALIGNMENT_POSITIONS[version] ?: intArrayOf()
        for (y in alignCoords) {
            for (x in alignCoords) {
                val overlapsTopLeft = (x == alignCoords.first() && y == alignCoords.first())
                val overlapsTopRight = (x == alignCoords.last() && y == alignCoords.first())
                val overlapsBottomLeft = (x == alignCoords.first() && y == alignCoords.last())
                if (!overlapsTopLeft && !overlapsTopRight && !overlapsBottomLeft) {
                    drawAlignmentPattern(x, y, modules, isFunction)
                }
            }
        }

        // Dark module
        setFunctionModule(8, size - 8, true, modules, isFunction)

        // Reserve format info areas
        drawFormatBits(0, size, modules, isFunction)

        // Version info for version >= 7
        if (version >= 7) {
            drawVersionBits(version, size, modules, isFunction)
        }
    }

    private fun setFunctionModule(
        x: Int,
        y: Int,
        isDark: Boolean,
        modules: Array<BooleanArray>,
        isFunction: Array<BooleanArray>
    ) {
        modules[y][x] = isDark
        isFunction[y][x] = true
    }

    private fun drawFinderPattern(
        cx: Int,
        cy: Int,
        size: Int,
        modules: Array<BooleanArray>,
        isFunction: Array<BooleanArray>
    ) {
        for (dy in -4..4) {
            for (dx in -4..4) {
                val dist = maxOf(abs(dx), abs(dy))
                val xx = cx + dx
                val yy = cy + dy
                if (xx in 0 until size && yy in 0 until size) {
                    setFunctionModule(xx, yy, dist != 2 && dist != 4, modules, isFunction)
                }
            }
        }
    }

    private fun drawAlignmentPattern(
        cx: Int,
        cy: Int,
        modules: Array<BooleanArray>,
        isFunction: Array<BooleanArray>
    ) {
        for (dy in -2..2) {
            for (dx in -2..2) {
                setFunctionModule(cx + dx, cy + dy, maxOf(abs(dx), abs(dy)) != 1, modules, isFunction)
            }
        }
    }

    private fun drawFormatBits(
        mask: Int,
        size: Int,
        modules: Array<BooleanArray>,
        isFunction: Array<BooleanArray>
    ) {
        // EC Level M = 0b00
        val data = (0b00 shl 3) or mask
        var rem = data
        for (i in 0 until 10) {
            rem = (rem shl 1) xor ((rem ushr 9) * 0x537)
        }
        val bits = ((data shl 10) or rem) xor 0x5412

        for (i in 0..5) setFunctionModule(8, i, getBit(bits, i), modules, isFunction)
        setFunctionModule(8, 7, getBit(bits, 6), modules, isFunction)
        setFunctionModule(8, 8, getBit(bits, 7), modules, isFunction)
        setFunctionModule(7, 8, getBit(bits, 8), modules, isFunction)
        for (i in 9..14) setFunctionModule(14 - i, 8, getBit(bits, i), modules, isFunction)

        for (i in 0..7) setFunctionModule(size - 1 - i, 8, getBit(bits, i), modules, isFunction)
        for (i in 8..14) setFunctionModule(8, size - 15 + i, getBit(bits, i), modules, isFunction)
    }

    private fun drawVersionBits(
        version: Int,
        size: Int,
        modules: Array<BooleanArray>,
        isFunction: Array<BooleanArray>
    ) {
        var rem = version
        for (i in 0 until 12) {
            rem = (rem shl 1) xor ((rem ushr 11) * 0x1F25)
        }
        val bits = (version shl 12) or rem
        for (i in 0 until 18) {
            val bit = getBit(bits, i)
            val a = size - 11 + i % 3
            val b = i / 3
            setFunctionModule(a, b, bit, modules, isFunction)
            setFunctionModule(b, a, bit, modules, isFunction)
        }
    }

    private fun drawCodewords(
        codewords: ByteArray,
        size: Int,
        modules: Array<BooleanArray>,
        isFunction: Array<BooleanArray>
    ) {
        var bitIdx = 0
        val totalBits = codewords.size * 8
        var right = size - 1
        while (right >= 1) {
            if (right == 6) right = 5
            for (vert in 0 until size) {
                for (j in 0 until 2) {
                    val x = right - j
                    val upward = ((right + 1) and 2) == 0
                    val y = if (upward) size - 1 - vert else vert
                    if (!isFunction[y][x] && bitIdx < totalBits) {
                        val b = (codewords[bitIdx ushr 3].toInt() and 0xFF)
                        modules[y][x] = ((b ushr (7 - (bitIdx and 7))) and 1) != 0
                        bitIdx++
                    }
                }
            }
            right -= 2
        }
    }

    private fun applyMask(
        mask: Int,
        size: Int,
        modules: Array<BooleanArray>,
        isFunction: Array<BooleanArray>
    ) {
        for (y in 0 until size) {
            for (x in 0 until size) {
                if (isFunction[y][x]) continue
                val invert = when (mask) {
                    0 -> (x + y) % 2 == 0
                    1 -> y % 2 == 0
                    2 -> x % 3 == 0
                    3 -> (x + y) % 3 == 0
                    4 -> (x / 3 + y / 2) % 2 == 0
                    5 -> x * y % 2 + x * y % 3 == 0
                    6 -> (x * y % 2 + x * y % 3) % 2 == 0
                    7 -> ((x + y) % 2 + x * y % 3) % 2 == 0
                    else -> false
                }
                if (invert) {
                    modules[y][x] = !modules[y][x]
                }
            }
        }
    }

    private fun getPenaltyScore(size: Int, modules: Array<BooleanArray>): Int {
        var penalty = 0
        // Rule 1: adjacent modules in row/column
        for (y in 0 until size) {
            var runColor = false
            var runLen = 0
            for (x in 0 until size) {
                if (modules[y][x] == runColor) {
                    runLen++
                    if (runLen == 5) penalty += 3 else if (runLen > 5) penalty++
                } else {
                    runColor = modules[y][x]
                    runLen = 1
                }
            }
        }
        for (x in 0 until size) {
            var runColor = false
            var runLen = 0
            for (y in 0 until size) {
                if (modules[y][x] == runColor) {
                    runLen++
                    if (runLen == 5) penalty += 3 else if (runLen > 5) penalty++
                } else {
                    runColor = modules[y][x]
                    runLen = 1
                }
            }
        }
        // Rule 2: 2x2 blocks
        for (y in 0 until size - 1) {
            for (x in 0 until size - 1) {
                val c = modules[y][x]
                if (c == modules[y][x + 1] && c == modules[y + 1][x] && c == modules[y + 1][x + 1]) {
                    penalty += 3
                }
            }
        }
        // Rule 4: dark module balance
        var darkCount = 0
        for (row in modules) for (cell in row) if (cell) darkCount++
        val total = size * size
        val k = abs(darkCount * 20 - total * 10) / total
        penalty += k * 10
        return penalty
    }

    private fun getBit(value: Int, index: Int): Boolean = ((value ushr index) and 1) != 0
}
