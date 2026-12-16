package io.legado.app.core.text.layout.pagenum

/**
 * 页码推进模式：每卷重起 / 全书连号。
 */
enum class SequenceMode {

    /** RESTART：每卷从段内 [Segment.startAt] 重起，卷与卷之间号段断开。 */
    RESTART,

    /** CONTINUE：全书连号，上一段末页 +1 接下一段首页。 */
    CONTINUE,
}

/**
 * 页码段：一卷（或前置序、目录、附录）声明一套体例与起始页码。
 *
 * @property volume 卷号（1 基）；同一卷只允许一段产页码，重叠段被跳过。
 * @property style 段体例；体例名解析回落的留痕走 [assumed]。
 * @property startAt 段内起始页码；≤0 钳 1 标 [Sequence.clampedCount]。
 * @property restartPerVolume 段级重起声明；CONTINUE 模式下置真的段仍从 [startAt] 重起。
 * @property pageCount 本段页数；≤0 不产页码条目。
 * @property assumed 体例名未识别、按汉字数字假设采用。
 */
data class Segment(
    val volume: Int,
    val style: Style,
    val startAt: Int,
    val restartPerVolume: Boolean,
    val pageCount: Int,
    val assumed: Boolean = false,
)

/**
 * 单条页码条目：卷号、页码数值、实际体例、渲染文本与裁决标记。
 *
 * @property volume 所属卷号。
 * @property pageNo 1 基页码数值。
 * @property style 实际渲染体例（罗马超界回落阿拉伯之后的体例）。
 * @property label 体例渲染后的页码文本；非法为空串。
 * @property invalid 体例回落或渲染非法。
 * @property assumed 体例名解析回落留痕。
 * @property romanOverflow 罗马页码超 3999 回落阿拉伯数字。
 * @property overRange 汉字页码超 9999 位阶上限。
 */
data class PageEntry(
    val volume: Int,
    val pageNo: Int,
    val style: Style,
    val label: String,
    val invalid: Boolean,
    val assumed: Boolean,
    val romanOverflow: Boolean,
    val overRange: Boolean,
)

/**
 * 按段推进后的页码表：条目序列与空集 / 钳制 / 跳过 / 重起留痕。
 *
 * 〔口径〕段为空标 [empty] 返空表；startAt ≤0 钳 1；重叠卷号跳过该段。本件只算
 * 页码数值与体例文本，不画页码、不接书签定位。
 */
data class Sequence(
    val entries: List<PageEntry>,
    val empty: Boolean,
    val clampedCount: Int,
    val skippedCount: Int,
    val restartedSegmentCount: Int,
) {

    companion object {

        /**
         * 按段推进页码。
         *
         * @param segments 页码段表；空表标 [Sequence.empty]。
         * @param mode 推进模式：[SequenceMode.RESTART] 每卷重起，[SequenceMode.CONTINUE] 全书连号。
         */
        fun sequence(segments: List<Segment>, mode: SequenceMode): Sequence {
            if (segments.isEmpty()) {
                return Sequence(
                    entries = emptyList(), empty = true,
                    clampedCount = 0, skippedCount = 0, restartedSegmentCount = 0,
                )
            }

            val entries = mutableListOf<PageEntry>()
            val usedVolumes = mutableSetOf<Int>()
            var clampedCount = 0
            var skippedCount = 0
            var restarted = 0
            var cursor = 1

            for (segment in segments) {
                // 重叠卷号：两段同卷同时产页码会让按卷定位的书签撞两套号，跳过后者。
                if (segment.volume <= 0 || segment.volume in usedVolumes) {
                    skippedCount += 1
                    continue
                }
                usedVolumes += segment.volume

                var start = segment.startAt
                if (start <= 0) {
                    // 起始页码非法：钳到 1，不让段内出现 0 或负页码。
                    start = 1
                    clampedCount += 1
                }

                val restart = mode == SequenceMode.RESTART || segment.restartPerVolume
                val base = if (restart) start else cursor
                if (restart) restarted += 1

                if (segment.pageCount <= 0) continue

                for (k in 0 until segment.pageCount) {
                    val pageNo = base + k
                    val resolution = Style.resolve(segment.style, pageNo)
                    val rendered = render(pageNo, resolution.style)
                    entries += PageEntry(
                        volume = segment.volume,
                        pageNo = pageNo,
                        style = resolution.style,
                        label = rendered.text,
                        invalid = resolution.invalid || rendered.invalid,
                        assumed = segment.assumed,
                        romanOverflow = resolution.romanOverflow,
                        overRange = rendered.overRange,
                    )
                }
                cursor = base + segment.pageCount
            }

            return Sequence(
                entries = entries, empty = false,
                clampedCount = clampedCount, skippedCount = skippedCount,
                restartedSegmentCount = restarted,
            )
        }

        /** 渲染回执：文本、非法与超位标记。 */
        private data class Rendered(val text: String, val invalid: Boolean, val overRange: Boolean)

        /** 按体例渲染单条页码；罗马超界已由 [Style.resolve] 回落阿拉伯，此处不再兜底。 */
        private fun render(n: Int, style: Style): Rendered = when (style) {
            Style.HAN -> {
                val han = HanNumber.han(n)
                Rendered(han.text, han.invalid, han.overRange)
            }
            Style.ARABIC -> Rendered(n.toString(), invalid = false, overRange = false)
            Style.ROMAN_UPPER, Style.ROMAN_LOWER -> {
                val roman = Roman.roman(n, upper = style == Style.ROMAN_UPPER)
                Rendered(roman.text, invalid = roman.invalid, overRange = false)
            }
        }
    }
}
