package io.legado.app.ui.dict

/**
 * 释义分栏分配的不可变模型、sealed 结论、拒绝原因码与集中阈值（纯 Kotlin，不碰 Compose、
 * 平台视图与富文本解析）。
 *
 * 为什么存在：一条词条的释义条数可能较多，半屏面板可用高度有限；给定「释义条数、可用高度、
 * 单条估高、最大栏数、最小栏高」后，需要纯算术地决定分几栏、每栏几条、每栏多高、末栏余量
 * 多少。这类几何决策若用可空字段加布尔承载，超界与非法输入会藏进默认值兜底；本件把每个出口
 * 钉成 sealed 分支，消费方按态穷尽，禁 `null` 兜底、禁静默降级、禁猜默认栏。分配规则纯函数
 * 见 [SenseColumnAllocator]。
 *
 * 〔分工边界〕
 * - 义项排序、归一去重与长度 / 条数裁剪归 core 侧 `DictSenseRanker`；词条层候选匹配归
 *   [DictLookupState]；释义文本内查询词命中高亮归 [DictHitLocator]；义项块展开 / 折叠可见性
 *   归 [SenseExpandMachine]；面板下拉手势关闭 / 回弹判决归 [DictSheetDismissDecider]；
 *   词库条目批次字节分片归 core 侧 `DictSharder`。本件只做「条数 × 高度 → 分栏几何」分配，
 *   不解析字典原文、不查词、不接视图着色与滚动同步。
 *
 * 〔封闭集锚点（W21）〕最大栏数上限沿用既有 60 量级口径，锚
 * `app/src/main/java/io/legado/app/ui/dict/DictLookupState.kt:77`（`MAX_QUERY_LENGTH = 60`，
 * 单屏可同时陈列的条目类硬上限）；其余输入量（可用高度、单条估高、最小栏高）由接线层按实测
 * 度量注入，本件不预设默认尺寸。
 *
 * 纯 JVM 可测：不 import `android.*` / `androidx.*` / `io.legado.app.ui.book.*`，
 * 可被纯 JVM 单测与未来任何宿主复用。
 */

/**
 * 分栏分配集中阈值：魔法数只在此处出现一次，改口径只改本对象，分配器与调用方不散落。
 */
object SenseColumnLimits {

    /**
     * 最大栏数硬上限：传入 `maxColumns` 为 0 或超过本值即落
     * [SenseColumnRejectKind.COLUMN_LIMIT_INVALID] 拒绝态，不静默钳到上限。
     *
     * 锚 `app/src/main/java/io/legado/app/ui/dict/DictLookupState.kt:77`：该处
     * `MAX_QUERY_LENGTH = 60` 是单屏可同时陈列条目类的硬上限；本件栏数上限沿用同一 60 量级，
     * 取值须落在该常量范围内，不另起一档。
     */
    const val MAX_COLUMN_COUNT: Int = 60
}

/**
 * 拒绝类别封闭枚举：与 sealed [SenseColumnResult.Rejected] 分支一一对应；新增类别只在此处追加。
 */
enum class SenseColumnRejectKind {

    /** 释义条数为 0（含负数）：无释义可分栏，不猜默认栏。 */
    EMPTY_SENSES,

    /** 可用高度非正（0 或负数）：无合法陈列高度口径。 */
    AVAILABLE_HEIGHT_NON_POSITIVE,

    /** 单条估高非正（0 或负数）：无合法单条高度口径，不猜默认行高。 */
    ITEM_HEIGHT_NON_POSITIVE,

    /** 最大栏数为 0，或超 [SenseColumnLimits.MAX_COLUMN_COUNT] 上限。 */
    COLUMN_LIMIT_INVALID,

    /** 最小栏高为负，或大于可用高度：单栏最低陈列高度放不进可用空间。 */
    MIN_HEIGHT_EXCEEDS_AVAILABLE,

    /** 收缩后栏高为负 / 超可用高度：单条即超高、所需栏数超上限，或合并栏数后某栏高度越界，
     *  末栏余量算出来为负；不在内核硬塞或静默截断释义。 */
    COLUMN_HEIGHT_NEGATIVE,
}

/**
 * 一条拒绝记录：定位到触发输入与类别，供上游核对脏数据或抬高上限；不猜意图、不降级成默认分配。
 *
 * @property kind 拒绝类别，封闭枚举
 * @property reason 具体原因一句话，可直接回源核对
 * @property supplied 触发本次拒绝的输入值；类别与单一数值无关时为 `null`
 */
data class SenseColumnOffense(
    val kind: SenseColumnRejectKind,
    val reason: String,
    val supplied: Int?,
)

/**
 * 落定后的一栏：持有条数与按单条估高折算的栏高；不可变，序号从 1 起按落定次序编号。
 *
 * @property index 栏序号，从 1 起；输出按序号升序稳定排列，不依赖 hash 序
 * @property senseCount 本栏释义条数；与本栏 [height] 满足 `height = senseCount × 单条估高`
 * @property height 本栏高度（与可用高度、单条估高同单位）；由条数折算，不另接视图度量
 */
data class SenseColumnSlot(
    val index: Int,
    val senseCount: Int,
    val height: Int,
)

/**
 * 分栏分配结论（sealed 两态；调用方按态分支，不允许把任一态读成 `null` 或空列表兜底）。
 *
 * 两态互斥：
 * - [Allocated]：输入全部过闸，栏数、每栏条数与高度、末栏余量均已落定；
 * - [Rejected]：六类非法 / 超界输入之一命中，整案不做分配，逐条带原因交上游修正。
 */
sealed interface SenseColumnResult {

    /**
     * 分配成功态：各栏条数与高度已平衡落定，末栏余量为可用高度减去末栏高度。
     *
     * @property columnCount 栏数，与 [slots] 长度一致
     * @property slots 各栏清单；顺序即落定次序，序号从 1 起
     * @property lastColumnRemainder 末栏余量：`可用高度 − 末栏高度`；构造时保证非负
     * @property totalHeight 各栏高度合计；条数守恒：各栏 [SenseColumnSlot.senseCount] 之和等于输入条数
     * @property senseCount 输入释义总条数
     */
    data class Allocated(
        val columnCount: Int,
        val slots: List<SenseColumnSlot>,
        val lastColumnRemainder: Int,
        val totalHeight: Int,
        val senseCount: Int,
    ) : SenseColumnResult

    /**
     * 拒绝态：输入不合法或超界，整案不做分配；记下类别与触发值，交上游修正数据源或抬高上限。
     *
     * @property reason 整案拒绝原因概述
     * @property offenses 逐条非法记录清单（类别 / 原因 / 触发值）
     */
    data class Rejected(
        val reason: String,
        val offenses: List<SenseColumnOffense>,
    ) : SenseColumnResult
}
