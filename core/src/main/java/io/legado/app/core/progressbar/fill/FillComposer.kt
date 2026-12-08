package io.legado.app.core.progressbar.fill

/**
 * 分段填充产出：已读 / 未读段清单 + 阅读落点比例 + 统计留痕。
 *
 * @param segments 输出段，沿条从 0 到 1 顺序排列；空态为空表
 * @param readFraction 阅读落点归一化比例 [0f, 1f]；空态为 0f
 * @param report 处置统计与留痕
 */
data class FillOutcome(
    val segments: List<FillSegment>,
    val readFraction: Float,
    val report: FillReport,
)

/**
 * 进度条分段填充纯规则内核（纯 JVM，零平台依赖）。
 *
 * 为什么归 core：已读 / 未读分段、跨卷溢出钳制、空书回空态都是给定章节长度与落点后的
 * 纯规则计算，不读时钟、不读全局状态、不持有视图状态；持久化回显、交互相归属接线层另单。
 *
 * 〔口径冻结〕
 * - 段半开 [start, end)；已读段在前 [0, f)，未读段在后 [f, 1)，相接不重不漏。
 * - 空书口径：无章节、或全部章节字数 <=0，回空态（空段清单），不抛除零异常。
 * - 跨卷溢出钳制：章序 <0 收到 0、章序超末章收到末章；偏移 <0 收到 0、偏移超本章收到
 *   章长；比例算出后越出 [0,1] 再次钳制；每次钳制计数并留痕。
 * - 贴边归并：落点在容差内贴 0 出整条未读，贴 1 出整条已读，不产极短幽灵段。
 */
object FillComposer {

    /**
     * 组合入口：空章归一 → 空书兜底 → 落点钳制 → 比例计算 → 已读 / 未读分段。
     *
     * 为什么收口在本入口：章节长度与落点清单只由上层注入，本入口不就地改写；归一、
     * 钳制与分段只随本入口推进，同输入重复组合结论一致。
     *
     * @param chapters 章节长度清单；空表出空态，不抛运行时异常
     * @param readChapterIndex 落点章节序号（0 起始）
     * @param readOffset 落点章内偏移（字）
     * @param nowMs 组合时刻（毫秒，入参化，禁读系统钟）
     * @param policy 填充口径策略；缺省走 [FillPolicy.defaultPolicy]
     */
    fun compose(
        chapters: List<ChapterLen>,
        readChapterIndex: Int,
        readOffset: Int,
        nowMs: Long,
        policy: FillPolicy = FillPolicy.defaultPolicy(),
    ): FillOutcome {
        val traces = mutableListOf<FillTrace>()
        var clamped = 0

        // 空章归一：负长度 / 零长度章不计入总长，留痕保留身份。
        val lengths = chapters.map { ch ->
            if (ch.length <= 0) {
                traces += FillTrace(ch.chapterIndex, ch.length, "空章（字数<=0）不计入总长", nowMs)
                0
            } else {
                ch.length
            }
        }
        val totalLength = lengths.sum()

        // 空书回空态：无有效字数时直接出空清单，后续比例计算不碰除零。
        if (chapters.isEmpty() || totalLength <= 0) {
            val report = FillReport(
                chapterCount = 0,
                segmentCount = 0,
                clampedOverflow = clamped,
                emptyBookFallback = true,
                traces = traces,
                nowMs = nowMs,
            )
            return FillOutcome(emptyList(), 0f, report)
        }

        val lastIndex = lengths.lastIndex
        var chapter = readChapterIndex
        var offset = readOffset

        // 章序越界钳制：小于首章收 0，大于末章收末章；开关关闭时判脏回空态。
        if (chapter < 0 || chapter > lastIndex) {
            if (!policy.clampToBounds) {
                traces += FillTrace(chapter, offset, "章序越界且钳制开关关闭，判脏回空态", nowMs)
                val report = FillReport(
                    chapterCount = lengths.count { it > 0 },
                    segmentCount = 0,
                    clampedOverflow = clamped,
                    emptyBookFallback = true,
                    traces = traces,
                    nowMs = nowMs,
                )
                return FillOutcome(emptyList(), 0f, report)
            }
            chapter = chapter.coerceIn(0, lastIndex)
            clamped++
            traces += FillTrace(readChapterIndex, offset, "章序越界，钳制到边界章", nowMs)
        }

        // 偏移越界钳制：负偏移收 0，超本章收本章长度。
        val chapterLength = lengths[chapter]
        if (offset < 0 || offset > chapterLength) {
            offset = offset.coerceIn(0, chapterLength)
            clamped++
            traces += FillTrace(chapter, readOffset, "章内偏移越界，钳制到章界", nowMs)
        }

        // 前缀字数：落点章之前各章累计；比例 =（前缀 + 偏移）/ 总字数。
        val prefixBefore = lengths.take(chapter).sum()
        var fraction = (prefixBefore + offset).toFloat() / totalLength.toFloat()

        // 比例越界二次钳制：跨卷溢出（读穿末章 / 读到卷前）收回到 [0,1]。
        if (fraction < 0f || fraction > 1f) {
            fraction = fraction.coerceIn(0f, 1f)
            clamped++
            traces += FillTrace(chapter, offset, "阅读比例越界，钳制到 [0,1]", nowMs)
        }

        val segments = splitByFraction(fraction, policy.tolerance)
        val report = FillReport(
            chapterCount = lengths.count { it > 0 },
            segmentCount = segments.size,
            clampedOverflow = clamped,
            emptyBookFallback = false,
            traces = traces,
            nowMs = nowMs,
        )
        return FillOutcome(segments, fraction, report)
    }

    /**
     * 按落点比例拆已读 / 未读两段；贴边容差内归并成单段。
     * 为什么贴边归并：f 极接近 0 或 1 时再拆两段会出现不可见的幽灵短段，徒增渲染分支。
     */
    private fun splitByFraction(fraction: Float, tolerance: Float): List<FillSegment> =
        when {
            fraction <= tolerance -> listOf(FillSegment(0f, 1f, FillKind.Unread))
            fraction >= 1f - tolerance -> listOf(FillSegment(0f, 1f, FillKind.Read))
            else -> listOf(
                FillSegment(0f, fraction, FillKind.Read),
                FillSegment(fraction, 1f, FillKind.Unread),
            )
        }
}
