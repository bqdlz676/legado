package io.legado.app.core.host.tocdepth

/**
 * 目录标题层级推断模型。纯 JVM 纯数据：只做标题编号到层级深度的归约，
 * 不触碰 UI、平台类型与系统钟；本包独立声明编号方案与状态枚举。
 */

/** 编号方案：[JUAN_CN] 卷一；[ZHANG_CN] 第一章；[DOTTED] 1.2；[CN_DUN] 一、；[UNKNOWN] 异常编号。 */
enum class DepthScheme { JUAN_CN, ZHANG_CN, DOTTED, CN_DUN, UNKNOWN }

/**
 * 单条标题推断结果。
 *
 * @property title 原始标题（已去首尾空白）。
 * @property depth 层级深度：卷 0，章 1，子节 2；异常编号为 -1。
 * @property scheme 命中的编号方案。
 */
data class DepthEntry(val title: String, val depth: Int, val scheme: DepthScheme)

/** 推断结果快照。 */
data class DepthState(
    val entries: List<DepthEntry>,
    val degradedTitles: List<String>,
)

/** 事件封闭集合：迁移规则收口在 [TocDepthHost]。 */
sealed interface DepthEvent {
    /** 事件时刻：由调用方传入，宿主不取系统钟；各子事件缺省记 0L。 */
    val nowMs: Long

    /** 批量推断标题序列；nowMs 为调用方传入的事件时刻。 */
    data class Analyze(val titles: List<String>, override val nowMs: Long = 0L) : DepthEvent

    /** 追加单条标题参与推断。 */
    data class AnalyzeOne(val title: String, override val nowMs: Long = 0L) : DepthEvent

    /** 标题数据缺失 / 无法装载，落 Failed。 */
    data class DataMissing(val reason: String, override val nowMs: Long = 0L) : DepthEvent
}

/** 本包内收口标记。[PLAIN] 常规；[CLAMPED] 深度被钳制；[INVALID] 单条无法识别；[DEGRADED] 序列含异常编号。 */
enum class DepthMark { PLAIN, CLAMPED, INVALID, DEGRADED }

/** 宿主四态：[Ready] 全部识别；[Degraded] 含异常编号；[Empty] 零标题；[Failed] 数据缺失。 */
enum class DepthStage { Ready, Degraded, Empty, Failed }
