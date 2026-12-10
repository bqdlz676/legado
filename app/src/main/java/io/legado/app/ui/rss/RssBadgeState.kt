package io.legado.app.ui.rss

/**
 * RSS 订阅未读角标「展示决策」的 sealed 状态模型、拒绝原因码与集中阈值定义
 * （纯 Kotlin，纯整数算术，不碰平台 / 视图类型）。
 *
 * 为什么存在：列表 / 订阅页角标需要把「未读数 → 渲染哪一类角标」的裁决从 ViewModel 抽成无状态
 * 纯逻辑。若用一个可空 Int 加默认文案，负数、缺失计数、合计溢出 Int、零未读隐藏、恰等于上限、
 * 超上限截断六类边界都会藏进默认值兜底；本件把每个出口钉成 sealed 分支，消费方按态穷尽，
 * 禁 `null` 兜底、禁默认值降级、禁静默夹取。
 *
 * 〔六类语义边界，写进 KDoc，测试逐条对照〕
 * 1. 未读数为负 → [RssBadgeState.Rejected]，原因码 [RssBadgeRejectKind.NEGATIVE_COUNT]；
 * 2. 计数为 0 → [RssBadgeState.Hidden]，角标不渲染（不是文案 "0"）；
 * 3. 恰等于上限 → [RssBadgeState.Shown]，展示原计数（不拼 "+"）；
 * 4. 超上限 → [RssBadgeState.Capped]，展示「上限+」文案，完整合计随态保留；
 * 5. 多源合计溢出 Int 范围 → [RssBadgeState.Rejected]，[RssBadgeRejectKind.INT_OVERFLOW]；
 * 6. 单源计数缺失（入参未提供）→ [RssBadgeState.Rejected]，
 *    [RssBadgeRejectKind.MISSING_SOURCE_COUNT]。
 *
 * 〔分工〕本件只定义状态、原因码与阈值；守卫顺序与裁决规则见 [RssBadgeFormatter]。
 * 台账链路迁移（到达 / 已读 / 清组 / 跨组移动）归 [UnreadCounter] 与 [UnreadGroupState]，
 * 本件不迁移台账、不读时钟、不联网、不持有视图。
 *
 * 〔纯度〕本件零平台依赖：不 import `android.*` / `androidx.*` / `io.legado.app.ui.*`
 * （包声明 `io.legado.app.ui.rss` 非 import；同包类型可直接引用）。
 */

/**
 * 未读角标集中阈值：魔法数只在此处出现一次，改口径只改本对象，调用方与测试都回源这里。
 */
object RssBadgeLimits {

    /**
     * 默认展示上限：单源计数或多源合计超过此值时角标封顶为「[DEFAULT_DISPLAY_LIMIT]+」。
     *
     * 〔W21 锚点〕规格切片全目录无 RSS 未读角标条数上限条目：切片-09 阅读页竖排、切片-10
     * 书架页、切片-25 卡片设计规格只定阅读进度竖线（已读朱砂 / 未读云灰），不定角标计数；
     * 兜底取通用角标惯例 99，与既有台账件
     * `app/src/main/java/io/legado/app/ui/rss/UnreadGroupState.kt:27`
     * `UnreadLimits.MAX_UNREAD_DISPLAY = 99` 同值，待规格件确认后回源改一处。
     * 本件上限同时由入参传入，此常量仅作缺省值。
     */
    const val DEFAULT_DISPLAY_LIMIT: Int = 99
}

/** 角标裁决拒绝原因码：与 [RssBadgeState.Rejected] 分支一一对应，供上层按码分支提示。 */
enum class RssBadgeRejectKind {

    /** 计数推导结果为负（单源或某一源未读数 < 0）。 */
    NEGATIVE_COUNT,

    /** 某一源计数在入参中缺失（`null`），不按 0 静默补值。 */
    MISSING_SOURCE_COUNT,

    /** 多源合计超过 Int 取值范围，不回绕、不截断成任意 Int。 */
    INT_OVERFLOW,

    /** 展示上限入参非正（≤ 0），裁决无法进行。 */
    LIMIT_NON_POSITIVE,

    /** 其余未归类非法入参。 */
    OTHER,
}

/**
 * 未读角标裁决状态（sealed 四态；调用方按分支穷尽，禁 `null` 兜底、禁静默降级）。
 */
sealed interface RssBadgeState {

    /** 角标隐藏：未读合计为 0，上层不渲染角标视图，不出 "0" 文案。 */
    data object Hidden : RssBadgeState

    /**
     * 展示原计数：未读合计在 1..limit（含恰等于上限），不拼截断符。
     *
     * @property count 未读合计（台账完整口径，未截断）
     * @property limit 本次裁决使用的展示上限（入参传入）
     * @property label 角标文案；等于 count 的十进制串
     */
    data class Shown(
        val count: Int,
        val limit: Int,
        val label: String,
    ) : RssBadgeState

    /**
     * 超上限截断：未读合计 > limit；文案封「limit+」，完整合计随态保留，不静默丢计数。
     *
     * @property total 未读合计（完整口径，未封顶）
     * @property limit 本次裁决使用的展示上限（入参传入）
     * @property label 角标文案；形如「99+」
     */
    data class Capped(
        val total: Int,
        val limit: Int,
        val label: String,
    ) : RssBadgeState

    /**
     * 拒绝：入参或推导结果越界；不产出角标文案，原因码与说明随态携带，禁默认值兜底。
     *
     * @property kind 细分拒绝码
     * @property reason 可展示的拒绝原因说明
     */
    data class Rejected(
        val kind: RssBadgeRejectKind,
        val reason: String,
    ) : RssBadgeState
}
