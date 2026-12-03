package io.legado.app.core.compute

import kotlin.math.max

/**
 * 翻章预取决策纯函数内核（零平台依赖，可纯 JVM 单测）。
 *
 * 为什么归 core：要不要在翻到下一章之前提前下载下一章，是由「阅读速度、剩余页数、
 * 章节剩余率、网络状态、缓存命中」五项输入推出的规则判定；不触碰平台网络栈、不读
 * 全局状态、不持有 `ConnectivityManager`。网络读数由接线层归一成本件的纯快照
 * [NetworkSnapshot] 后注入，本件不 import `android.*` 与 `io.legado.app.ui.*`。
 *
 * 〔判定口径〕
 * - 未知量一律用 `null` 显式表达，落 [PrefetchDecision.InsufficientData]；禁默认值兜底、
 *   禁猜一个速度 / 页数入账。
 * - 离线、计费网为强制不预取闸，优先级高于一切时机判断；缓存已命中则无需重复下载。
 * - 抖动抑制：原始候选决策须连续 [JITTER_STABLE_COUNT] 次与稳定决策同向，才允许翻转；
 *   未达次数前对外仍返回上一稳定决策，避免页间网络 / 节奏抖动导致预取反复横跳。
 */
object ChapterPrefetchPolicy {

    /**
     * 临近章末的剩余页数阈值（页）。
     *
     * 依据：单章通常 8–15 页，末 2 页发起预取可留出一章下载 / 解析余量；页数阈值与
     * [END_REMAINING_RATIO] 互为交叉校验，防止短章页数失真时单靠页数误判。阈值集中
     * 此处定义，分支内不散落魔法数。
     */
    const val END_REMAINING_PAGES: Int = 2

    /**
     * 临近章末的章节剩余率阈值（闭区间 [0,1]）。
     *
     * 依据：剩余率 ≤ 20% 视为已读到章尾附近；与 [END_REMAINING_PAGES] 同时满足才进入
     * 立即预取窗口，任一不满足走延后分支。
     */
    const val END_REMAINING_RATIO: Float = 0.2f

    /**
     * 阅读极慢阈值（秒 / 页）。
     *
     * 依据：正常翻页约 3–15 秒 / 页；平均每页耗时 ≥ 60 秒通常是长停、细读或卡住，
     * 预取紧迫性低，先不占带宽。阈值为推演默认档位，B 段可按真实阅读样本复核。
     */
    const val SLOW_PAGE_SECONDS: Float = 60f

    /**
     * 弱网下延后预取的页数（页）。
     *
     * 依据：弱网下载慢、易失败，推迟到更靠近章末时再发起，避免提前占用不稳定链路；
     * 延后量集中此处，不在分支里写死。
     */
    const val WEAK_DELAY_PAGES: Int = 3

    /**
     * 抖动抑制所需的连续一致次数。
     *
     * 依据：翻页节奏与网络状态在页间会抖动，单次判定易反复横跳；连续 2 次同向即可
     * 压住抖动，又不至于让决策迟滞太久。首次无历史状态时不经过抑制，候选直接生效。
     */
    const val JITTER_STABLE_COUNT: Int = 2

    /**
     * 网络状态纯快照（接线层把平台网络读数归一后传入；本件不持有任何平台连接类型）。
     *
     * @param offline true = 当前无可用网络；true 时强制不预取
     * @param metered true = 当前为计费网络（移动数据 / 按流量计费）；true 时按省流策略不预取
     * @param weak true = 链路质量弱（高延迟 / 高丢包）；true 时降级为延后预取而非立即预取
     */
    data class NetworkSnapshot(
        val offline: Boolean,
        val metered: Boolean,
        val weak: Boolean,
    )

    /**
     * 一次预取判定的输入快照；未知量用 `null` 显式表达，禁默认值兜底。
     *
     * @param averagePageSeconds 近窗平均每页耗时（秒）；`null` = 样本不足，落数据不足分支
     * @param remainingPages 本章剩余页数；`null` = 分页拓扑未给出，落数据不足分支
     * @param chapterRemainingRatio 本章剩余率，闭区间 [0,1]；越界 / NaN 落数据不足分支
     * @param network 网络状态快照
     * @param nextChapterCached true = 下一章正文已在缓存，无需重复预取
     */
    data class PrefetchInput(
        val averagePageSeconds: Float?,
        val remainingPages: Int?,
        val chapterRemainingRatio: Float,
        val network: NetworkSnapshot,
        val nextChapterCached: Boolean,
    )

    /**
     * 预取决策封闭四态：立即预取 / 延后 N 页 / 跳过（带原因）/ 数据不足（带原因）。
     * 四态互斥，禁 `null`、禁静默降级到默认动作。
     */
    sealed interface PrefetchDecision {

        /** 立即预取下一章：已进入章末窗口，链路与缓存条件均满足。 */
        data object PrefetchNext : PrefetchDecision

        /**
         * 延后预取：尚不到立即预取时机，翻 [delayPages] 页后再评估。
         *
         * @param delayPages 还需翻的页数；≥ 1，不允许 0 页延后（0 页即应走 [PrefetchNext]）
         * @param reason 延后原因（中文短句，可直接回源展示）
         */
        data class PrefetchAfter(
            val delayPages: Int,
            val reason: String,
        ) : PrefetchDecision

        /** 不预取：命中强制闸（离线 / 计费网 / 已缓存 / 极慢阅读），原因见 [reason]。 */
        data class Skip(val reason: String) : PrefetchDecision

        /** 数据不足：速度 / 页数 / 剩余率任一缺失或非法，待样本补齐后重试；本态不猜默认动作。 */
        data class InsufficientData(val reason: String) : PrefetchDecision
    }

    /**
     * 抖动抑制闸门的不可变状态；每次判定产出新状态，不就地改字段。
     *
     * @param stable 当前对外生效的稳定决策
     * @param pending 尚未达连续次数的候选决策；`null` = 无待翻转候选
     * @param streak 候选与稳定决策同向的连续次数；候选切换时清零重计
     */
    data class VerdictGate(
        val stable: PrefetchDecision,
        val pending: PrefetchDecision?,
        val streak: Int,
    ) {
        companion object {
            /** 无历史状态时的空闸门；首次候选直接成为稳定决策，不经过抑制。 */
            val EMPTY: VerdictGate? = null
        }
    }

    /**
     * 评估一次预取决策，返回「对外生效决策 + 更新后的闸门状态」。
     *
     * 判定顺序：强制闸（离线 / 计费 / 已缓存）→ 数据完整性闸（速度 / 页数 / 剩余率）→
     * 阅读节奏闸（极慢）→ 链路质量闸（弱网延后）→ 章末窗口判定。任一前置闸命中即收口，
     * 不继续向下折算。闸门抑制在原始候选之上叠加：未达 [JITTER_STABLE_COUNT] 次一致前，
     * 对外仍返回上一稳定决策。
     *
     * @param input 本次输入快照
     * @param gate 上一次闸门状态；`null` = 首次判定，候选直接生效
     */
    fun evaluate(
        input: PrefetchInput,
        gate: VerdictGate? = VerdictGate.EMPTY,
    ): Pair<PrefetchDecision, VerdictGate> {
        val candidate = rawDecision(input)
        if (gate == null) {
            val fresh = VerdictGate(stable = candidate, pending = null, streak = 1)
            return candidate to fresh
        }

        // 候选与稳定决策同向：累计连续次数，清掉待翻转候选，对外仍返回稳定决策。
        if (candidate == gate.stable) {
            val next = gate.copy(pending = null, streak = gate.streak + 1)
            return gate.stable to next
        }

        // 候选与上一待翻转候选同向：连续次数 +1；达阈值才把稳定决策翻成候选。
        if (gate.pending == candidate) {
            val nextStreak = gate.streak + 1
            return if (nextStreak >= JITTER_STABLE_COUNT) {
                val flipped = VerdictGate(stable = candidate, pending = null, streak = 1)
                candidate to flipped
            } else {
                gate.stable to gate.copy(pending = candidate, streak = nextStreak)
            }
        }

        // 候选换了方向：待翻转候选重置为新候选，连续次数从 1 重计，对外仍守住旧稳定决策。
        val next = gate.copy(pending = candidate, streak = 1)
        return gate.stable to next
    }

    /**
     * 原始候选决策（不含抖动抑制）；独立成函数便于单测逐项覆盖各闸口，闸门逻辑在
     * [evaluate] 里叠加。纯函数：不读时钟、不抛运行时异常，非法输入全部落 sealed 分支。
     */
    fun rawDecision(input: PrefetchInput): PrefetchDecision {
        val network = input.network

        // 强制闸一：离线无链路，下载无从谈起，强制不预取。
        if (network.offline) {
            return PrefetchDecision.Skip("离线网络，无可用链路，不发起预取")
        }
        // 强制闸二：计费网按省流策略不预取；用户可在设置层放开，本件只出规则建议。
        if (network.metered) {
            return PrefetchDecision.Skip("计费网络，按省流策略不预取")
        }
        // 强制闸三：下一章已在缓存，重复下载只耗流量，直接跳过。
        if (input.nextChapterCached) {
            return PrefetchDecision.Skip("下一章缓存已命中，无需重复预取")
        }

        // 数据闸一：阅读速度样本缺失 / 非正，无法估算停留时间，落数据不足而不是猜一个速度。
        val speed = input.averagePageSeconds
        if (speed == null || speed.isNaN() || speed <= 0f) {
            return PrefetchDecision.InsufficientData("阅读速度样本不足（averagePageSeconds=$speed），无法判断预取时机")
        }
        // 数据闸二：剩余页数未知，分页拓扑没给出，无法判断是否临近章末。
        val remaining = input.remainingPages
        if (remaining == null) {
            return PrefetchDecision.InsufficientData("剩余页数未知，无法判断预取时机")
        }
        if (remaining < 0) {
            return PrefetchDecision.InsufficientData("剩余页数为负（$remaining），分页口径异常")
        }
        // 数据闸三：章节剩余率越出 [0,1] 或 NaN，进度口径不可用。
        val ratio = input.chapterRemainingRatio
        if (ratio.isNaN() || ratio < 0f || ratio > 1f) {
            return PrefetchDecision.InsufficientData("章节剩余率 $ratio 越出闭区间 [0,1]")
        }

        // 节奏闸：极慢阅读说明用户长停 / 卡住，预取紧迫性低，先不占带宽。
        if (speed >= SLOW_PAGE_SECONDS) {
            return PrefetchDecision.Skip("阅读速度极慢（${speed} 秒/页），预取紧迫性低")
        }

        // 链路闸：弱网下载慢且易失败，延后到更靠近章末时再发起，不立即占链路。
        if (network.weak) {
            return PrefetchDecision.PrefetchAfter(
                delayPages = WEAK_DELAY_PAGES,
                reason = "弱网链路不稳，延迟 ${WEAK_DELAY_PAGES} 页再预取",
            )
        }

        // 章末窗口：页数阈值与剩余率阈值同时满足才立即预取；任一不满足延后。
        val nearEnd = remaining <= END_REMAINING_PAGES && ratio <= END_REMAINING_RATIO
        if (nearEnd) {
            return PrefetchDecision.PrefetchNext
        }

        // 延后量：距章末还剩多少页，扣掉立即预取阈值后即还需翻的页数；至少 1 页。
        val delay = max(1, remaining - END_REMAINING_PAGES)
        return PrefetchDecision.PrefetchAfter(
            delayPages = delay,
            reason = "尚距章末 $remaining 页，延后 $delay 页再预取",
        )
    }
}
