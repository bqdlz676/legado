package io.legado.app.core.host.bodycrackblank

/**
 * 六种兜底注记模型。
 *
 * 口径：本包只做瓮器成型的异常输入兜底，绕开陶碗、瓷枕、陶俑、窑变、蒸笼等既有四包。
 * 设计铁律：六种异常输入各返回一个确定对象，字段非 null、数值不残留 NaN，
 * 全程不抛异常；上游凭 reasonCode 判断走了哪条兜底分支。
 */

/** 兜底原因码。 */
object BlankReason {
    /** 正常：三项均在合法区间，未触发兜底。 */
    const val NORMAL = 0

    /** 空瓮坯：三项全为零，尚未投料成型。 */
    const val EMPTY_BLANK = 1

    /** 零口沿径：口沿径为零，其余两项尚可。 */
    const val ZERO_MOUTH = 2

    /** 负器高：器高为负，轮廓方向非法。 */
    const val NEG_HEIGHT = 3

    /** 参数全 NaN：三项均为非数值，无法参与任何推算。 */
    const val ALL_NAN = 4

    /** 极巨：任一项超出上限。 */
    const val OVER_MAX = 5

    /** 极微：任一项为正但低于下限。 */
    const val UNDER_MIN = 6

    /** 原因码到中文名的映射，便于报表直接展示。 */
    fun labelOf(code: Int): String {
        return when (code) {
            NORMAL -> "正常"
            EMPTY_BLANK -> "空瓮坯"
            ZERO_MOUTH -> "零口沿径"
            NEG_HEIGHT -> "负器高"
            ALL_NAN -> "参数全 NaN"
            OVER_MAX -> "极巨超上限"
            UNDER_MIN -> "极微低于下限"
            else -> "未知兜底"
        }
    }
}

/** 兜底用区间常量，与形制包口径一致；本包自持一份，避免跨包耦合。 */
object BlankBounds {
    const val BELLY_MIN = 60.0
    const val BELLY_MAX = 600.0
    const val MOUTH_MIN = 20.0
    const val MOUTH_MAX = 400.0
    const val HEIGHT_MIN = 60.0
    const val HEIGHT_MAX = 800.0
}

/**
 * 兜底结果对象。
 *
 * @param rawBelly / rawMouth / rawHeight 原始入参，NaN 已在落对象前清成 0。
 * @param safeBelly / safeMouth / safeHeight 清洗后的量纲：越界值按区间夹紧，
 *        负值与 NaN 归零，供下游在不崩溃的前提下做降级展示。
 * @param reasonCode 兜底原因码，见 BlankReason。
 * @param reasonLabel 原因中文名。
 */
data class BodyCrackBlankModel(
    val rawBelly: Double,
    val rawMouth: Double,
    val rawHeight: Double,
    val safeBelly: Double,
    val safeMouth: Double,
    val safeHeight: Double,
    val reasonCode: Int,
    val reasonLabel: String
) {
    /** 是否触发了兜底；正常件为 false。 */
    val isFallback: Boolean
        get() = reasonCode != BlankReason.NORMAL

    companion object {
        /** 全零兜底对象，作为各失败分支的统一起点。 */
        fun zero(reasonCode: Int): BodyCrackBlankModel {
            return BodyCrackBlankModel(
                rawBelly = 0.0,
                rawMouth = 0.0,
                rawHeight = 0.0,
                safeBelly = 0.0,
                safeMouth = 0.0,
                safeHeight = 0.0,
                reasonCode = reasonCode,
                reasonLabel = BlankReason.labelOf(reasonCode)
            )
        }
    }
}

/** 兜底严重级别：用于上游决定提示样式，阻断级不得进入后续成型推算。 */
enum class BlankSeverity {
    /** 提示：空态类，不影响数据结构。 */
    INFO,

    /** 警告：量纲异常但可夹紧降级展示。 */
    WARNING,

    /** 阻断：量纲非法或非数值，禁止送入形制推算。 */
    BLOCK
}

/** 原因码到严重级别的映射表。 */
object BlankSeverityMap {

    /** 按原因码取级别；未知码归阻断，宁可拦错不可放行。 */
    fun of(reasonCode: Int): BlankSeverity {
        return when (reasonCode) {
            BlankReason.NORMAL, BlankReason.EMPTY_BLANK -> BlankSeverity.INFO
            BlankReason.ZERO_MOUTH, BlankReason.OVER_MAX, BlankReason.UNDER_MIN -> BlankSeverity.WARNING
            BlankReason.NEG_HEIGHT, BlankReason.ALL_NAN -> BlankSeverity.BLOCK
            else -> BlankSeverity.BLOCK
        }
    }

    /** 是否阻断：阻断级返回 true，上游据此跳过形制推算。 */
    fun isBlocking(reasonCode: Int): Boolean {
        return of(reasonCode) == BlankSeverity.BLOCK
    }

    /** 六类兜底原因码的固定顺序，供直方图按序渲染。 */
    fun orderedReasons(): List<Int> {
        return listOf(
            BlankReason.EMPTY_BLANK,
            BlankReason.ZERO_MOUTH,
            BlankReason.NEG_HEIGHT,
            BlankReason.ALL_NAN,
            BlankReason.OVER_MAX,
            BlankReason.UNDER_MIN
        )
    }

    /** 原因码在固定顺序中的位次；不在表内返回 -1，便于排序时排到末尾。 */
    fun orderIndex(reasonCode: Int): Int {
        return orderedReasons().indexOf(reasonCode)
    }
}
