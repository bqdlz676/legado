package io.legado.app.core.host.thumbblank

/** 进度条空态判定：纯 JVM 纯整数判定，本包独立声明记录、事件与四态，不引用其他 host 包。 */

/** 空态类别：OK 常规；NO_PAGES 无章节；NO_TRACK 轨道未量出；OUT_OF_RANGE 页码越界；FAILED 参数异常。 */
enum class BlankKind {
    OK,
    NO_PAGES,
    NO_TRACK,
    OUT_OF_RANGE,
    FAILED,
}

/**
 * 空态帧快照：类别、文案键与建议一次带出，外部只读。
 *
 * @property kind 空态类别。
 * @property copyKey 文案键，供接线侧接多语言资源。
 * @property suggestion 兜底建议文案；常规态为空串。
 * @property totalPages 本次评估的总页数。
 * @property trackLength 本次评估的轨道长度。
 * @property currentPage 本次评估的当前页号。
 */
data class BlankFrame(
    val kind: BlankKind,
    val copyKey: String,
    val suggestion: String,
    val totalPages: Int,
    val trackLength: Int,
    val currentPage: Int,
)

/** 事件封闭集合：壳层发动作，空态收口在 [ThumbblankHost]。 */
sealed interface BlankEvent {
    /** 评估三种空态；nowMs 为时刻入参，供接线侧打点。 */
    data class Evaluate(
        val totalPages: Int,
        val trackLength: Int,
        val currentPage: Int,
        val nowMs: Long,
    ) : BlankEvent

    /** 复位：清空评估结果（累计统计不清零）。 */
    data object Reset : BlankEvent
}

/** 处置标记：PLAIN 常规；EMPTY 落入空态；FAILED 参数异常；OUT 页码越界。 */
enum class BlankMark {
    PLAIN,
    EMPTY,
    FAILED,
    OUT,
}

/**
 * 宿主显式四态：[Ready] 常规；[Degraded] 出现过页码越界空态；[Empty] 无章节或轨道未就绪；[Failed] 参数异常。
 */
sealed interface BlankStage {

    data object Ready : BlankStage

    data object Degraded : BlankStage

    data object Empty : BlankStage

    data object Failed : BlankStage
}
