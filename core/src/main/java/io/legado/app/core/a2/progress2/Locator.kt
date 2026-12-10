package io.legado.app.core.a2.progress2

/**
 * 阅读位置三元组：章索引 + 章内偏移 + 段内偏移。
 *
 * 为什么三值可空：云同步与离线镜像常常先到章节、偏移后补；半截位置不丢弃，
 * 只标 [partial]，落回章首（缺偏移按 0 计），上层仍能打开对应章节而不是报错。
 * 缺失与非法分开口径：null 是缺项，负数是脏数据，两者在统计与回退上待遇不同。
 *
 * @param chapterIndex 章序号；null 记缺，负数记非法
 * @param chapterOffset 章内偏移（字/段计数口径由上层定）；null 记缺，负数记非法
 * @param segmentOffset 段内偏移；null 记缺，负数记非法
 */
data class Locator(
    val chapterIndex: Int?,
    val chapterOffset: Int?,
    val segmentOffset: Int?,
) {

    val chapterPresent: Boolean get() = chapterIndex != null
    val chapterOffsetPresent: Boolean get() = chapterOffset != null
    val segmentOffsetPresent: Boolean get() = segmentOffset != null

    /** 任一已知字段缺失即为 partial；三值全齐才是完整定位。 */
    val partial: Boolean
        get() = !(chapterPresent && chapterOffsetPresent && segmentOffsetPresent)

    /** 非法：已给值中出现负数。null 是缺失不是非法，不能混为一谈。 */
    val invalid: Boolean
        get() = (chapterIndex != null && chapterIndex < 0) ||
            (chapterOffset != null && chapterOffset < 0) ||
            (segmentOffset != null && segmentOffset < 0)

    /**
     * 把三元组解析成可落盘的有效定位。
     *
     * 为什么解析与原值分离：原值要留痕（哪一项缺、哪一项越界），有效定位要干净，
     * 混在一个对象里会让上层分不清「拿到的是原始上报还是兜底后的值」。
     *
     * @param totalChapters 全书章节数；<=0 表示目录尚未就绪，越界检查跳过
     * @return [Resolution]：越界章索引钳到末章标 clamped；非法值回退章首；缺值回退 0。
     */
    fun resolve(totalChapters: Int): Resolution {
        var clamped = false
        var invalid = this.invalid
        val negativeChapter = chapterIndex != null && chapterIndex < 0

        val effectiveChapter = when {
            chapterIndex == null -> 0
            chapterIndex < 0 -> {
                invalid = true
                0
            }
            totalChapters > 0 && chapterIndex >= totalChapters -> {
                clamped = true
                totalChapters - 1
            }
            else -> chapterIndex
        }

        val effectiveChapterOffset = when {
            negativeChapter -> 0
            chapterOffset == null -> 0
            chapterOffset < 0 -> {
                invalid = true
                0
            }
            else -> chapterOffset
        }

        val effectiveSegmentOffset = when {
            negativeChapter -> 0
            segmentOffset == null -> 0
            segmentOffset < 0 -> {
                invalid = true
                0
            }
            else -> segmentOffset
        }

        return Resolution(
            chapterIndex = effectiveChapter,
            chapterOffset = effectiveChapterOffset,
            segmentOffset = effectiveSegmentOffset,
            clamped = clamped,
            invalid = invalid,
            partial = partial,
        )
    }

    companion object {
        /** 章首定位：三值全 0 无标记，供上层把无效或半截位置兜底到这里。 */
        val ChapterHead: Locator = Locator(0, 0, 0)
    }
}

/**
 * 解析后的有效定位：所有偏移已落回 0 或钳到合法区间，上层可直接据此排版。
 *
 * 标记位保留原值结论：clamped=章索引越界被钳；invalid=原值含负数；partial=原值缺项。
 * 有效字段与标记分开，是为了对账时能从结果反推原始上报走了哪条兜底支路。
 */
data class Resolution(
    val chapterIndex: Int,
    val chapterOffset: Int,
    val segmentOffset: Int,
    val clamped: Boolean,
    val invalid: Boolean,
    val partial: Boolean,
)
