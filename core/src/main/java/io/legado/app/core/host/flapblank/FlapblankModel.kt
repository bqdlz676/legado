package io.legado.app.core.host.flapblank

/**
 * 护封空态 · 纯判定模型（为什么这样做：把三类空态归一成文案键与建议，收口成不可变快照；
 * 适用条件：纯 JVM 调度层，不读资源不弹文案，本包与其他 host 子包互不 import）。
 *
 * 三类空态：
 * - NO_COVER_WIDE：封面宽为 0，护封尚未落地；
 * - NO_FLAP_WIDE：折口宽为 0，勒口未展开；
 * - BAD_PAPER：纸厚为 0，厚度参数非法。
 */

/** 空态类别；NONE 表示当前无空态。 */
enum class BlankKind {
    NONE,
    NO_COVER_WIDE,
    NO_FLAP_WIDE,
    BAD_PAPER,
}

/**
 * 空态文案条目（不可变，外部只读）。
 *
 * @property kind 空态类别；@property textKey 文案资源键，接线侧按键取本地文案。
 * @property suggestion 给用户的处置建议；@property hint 调试用一句话定位信息。
 */
data class BlankEntry(
    val kind: BlankKind,
    val textKey: String,
    val suggestion: String,
    val hint: String,
) {

    companion object {

        /** 无空态条目：全空串，不用 null 兜底。 */
        fun none(): BlankEntry = BlankEntry(
            kind = BlankKind.NONE,
            textKey = "",
            suggestion = "",
            hint = "",
        )

        /** 封面宽为 0：护封尚未排版落地。 */
        fun noCover(coverW: Int): BlankEntry = BlankEntry(
            kind = BlankKind.NO_COVER_WIDE,
            textKey = "flap.blank.no_cover",
            suggestion = "护封尚未排版完成，请稍候再查看折口",
            hint = "coverW=$coverW",
        )

        /** 折口宽为 0：勒口未展开。 */
        fun noFlap(flapW: Int): BlankEntry = BlankEntry(
            kind = BlankKind.NO_FLAP_WIDE,
            textKey = "flap.blank.no_flap",
            suggestion = "勒口宽度为 0，请展开折口后再排书名",
            hint = "flapW=$flapW",
        )

        /** 纸厚为 0：厚度参数非法。 */
        fun badPaper(paperT: Int): BlankEntry = BlankEntry(
            kind = BlankKind.BAD_PAPER,
            textKey = "flap.blank.bad_paper",
            suggestion = "纸张厚度缺失，无法计算折口建议，请补录纸厚",
            hint = "paperT=$paperT",
        )
    }
}

/**
 * 空态结果快照（不可变，外部只读）。
 *
 * @property active 是否命中空态；@property kind 当前类别；@property entry 对应文案条目。
 */
data class BlankResult(
    val active: Boolean,
    val kind: BlankKind,
    val entry: BlankEntry,
)

/** 事件封闭集合：评估封面 / 折口 / 纸厚参数 / 复位；nowMs 由接线侧入参，Host 不取系统钟。 */
sealed interface FlapblankEvent {

    /** 评估空态；参数全整数，nowMs 仅打点。 */
    data class Evaluate(
        val coverW: Int,
        val flapW: Int,
        val paperT: Int,
        val nowMs: Long,
    ) : FlapblankEvent

    /** 复位到无空态；累计统计不清零。 */
    data object Reset : FlapblankEvent
}

/** 本包内收口标记：常规 / 命中空态 / 非法输入 / 被挡回 / 复位。 */
enum class FlapblankMark {

    /** 参数正常，无空态。 */
    PLAIN,

    /** 命中某一类空态。 */
    BLANK,

    /** 非法整数输入进 Failed。 */
    INVALID,

    /** Failed 下被挡回的动作。 */
    REJECTED,

    /** 复位事件。 */
    RESET,
}

/** 宿主四态：Ready（无空态）/ Degraded（预留可恢复降级）/ Empty（命中空态）/ Failed（非法输入）。 */
enum class FlapblankStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
