package io.legado.app.ui.book.read.ink

/**
 * 壳层纯裁决（阶段三 W79，纯 JVM 纯函数，不触 Compose / Android / 时钟 / 随机数）。
 *
 * 背景：[InkReaderShell] 的壳侧镜像状态此前只在 Composable 内联，路由 / 清理口径
 * 不可离线单测（W76：壳 0 覆盖）。本件把三件纯裁决抽出来：
 *  1. 气泡三路由状态迁移（[BubbleMirror]）：requestBubble / onCenterTap / dismissBubble；
 *  2. 翻页 / 外部关闭后的镜像清理清单（[cleanupFor]）：按触发源返回要清的项名；
 *  3. 槽宽表回落口径（[slotWidthsOrEmpty]）：不可用时回落空表，保持 W23 现行为。
 *
 * 本件不持 View / Context / 状态句柄；同入参幂等，可离线单测。
 */
internal object InkShellDecide {

    // ── 1. 气泡镜像状态机 ────────────────────────────────────────────────

    /**
     * 壳侧气泡镜像状态（纯数据，不引用 Compose / Android 类型）。
     *
     * @property Empty 无气泡；[Visible.anchorToken] 标识锚点（对应 CharHit 命中坐标）。
     * 同一时刻只允许一个气泡。
     */
    sealed interface BubbleMirror {
        /** 无气泡。 */
        data object Empty : BubbleMirror

        /** 气泡可见。 */
        data class Visible(val anchorToken: Int) : BubbleMirror
    }

    /** 路由裁决结果：迁移后的下一态；[allowed] 表示本次迁移是否被规则接受。 */
    data class BubbleRoute(
        val next: BubbleMirror,
        val allowed: Boolean,
    )

    /** 合法锚点下界：token ≥ 0 为有效命中；负值 / 越界锚点视为非法请求。 */
    internal const val MIN_VALID_ANCHOR_TOKEN: Int = 0

    /**
     * requestBubble 路由：
     *  - 有效锚点（token ≥ 0）：Empty → Visible(token)；已 Visible → 仍 Visible，
     *    锚点刷新为新命中（重复 request 只换锚点，不叠第二个气泡）；
     *  - 非法锚点（token < 0）：拒绝，状态保持不变，[BubbleRoute.allowed] = false。
     */
    fun requestBubble(current: BubbleMirror, anchorToken: Int): BubbleRoute {
        if (anchorToken < MIN_VALID_ANCHOR_TOKEN) {
            return BubbleRoute(current, allowed = false)
        }
        return BubbleRoute(BubbleMirror.Visible(anchorToken), allowed = true)
    }

    /**
     * onCenterTap 路由：
     *  - 命中（token 非空且 ≥ 0）→ 出气泡，口径同 [requestBubble]；
     *  - 点空白（token = null）→ 关闭气泡：Visible → Empty；Empty → Empty 空操作。
     *  - 非法锚点（token < 0）拒绝，状态不变。
     */
    fun onCenterTap(current: BubbleMirror, anchorToken: Int?): BubbleRoute {
        if (anchorToken == null) {
            return BubbleRoute(BubbleMirror.Empty, allowed = true)
        }
        return requestBubble(current, anchorToken)
    }

    /**
     * dismissBubble 路由：Visible → Empty；Empty → Empty 空操作。
     * 关闭不存在的气泡是幂等空操作（不报错、不视为非法迁移），[BubbleRoute.allowed] = true。
     */
    fun dismissBubble(current: BubbleMirror): BubbleRoute =
        BubbleRoute(BubbleMirror.Empty, allowed = true)

    // ── 2. 镜像清理清单 ──────────────────────────────────────────────────

    /** 清理触发源。 */
    enum class CleanupTrigger {
        /** 翻页 / 滚动计数变化（pageTick / scrollTick）：气泡立刻关闭。 */
        PAGE_TURN,

        /** 宿主外部关闭（返回键 / 进度跳转 / 章切换）：灌入内容变 null，壳侧镜像同步清。 */
        EXTERNAL_CLOSE,

        /** 正常路径：内容非空，镜像不动。 */
        NORMAL,
    }

    /** 壳侧镜像可清理项（项名即状态槽位）。 */
    enum class CleanItem {
        /** 气泡锚点：可见锚点 / 命中坐标镜像。 */
        BUBBLE_ANCHOR,
    }

    /**
     * 按触发源返回要清理的镜像项清单（纯数据；不执行清理）。
     *
     * - [CleanupTrigger.PAGE_TURN]：清 [CleanItem.BUBBLE_ANCHOR]；
     * - [CleanupTrigger.EXTERNAL_CLOSE]：清 [CleanItem.BUBBLE_ANCHOR]；
     * - [CleanupTrigger.NORMAL]：清单为空（内容非空，展示状态仍由宿主灌入）。
     */
    fun cleanupFor(trigger: CleanupTrigger): Set<CleanItem> = when (trigger) {
        CleanupTrigger.PAGE_TURN,
        CleanupTrigger.EXTERNAL_CLOSE -> setOf(CleanItem.BUBBLE_ANCHOR)
        CleanupTrigger.NORMAL -> emptySet()
    }

    // ── 3. 槽宽表回落口径 ────────────────────────────────────────────────

    /**
     * 槽宽表装配（保持 W23 现行为）：宽度表裁决可用 → 原样返回；不可用 → 回落空表，
     * 预截断整条路径不触发（不按行宽均分兜底）。
     *
     * @param slotWidthsDp 六槽净宽 dp 表（页眉 0/1/2、页脚 3/4/5）。
     * @param usable [InkChromeLayout.widthTableUsable] 裁决结果。
     */
    fun slotWidthsOrEmpty(slotWidthsDp: List<Float>, usable: Boolean): List<Float> =
        if (usable) slotWidthsDp else emptyList()
}
