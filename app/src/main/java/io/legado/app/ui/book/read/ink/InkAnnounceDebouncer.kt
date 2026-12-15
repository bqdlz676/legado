package io.legado.app.ui.book.read.ink

/**
 * 翻页短播报的去抖 / 复位策略状态机（纯 JVM，无 Compose / View / 全局时钟单例，可离线单测）。
 *
 * 背景（验收第四轮 P1）：连翻时每个 pageTick 同步覆写 LiveRegion 文案，TalkBack 的 Polite
 * live region 连续更新会叠念；旧实现只做到「不重复章名」，没有 latest-only 窗口。本件把
 * 「窗口内只留最后一次、静默后落地末页、离开就绪态清空旧页序」三条规则收成一处，壳层只做
 * 驱动与文案挂载，决策不分散在 Composable 里。
 *
 * 时间源注入：默认读系统时钟；单测传入手动时钟逐拍推进，断言全程不许 sleep。
 */
object InkAnnouncePolicy {

    /**
     * 去抖窗口（毫秒）：最后一次翻页后静默满这个时长才落地播报。
     *
     * 取值理由：人手连点 / 快速 fling 的相邻翻页间隔多落在 120~200ms，窗口必须盖过这段连击，
     * 否则叠念压不住；同时窗口不能太长——单发翻页后用户等待播报的感知延迟不宜超过约 0.25s。
     * 220ms 取在两者之间：单发只多等一个短窗口，连击窗口内只保留末页一句。
     */
    const val DEBOUNCE_MS = 220L
}

/**
 * 播报去抖状态机：一个实例对应阅读壳一条播报链路；首帧忽略、窗口挂起、就绪态落地、非就绪态复位。
 *
 * @param clock 时间源（毫秒）；默认系统时钟，单测可换手动时钟。
 */
class InkAnnounceDebouncer(
    private val clock: () -> Long = { System.currentTimeMillis() },
) {
    private var initialSkipped = false

    /** 窗口内待落地的末页文案；null 表示没有待播。 */
    private var pendingLabel: String? = null

    /** 最近一次就绪事件的时间戳（毫秒），窗口裁决用。 */
    private var lastEventAtMs = 0L

    /** 当前已挂到 LiveRegion 节点上的文案；null = 节点不挂描述，不残留旧页序。 */
    var announcedLabel: String? = null
        private set

    /**
     * 记录一次翻页 / 滚动 tick。
     *
     * @param state 宿主现取的就绪态（本件不存章 / 页第二份镜像）。
     * @param labelOf 就绪态 → 短播报文案的装配器；壳层接 [InkA11y.announcePage]。
     * @return 本次 tick 的裁决：首帧忽略 / 窗口内挂起 / 离开就绪态复位。
     */
    fun onTick(
        state: InkTextPageState,
        labelOf: (InkTextPageState.Ready) -> String,
    ): Decision {
        // 首帧（进书即触发的那次 tick）：不播报，避免进书自念一页；与旧壳层口径一致。
        if (!initialSkipped) {
            initialSkipped = true
            return Decision.IgnoredInitial
        }
        if (state !is InkTextPageState.Ready) {
            // 离开就绪态（无书 / 无章 / 空文 / 排版失败）：待播与已播一并清空，
            // 隐藏节点不许残留上一章 / 上一页页序文案。
            pendingLabel = null
            announcedLabel = null
            return Decision.Reset
        }
        pendingLabel = labelOf(state)
        lastEventAtMs = clock()
        return Decision.Pending
    }

    /**
     * 窗口静默裁决：距最近一次事件已满 [InkAnnouncePolicy.DEBOUNCE_MS] → 待播文案落地为已播；
     * 未到期返回 null（仍挂起）。落地后待播清空，重复 settle 不会二次播报同一句。
     *
     * @return 本次新落地的文案；没有新落地（未到期 / 已播过 / 已复位）时为 null。
     */
    fun settle(nowMs: Long): String? {
        val pending = pendingLabel ?: return null
        if (nowMs - lastEventAtMs < InkAnnouncePolicy.DEBOUNCE_MS) return null
        announcedLabel = pending
        pendingLabel = null
        return announcedLabel
    }

    /** 兜底复位：壳层离开组合 / 切章时主动清掉待播与已播，不留旧页序。 */
    fun reset() {
        pendingLabel = null
        announcedLabel = null
    }

    /** tick 裁决结果：供壳层决定是否挂起 delay、是否清空节点描述。 */
    sealed interface Decision {
        /** 首帧：忽略，不挂描述。 */
        data object IgnoredInitial : Decision

        /** 就绪态：文案挂在去抖窗口内，静默满窗后落地。 */
        data object Pending : Decision

        /** 非就绪态：已复位为空，节点不挂描述。 */
        data object Reset : Decision
    }
}
