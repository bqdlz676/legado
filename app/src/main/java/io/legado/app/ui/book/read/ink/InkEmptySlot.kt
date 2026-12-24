package io.legado.app.ui.book.read.ink

/**
 * 阅读页整页居中空态的唯一出口裁决（互斥闸，wip/zr-fb2）。
 *
 * 为什么要有这件：原先三个整页空态出口各自独立判定——文字面通用空态（[InkTextPageSurface]，
 * 文案出自 [InkEmptyStates]）、横排正文空（壳 BODY 块，文案出自 [HorizontalEmptyStates]）、
 * 离线无缓存整页空态（壳 NoCache 块，文案出自 [InkOfflinePolicy]）——同一时刻可能两层甚至
 * 三层文案同盒居中叠放，互相抢注意力。本件把三路信号收成一个单值结果，壳层只渲染胜出的
 * 那一路，不在各处各写一份 if。
 *
 * 优先级（自上而下，前序命中即返回，同屏绝不出现第二个整页空态）：
 *  1. [OfflineNoCache] 离线无缓存：最具体的整页故障（断网 + 本章未下载），自带重试入口；
 *     它压过通用「章节还没载入」与横排「本章暂无正文」——后两句解释不了断网这一根因。
 *  2. [HorizontalBody] 横排正文空：横排模式特有；章已就绪但正文空白，文案要提示
 *     「古籍竖排请切回竖排」，通用空态给不出模式口径。
 *  3. [Generic] 通用空态：无书 / 无章 / 空章 / 排版失败，最不具体，末位兜底。
 *  4. [Ready] 就绪：不出任何整页空态层（顶部横幅类提示不在本闸管辖，与整页空态不同槽位）。
 */
sealed interface InkEmptySlot {

    /** 就绪：无整页空态，正常翻页不闪空态层。 */
    data object Ready : InkEmptySlot

    /** 通用空态：文字面四类边界，文案由 [InkEmptyStates] 按 [state] 出。 */
    data class Generic(val state: InkTextPageState) : InkEmptySlot

    /** 横排正文空：文案由 [HorizontalEmptyStates] 出。 */
    data class HorizontalBody(val hint: HorizontalEmptyStates.HorizontalEmptyHint) : InkEmptySlot

    /** 离线无缓存整页空态：文案由 [InkOfflinePolicy] 出。 */
    data class OfflineNoCache(val hint: InkEmptyStates.InkEmptyHint) : InkEmptySlot
}

/**
 * 三路空态信号 → 唯一胜出出口的纯函数裁决；不读网络、不碰模型字段，可离线单测。
 */
object InkEmptySlotArbitrator {

    /**
     * @param offlineOutcome 离线策略裁决结果；只有 [InkOfflinePolicy.OfflineOutcome.NoCache]
     *        需要整页空态出口，其余结果交顶部横幅 / 正文既有通道，不占用整页居中槽位。
     * @param bodyHint 横排正文空提示；null = 竖排或正文就绪。
     * @param pageState 文字面就绪度归类（无书 / 无章 / 空章 / 排版失败 / 就绪）。
     */
    fun decide(
        offlineOutcome: InkOfflinePolicy.OfflineOutcome,
        bodyHint: HorizontalEmptyStates.HorizontalEmptyHint?,
        pageState: InkTextPageState,
    ): InkEmptySlot {
        // 1. 离线无缓存最优先：根因最具体且自带重试，先于横排 / 通用两路居中出口压住。
        InkOfflinePolicy.hintOf(offlineOutcome)?.let { hint ->
            return InkEmptySlot.OfflineNoCache(hint)
        }
        // 2. 横排正文空次之：模式特有口径，横排 + 章就绪正文空白时才命中。
        bodyHint?.let { hint ->
            return InkEmptySlot.HorizontalBody(hint)
        }
        // 3. 通用空态末位兜底：非就绪才出；就绪直接回落 [Ready]，不在翻页时闪空态。
        if (pageState !is InkTextPageState.Ready) {
            return InkEmptySlot.Generic(pageState)
        }
        return InkEmptySlot.Ready
    }
}
