package io.legado.app.core.host.cacheclean

/**
 * 清理流程阶段：空闲 / 扫描中 / 清理中 / 完成 / 失败。
 */
enum class CleanPhase {
    /** 空闲：尚未扫描或已复位。 */
    IDLE,

    /** 扫描中：已拿到条目清单，等待点选清理。 */
    SCANNING,

    /** 清理中：已点选类目，正在回收字节。 */
    CLEANING,

    /** 完成：可清条目已收口（含无可清条目的直接完成）。 */
    DONE,

    /** 失败：清理途中报错，已回收字节保留不回滚。 */
    FAILED,
}

/**
 * 单条缓存条目。
 *
 * @property category 类目名（与点选集合同名匹配）。
 * @property sizeBytes 占用字节数。
 * @property `protected` 保护标记：为 true 时即使被点选也不清，计 skippedProtected。
 */
data class CacheItem(
    val category: String,
    val sizeBytes: Long,
    val `protected`: Boolean,
)

/**
 * 清理快照（不可变，外部只读）。
 *
 * @property phase 当前流程阶段。
 * @property items 扫描拿到的条目清单（件内复制，不就地改调用方原表）。
 * @property freedBytes 已回收字节；不超过可清总和。
 * @property progress 进度 = freedBytes / 可清总和；可清总和为 0 时直接记 1.0。
 */
data class CleanState(
    val phase: CleanPhase,
    val items: List<CacheItem>,
    val freedBytes: Long,
    val progress: Float,
)

/**
 * 清理事件封闭集合：视觉侧只负责把扫描结果 / 点选 / 进度回报翻译成事件，
 * 迁移规则收口在 [CacheCleanHost]。
 */
sealed interface CacheCleanEvent {

    /** 扫描结果回报；空清单进入无可清支路。 */
    data class ScanResult(val items: List<CacheItem>) : CacheCleanEvent

    /** 点选类目开始清理；非 SCANNING 态被拒。 */
    data class StartClean(val categories: Set<String>) : CacheCleanEvent

    /** 单条清理完成回报，携带回收字节。 */
    data class ItemCleaned(val bytes: Long) : CacheCleanEvent

    /** 清理失败；保留已回收字节进入 FAILED。 */
    data class Fail(val reason: String) : CacheCleanEvent

    /** 复位到初始快照；累计统计不清零。 */
    data object Reset : CacheCleanEvent
}

/** 本包内收口标记：最近一条事件的处置结果。 */
enum class CleanMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 保护类目被点选后跳过。 */
    SKIPPED_PROTECTED,

    /** 回收字节超出可清总和，被钳到上限。 */
    CLAMPED,

    /** 事件被拒收（非扫描态启动清理等）。 */
    REJECTED,

    /** 可清总和为 0，直接完成。 */
    EMPTY_CLEAN,

    /** 非法字节回报。 */
    INVALID,

    /** 流程落失败。 */
    FAILED,
}

/**
 * 宿主显式状态：
 * - [Ready] 常规；
 * - [Degraded] 出现过保护跳过或字节钳制；
 * - [Empty] 无可清条目；
 * - [Failed] 清理途中报错。
 */
enum class CleanStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
