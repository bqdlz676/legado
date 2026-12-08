package io.legado.app.core.host.umbribarchordstep

import kotlin.math.isNaN

/**
 * 糊纸分阶注记模型。
 * 口径：以伞缘相邻伞骨的弧向间距为分阶依据，切五阶——削骨、钻孔、穿线、糊纸、刷油。
 * 本模型只做工艺分阶注记，不接平台依赖，越界以错误码返回确定对象，不抛异常。
 */

/** 错误码表：0 成功，其余标记输入越界或非数值。 */
object StepErrorCode {
    const val OK = 0
    const val RIBS_INVALID = 1
    const val RADIUS_INVALID = 2
    const val NAN_INPUT = 3
}

/**
 * 分阶区间与边界常量。
 * 四档边界（米）：0.030 / 0.060 / 0.100 / 0.150，把间距切成五段。
 * 边界归属写死为「上界归低阶」：间距恰等于边界值时，归入索引更小的那一阶。
 * 理由：边界样品的备料与加工余量按低一档已足够，归低阶可避免同一把伞在
 * 相邻两阶之间反复横跳；测试用等值归属断言把这条口径锁死。
 */
object StepSpec {
    const val RIBS_MIN = 4
    const val RIBS_MAX = 32
    const val RADIUS_MIN = 0.10
    const val RADIUS_MAX = 0.80
    const val BOUNDARY_1 = 0.030
    const val BOUNDARY_2 = 0.060
    const val BOUNDARY_3 = 0.100
    const val BOUNDARY_4 = 0.150

    /** 五阶名称，下标 0 对应第 1 阶，顺序即工序顺序。 */
    val STAGES = listOf("削骨", "钻孔", "穿线", "糊纸", "刷油")

    /** 偏紧阈值：间距低于档中位线七成记偏紧。 */
    const val TIGHT_RATIO = 0.7

    /** 偏松阈值：间距高于档中位线三成记偏松。 */
    const val LOOSE_RATIO = 1.3

    /** 骨数是否合法，单独抽出供宿主与测试复用。 */
    fun ribsInRange(ribs: Int): Boolean = ribs in RIBS_MIN..RIBS_MAX

    /** 半径是否合法。 */
    fun radiusInRange(radius: Double): Boolean =
        !radius.isNaN() && radius >= RADIUS_MIN && radius <= RADIUS_MAX
}

/**
 * 单档区间描述：lo/hi 为本阶间距边界，closedUpper 表示上界闭合（归本阶）。
 * 第 5 阶为开区间上不封顶，hi 记边界 4，closedUpper 为 false。
 */
data class StepBand(
    val index: Int,
    val name: String,
    val lo: Double,
    val hi: Double,
    val closedUpper: Boolean,
)

/** 分阶输入：伞面半径、伞骨数。 */
data class StepInput(
    val radius: Double,
    val ribs: Int,
)

/**
 * 分阶结果。
 * stageIndex 从 1 起编号；spacing 为实算弧向间距；bandLo/bandHi 为本阶区间。
 * 越界时仍返回确定对象，stageIndex 记 0，message 标明原因。
 */
data class StepResult(
    val code: Int,
    val stageIndex: Int,
    val stageName: String,
    val spacing: Double,
    val bandLo: Double,
    val bandHi: Double,
    val message: String,
) {
    val ok: Boolean
        get() = code == StepErrorCode.OK
}

/**
 * 分阶派生视图：给实算间距对照所在档的中位线，标出偏紧/适中/偏松。
 * deviation 为间距相对档中位线的偏移比例，便于排产时识别临界样本。
 */
data class StepView(
    val stageIndex: Int,
    val spacing: Double,
    val bandCenter: Double,
    val deviation: Double,
    val fit: String,
)

/** 分阶统计快照条目。 */
data class StepSample(
    val spacing: Double,
    val stageIndex: Int,
    val ok: Boolean,
)

/** 分阶口径说明：写明间距算法与边界归属，便于复盘核对。 */
object StepBasis {
    const val SPACING_NOTE = "伞骨间距 = 2*PI*radius/ribs（伞缘弧向间距）"
    const val BOUNDARY_NOTE = "边界值上界归低阶：恰等于边界归入索引更小的一阶"
    const val CATALOG_NOTE = "五档区间由四条边界切出，第 5 阶上不封顶"
}
