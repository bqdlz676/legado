package io.legado.app.core.host.coverfallback

/**
 * 无封面降级状态机迁移器（纯 JVM，纯整数算法；事件进结论出）。
 *
 * 迁移要点（对应派单判据）：
 * - 判据①：首字取书名 trim 后首字符；书名 trim 后为空判 Empty；
 * - 判据②：色相 = 码位 mod 360，恒在 [0, 359]；
 * - 判据③：调色板按码位 mod 8 选取，底色 / 纸面色由 RGB 三元组打包；
 * - 判据④：首字分 CJK / 拉丁 / 数字 / 符号四档；
 * - 判据⑤：字号钳位 [MIN_SIZE, MAX_SIZE]，超长书名折一成九并记 LONG；
 * - 判据⑥：四态 Ready / Degraded / Empty / Failed 收口。
 *
 * 边界兜底：书名含前后空格、全角符号均不崩；重复裁决覆盖上一轮结论，统计只增不减。
 */
class CoverfallbackHost {

    var state: FallbackState = FallbackState.Empty
        private set

    var stage: CoverfallbackStage = CoverfallbackStage.Empty
        private set

    var reason: String = ""
        private set

    var lastMark: CoverfallbackMark = CoverfallbackMark.PLAIN
        private set

    var stats: CoverfallbackStats = CoverfallbackStats.Empty
        private set

    private var lastResult: PlaceholderResult? = null

    /**
     * 事件入口：每条事件先计入事件总数，再按封闭集合分发。
     * 为什么收口在这一个分派：四态迁移、首字散列与折字降级只此一处改内部字段，
     * 外部不直接置 stage/lastResult，保证 Ready/Degraded/Empty/Failed 口径一致。
     */
    fun dispatch(event: CoverfallbackEvent): FallbackState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is CoverfallbackEvent.Render -> onRender(event.query)
            is CoverfallbackEvent.Reset -> onReset()
        }
    }

    private fun onRender(query: FallbackQuery): FallbackState {
        if (query.baseSize <= 0) {
            fail("基准字号非法：baseSize=${query.baseSize}")
            return publish(query.nowMs)
        }
        val trimmed = query.title.trim()
        if (trimmed.isEmpty()) {
            lastResult = null
            stage = CoverfallbackStage.Empty
            lastMark = CoverfallbackMark.EMPTY
            reason = "书名空白"
            stats = stats.copy(emptyCount = stats.emptyCount + 1)
            return publish(query.nowMs)
        }
        val first = trimmed.first()
        val codePoint = first.code
        val shape = classify(first)
        val hue = positiveMod(codePoint, 360)
        val palette = PALETTES[positiveMod(codePoint, PALETTES.size)]
        var fontSize = query.baseSize.coerceIn(MIN_SIZE, MAX_SIZE)
        val longTitle = trimmed.length > LONG_TITLE
        if (longTitle) {
            fontSize = fontSize * LONG_TITLE_SCALE / 10
            stats = stats.copy(degradedCount = stats.degradedCount + 1)
            lastMark = CoverfallbackMark.LONG
            stage = CoverfallbackStage.Degraded
        } else {
            lastMark = CoverfallbackMark.PLAIN
            stage = CoverfallbackStage.Ready
            stats = stats.copy(readyCount = stats.readyCount + 1)
        }
        if (shape == GlyphShape.Cjk) {
            stats = stats.copy(cjkCount = stats.cjkCount + 1)
        }
        lastResult = PlaceholderResult(
            firstChar = first.toString(),
            shape = shape,
            hue = hue,
            bgColor = pack(palette.bgR, palette.bgG, palette.bgB),
            fgColor = pack(palette.fgR, palette.fgG, palette.fgB),
            fontSize = fontSize,
        )
        reason = ""
        return publish(query.nowMs)
    }

    private fun onReset(): FallbackState {
        lastResult = null
        reason = ""
        stage = CoverfallbackStage.Empty
        lastMark = CoverfallbackMark.EMPTY
        return publish(0L)
    }

    private fun fail(cause: String) {
        reason = cause
        stage = CoverfallbackStage.Failed
        lastMark = CoverfallbackMark.INVALID
        stats = stats.copy(failedCount = stats.failedCount + 1)
    }

    private fun publish(nowMs: Long): FallbackState {
        state = FallbackState(lastResult, nowMs)
        return state
    }

    private companion object {

        /** 八组低饱和绢帛底色与暖纸面色，供首字散列稳定选取。 */
        val PALETTES: List<PalettePair> = listOf(
            PalettePair(61, 72, 88, 238, 228, 205),
            PalettePair(92, 64, 78, 240, 226, 210),
            PalettePair(58, 84, 74, 235, 229, 208),
            PalettePair(84, 72, 52, 242, 230, 206),
            PalettePair(70, 62, 92, 236, 228, 214),
            PalettePair(52, 82, 96, 234, 228, 206),
            PalettePair(94, 70, 58, 240, 228, 208),
            PalettePair(64, 76, 60, 238, 230, 210),
        )

        fun classify(c: Char): GlyphShape = when {
            c.code in 0x4e00..0x9fff ||
                c.code in 0x3400..0x4dbf ||
                c.code in 0xf900..0xfaff -> GlyphShape.Cjk
            c.code in 0x0030..0x0039 -> GlyphShape.Digit
            c.code in 0x0041..0x005a || c.code in 0x0061..0x007a -> GlyphShape.Latin
            else -> GlyphShape.Symbol
        }

        /** 非负取模：负数码位也能折进 [0, bound)，避免色相出现负值。 */
        fun positiveMod(value: Int, bound: Int): Int = ((value % bound) + bound) % bound

        /** RGB 打包为 0xFFRRGGBB 整数，纯位运算，不依赖平台颜色类。 */
        fun pack(r: Int, g: Int, b: Int): Int =
            (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    }
}
