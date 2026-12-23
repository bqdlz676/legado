package io.legado.app.core.host.chapblank

/** 章节过渡空态收口：纯 JVM 纯数据，本包独立声明记录、事件、标记与四态，不引用其他 host 包。 */

/**
 * 空态种类：文案键与建议值在本包内收口，壳层只回显，不自行拼文案。
 *
 * @property textKey 文案资源键。
 * @property suggested 修复建议值。
 */
enum class BlankKind(
    val textKey: String,
    val suggested: String,
) {
    /** 时长非法：durationMs 必须为正。 */
    BAD_DURATION("chap.blank.duration.invalid", "durationMs > 0"),

    /** 画布为 0：宽高都必须为正。 */
    ZERO_CANVAS("chap.blank.canvas.zero", "width > 0 且 height > 0"),

    /** 进度越界：progress 必须落在 0..1000。 */
    OUT_OF_RANGE("chap.blank.progress.range", "progress 落在 0..1000"),
}

/**
 * 单条空态记录：种类名、文案键、建议值逐项对应。
 *
 * @property kind 空态种类名。
 * @property textKey 文案资源键。
 * @property suggested 修复建议值。
 */
data class BlankEntry(
    val kind: String,
    val textKey: String,
    val suggested: String,
)

/**
 * 空态帧快照：entries 为当前仍未消除的空态清单。
 *
 * @property entries 活跃空态记录。
 * @property checked 是否已经跑过至少一次校验。
 */
data class BlankFrame(
    val entries: List<BlankEntry>,
    val checked: Boolean,
)

/** 事件封闭集合：壳层发动作，迁移规则收口在 [ChapblankHost]。 */
sealed interface BlankEvent {
    /** 校验时长；非正则落 BAD_DURATION 空态。 */
    data class CheckDuration(val durationMs: Long) : BlankEvent

    /** 校验画布宽高；任一非正则落 ZERO_CANVAS 空态。 */
    data class CheckCanvas(
        val width: Int,
        val height: Int,
    ) : BlankEvent

    /** 校验进度；越界落 OUT_OF_RANGE 空态。 */
    data class CheckProgress(val progress: Int) : BlankEvent

    /** 复位：清空活跃空态（累计统计不清零）。 */
    data object Reset : BlankEvent
}

/** 处置标记：PLAIN 常规；DURATION 时长空态；CANVAS 画布空态；RANGE 进度空态；OFF 未校验。 */
enum class BlankMark {
    PLAIN,
    DURATION,
    CANVAS,
    RANGE,
    OFF,
}

/**
 * 宿主显式四态：[Ready] 全部通过；[Degraded] 曾出现空态现已恢复；[Empty] 存在活跃空态；[Failed] 内部收口失败保留位。
 */
sealed interface BlankStage {

    data object Ready : BlankStage

    data object Degraded : BlankStage

    data object Empty : BlankStage

    data object Failed : BlankStage
}
