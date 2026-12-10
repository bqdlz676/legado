package io.legado.app.core.a2.verse2

/**
 * 格律检测：五言/七言 × 绝句/律诗四型。
 *
 * 为什么字数不符先标 malformed 而不是硬套最近一型：句数或字数对不上时，平仄谱
 * 根本无从对齐；硬套会把违律位置算到错误谱上，产出误导性的违律清单。字数归位
 * 之后才逐位比对平仄，unknown 位不计违律。
 */

/** 格律四型：句数与每句字数同时钉死。 */
enum class MeterKind(
    val lineCount: Int,
    val charsPerLine: Int,
) {
    WU_JUE(4, 5),
    WU_LV(8, 5),
    QI_JUE(4, 7),
    QI_LV(8, 7),
}

/**
 * 格律检测回执。
 *
 * @param kind 匹配到的格律型；字数/句数不符时为 null
 * @param malformed 句数、字数对不上四型之一，或同篇句宽参差
 * @param lineCount 实际句数
 * @param expectedLines 匹配型的应有句数；未匹配为 0
 * @param charsPerLine 同篇统一的每句字数；参差时取 0
 * @param violations 平仄违律位数（仅计能判定平仄的字）
 * @param violationPositions 违律位的平铺下标（句序 × 句宽 + 句内位）
 * @param unknownSlots 表外/非汉字占位位数；不计违律，留待补表
 */
data class MeterReport(
    val kind: MeterKind?,
    val malformed: Boolean,
    val lineCount: Int,
    val expectedLines: Int,
    val charsPerLine: Int,
    val violations: Int,
    val violationPositions: List<Int>,
    val unknownSlots: Int,
)

/**
 * 格律检测器：先按句数与句宽归型，再逐位比对平仄谱。
 *
 * 为什么平仄谱内附精简四套而不引韵书：core 层零外部依赖，谱式只演示「对位比对」
 * 这条硬口径；拗救、一三五不论、二四六分明等宽式细则归上层规则包，本层不摊开。
 */
object MeterDetector {

    /** 四型平仄谱：每句一列期望平仄；谱式取常见正格，宽式变通不在本层。 */
    private val PATTERN: Map<MeterKind, List<List<ToneKind>>> = mapOf(
        MeterKind.WU_JUE to listOf(
            listOf(ToneKind.ZE, ToneKind.ZE, ToneKind.PING, ToneKind.PING, ToneKind.ZE),
            listOf(ToneKind.PING, ToneKind.PING, ToneKind.ZE, ToneKind.ZE, ToneKind.PING),
            listOf(ToneKind.PING, ToneKind.PING, ToneKind.PING, ToneKind.ZE, ToneKind.ZE),
            listOf(ToneKind.ZE, ToneKind.ZE, ToneKind.PING, ToneKind.PING, ToneKind.PING),
        ),
        MeterKind.QI_JUE to listOf(
            listOf(ToneKind.PING, ToneKind.PING, ToneKind.ZE, ToneKind.ZE, ToneKind.PING, ToneKind.PING, ToneKind.ZE),
            listOf(ToneKind.ZE, ToneKind.ZE, ToneKind.PING, ToneKind.PING, ToneKind.ZE, ToneKind.ZE, ToneKind.PING),
            listOf(ToneKind.ZE, ToneKind.ZE, ToneKind.PING, ToneKind.PING, ToneKind.PING, ToneKind.ZE, ToneKind.ZE),
            listOf(ToneKind.PING, ToneKind.PING, ToneKind.ZE, ToneKind.ZE, ToneKind.ZE, ToneKind.PING, ToneKind.PING),
        ),
        MeterKind.WU_LV to listOf(
            listOf(ToneKind.ZE, ToneKind.ZE, ToneKind.PING, ToneKind.PING, ToneKind.ZE),
            listOf(ToneKind.PING, ToneKind.PING, ToneKind.ZE, ToneKind.ZE, ToneKind.PING),
            listOf(ToneKind.PING, ToneKind.PING, ToneKind.PING, ToneKind.ZE, ToneKind.ZE),
            listOf(ToneKind.ZE, ToneKind.ZE, ToneKind.PING, ToneKind.PING, ToneKind.PING),
            listOf(ToneKind.ZE, ToneKind.ZE, ToneKind.PING, ToneKind.PING, ToneKind.ZE),
            listOf(ToneKind.PING, ToneKind.PING, ToneKind.ZE, ToneKind.ZE, ToneKind.PING),
            listOf(ToneKind.PING, ToneKind.PING, ToneKind.PING, ToneKind.ZE, ToneKind.ZE),
            listOf(ToneKind.ZE, ToneKind.ZE, ToneKind.PING, ToneKind.PING, ToneKind.PING),
        ),
        MeterKind.QI_LV to listOf(
            listOf(ToneKind.PING, ToneKind.PING, ToneKind.ZE, ToneKind.ZE, ToneKind.PING, ToneKind.PING, ToneKind.ZE),
            listOf(ToneKind.ZE, ToneKind.ZE, ToneKind.PING, ToneKind.PING, ToneKind.ZE, ToneKind.ZE, ToneKind.PING),
            listOf(ToneKind.ZE, ToneKind.ZE, ToneKind.PING, ToneKind.PING, ToneKind.PING, ToneKind.ZE, ToneKind.ZE),
            listOf(ToneKind.PING, ToneKind.PING, ToneKind.ZE, ToneKind.ZE, ToneKind.ZE, ToneKind.PING, ToneKind.PING),
            listOf(ToneKind.PING, ToneKind.PING, ToneKind.ZE, ToneKind.ZE, ToneKind.PING, ToneKind.PING, ToneKind.ZE),
            listOf(ToneKind.ZE, ToneKind.ZE, ToneKind.PING, ToneKind.PING, ToneKind.ZE, ToneKind.ZE, ToneKind.PING),
            listOf(ToneKind.ZE, ToneKind.ZE, ToneKind.PING, ToneKind.PING, ToneKind.PING, ToneKind.ZE, ToneKind.ZE),
            listOf(ToneKind.PING, ToneKind.PING, ToneKind.ZE, ToneKind.ZE, ToneKind.ZE, ToneKind.PING, ToneKind.PING),
        ),
    )

    /**
     * 检测一首诗。入参为按行切开的句子；空篇直接判 malformed。
     */
    fun detect(lines: List<String>): MeterReport {
        if (lines.isEmpty()) {
            return MeterReport(null, malformed = true, 0, 0, 0, 0, emptyList(), 0)
        }
        val hanziLines = lines.map { line -> line.filter { isCjk(it) } }
        val widths = hanziLines.map { it.length }
        val commonWidth = widths.first()
        val uniform = widths.all { it == commonWidth }

        val kind = MeterKind.values().firstOrNull {
            it.lineCount == lines.size && it.charsPerLine == commonWidth && uniform
        }
        if (kind == null) {
            return MeterReport(
                kind = null,
                malformed = true,
                lineCount = lines.size,
                expectedLines = 0,
                charsPerLine = if (uniform) commonWidth else 0,
                violations = 0,
                violationPositions = emptyList(),
                unknownSlots = 0,
            )
        }

        val pattern = PATTERN.getValue(kind)
        val positions = mutableListOf<Int>()
        var unknownSlots = 0
        var violations = 0

        hanziLines.forEachIndexed { lineIndex, line ->
            val expected = pattern.getOrNull(lineIndex) ?: return@forEachIndexed
            line.forEachIndexed { slot, char ->
                val outcome = ToneTeller.tell(char)
                val flat = lineIndex * kind.charsPerLine + slot
                when {
                    outcome.unknown -> unknownSlots++
                    expected.getOrNull(slot) != null && outcome.kind != expected[slot] -> {
                        violations++
                        positions.add(flat)
                    }
                }
            }
        }

        return MeterReport(
            kind = kind,
            malformed = false,
            lineCount = lines.size,
            expectedLines = kind.lineCount,
            charsPerLine = kind.charsPerLine,
            violations = violations,
            violationPositions = positions.toList(),
            unknownSlots = unknownSlots,
        )
    }

    /** CJK 基本平面判定；与 [ToneTeller] 同一口径，避免标点/拉丁混入句宽计数。 */
    private fun isCjk(char: Char): Boolean {
        val code = char.code
        return code in 0x4E00..0x9FFF
    }
}
