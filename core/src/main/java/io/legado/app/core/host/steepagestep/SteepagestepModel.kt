package io.legado.app.core.host.steepagestep

/**
 * 出汤程度五阶模型：按水温把沸汤切成初沸/蟹眼/鱼眼/涌泉/腾波五阶，附候汤动作提示。
 *
 * 为什么边界写进模型而不是散在判定代码：阶边界是业务口径，将来调温只改这一张表；
 * Host 只负责按表落阶，Stats 只负责计数，三层各自可单测。纯 JVM，无 IO 无时钟。
 */

/** 五阶：CHU_FEI 初沸；XIE_YAN 蟹眼（小泡）；YU_YAN 鱼眼（中泡）；YONG_QUAN 涌泉（连珠上冒）；TENG_BO 腾波（滚浪）。 */
enum class SteepStage {
    CHU_FEI,
    XIE_YAN,
    YU_YAN,
    YONG_QUAN,
    TENG_BO,
}

/** 候汤动作：WAIT 继续候汤；POUR 可注水；CHECK 待观察气泡；STEEP 出汤浸茶。 */
enum class StageAction {
    WAIT,
    CHECK,
    POUR,
    STEEP,
}

/** 归因码：OK 落阶成功；其余对应一类非法温度。 */
enum class StageReason {
    OK,
    TEMP_NAN,
    TEMP_INVALID,
    TEMP_OUT_OF_RANGE,
}

/**
 * 阶边界：lowInclusive 含、highExclusive 不含（左闭右开）。
 * 等值归属写死：边界温度归高阶——75.0 落蟹眼、85.0 落鱼眼、92.0 落涌泉、98.0 落腾波。
 * 为什么左闭右开：相邻两阶在边界上只允许一个归属，闭右端会让边界值同时命中两阶，落阶不确定。
 */
data class StageBoundary(
    val stage: SteepStage,
    val lowInclusive: Double,
    val highExclusive: Double,
    val label: String,
    val action: StageAction,
    val cue: String,
)

/** 落阶提示卡：阶名、动作、人读提示三件套，供前端候汤面板整卡取用。 */
data class StageCue(
    val stage: SteepStage,
    val label: String,
    val action: StageAction,
    val cue: String,
)

/** 落阶报告：判定结果与提示卡打包，跨层传递时一次取全，避免上层反复回表查边界。 */
data class StageReport(
    val result: StageResult,
    val cue: StageCue,
    val midpointC: Double,
)

/** 落阶结果：合法时带命中边界与动作提示；非法时 stage 回落 CHU_FEI 占位、valid=false，不返 null。 */
data class StageResult(
    val reason: StageReason,
    val stage: SteepStage,
    val boundary: StageBoundary?,
    val tempC: Double,
    val ordinal: Int,
    val valid: Boolean,
    val note: String,
) {
    companion object {
        /** 初始空态：未判定时的确定对象。 */
        fun initial(): StageResult = StageResult(
            reason = StageReason.TEMP_INVALID,
            stage = SteepStage.CHU_FEI,
            boundary = null,
            tempC = 0.0,
            ordinal = 0,
            valid = false,
            note = "尚未判定",
        )
    }
}

/** 温度物理界：低于 0℃ 不可能为汤，高于 110℃ 常压下不可能，落 OUT_OF_RANGE。 */
object StageBounds {
    const val TEMP_MIN: Double = 0.0
    const val TEMP_MAX: Double = 110.0

    /** 五阶顺序序号：与枚举声明顺序一致，跨阶比较用序号而非字符串。 */
    fun ordinalOf(stage: SteepStage): Int = when (stage) {
        SteepStage.CHU_FEI -> 0
        SteepStage.XIE_YAN -> 1
        SteepStage.YU_YAN -> 2
        SteepStage.YONG_QUAN -> 3
        SteepStage.TENG_BO -> 4
    }
}
