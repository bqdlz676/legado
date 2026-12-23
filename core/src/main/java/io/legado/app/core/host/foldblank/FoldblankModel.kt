package io.legado.app.core.host.foldblank

/**
 * 折角空态 · 纯判定模型（为什么这样做：把三类空态归一成文案键与建议，收口成不可变快照；
 * 适用条件：纯 JVM 调度层，不读资源不弹文案，本包与其他 host 子包互不 import）。
 *
 * 三类空态：
 * - NO_PAGE_WIDE：页面宽为 0，排版尚未落地；
 * - FOLD_OVERSIZE：折角边长超过页面宽或高；
 * - VERTEX_OOB：折角顶点越出页面边界。
 */

/** 空态类别；NONE 表示当前无空态。 */
enum class BlankKind {
    NONE,
    NO_PAGE_WIDE,
    FOLD_OVERSIZE,
    VERTEX_OOB,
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

        /** 页面宽为 0：排版尚未落地。 */
        fun noPage(pageW: Int): BlankEntry = BlankEntry(
            kind = BlankKind.NO_PAGE_WIDE,
            textKey = "fold.blank.no_page",
            suggestion = "页面尚未排版完成，请稍候再拖动折角",
            hint = "pageW=$pageW",
        )

        /** 折角边长超过页面宽或高。 */
        fun oversize(side: Int, pageW: Int, pageH: Int): BlankEntry = BlankEntry(
            kind = BlankKind.FOLD_OVERSIZE,
            textKey = "fold.blank.oversize",
            suggestion = "折角边长超出页面尺寸，请缩小折角",
            hint = "side=$side pageW=$pageW pageH=$pageH",
        )

        /** 折角顶点越出页面边界。 */
        fun vertexOob(vx: Int, vy: Int): BlankEntry = BlankEntry(
            kind = BlankKind.VERTEX_OOB,
            textKey = "fold.blank.vertex_oob",
            suggestion = "折角顶点越出页面边界，已自动收回页内",
            hint = "vertex=($vx,$vy)",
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

/** 事件封闭集合：评估一组页面 / 折边 / 顶点参数 / 复位；nowMs 由接线侧入参，Host 不取系统钟。 */
sealed interface FoldblankEvent {

    /** 评估空态；参数全整数，nowMs 仅打点。 */
    data class Evaluate(
        val pageW: Int,
        val pageH: Int,
        val side: Int,
        val vx: Int,
        val vy: Int,
        val nowMs: Long,
    ) : FoldblankEvent

    /** 复位到无空态；累计统计不清零。 */
    data object Reset : FoldblankEvent
}

/** 本包内收口标记：常规 / 命中空态 / 非法输入 / 复位。 */
enum class FoldblankMark {

    /** 参数正常，无空态。 */
    PLAIN,

    /** 命中某一类空态。 */
    BLANK,

    /** 非法整数输入进 Failed。 */
    INVALID,

    /** 复位事件。 */
    RESET,
}

/** 宿主四态：Ready（无空态）/ Degraded（折边过大可恢复）/ Empty（无页面或顶点越界）/ Failed。 */
enum class FoldblankStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
