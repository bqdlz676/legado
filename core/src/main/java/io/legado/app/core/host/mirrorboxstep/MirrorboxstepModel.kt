package io.legado.app.core.host.mirrorboxstep

/**
 * 妆容浓淡阶次包（mirrorboxstep）：把一个归一化浓淡值切到五阶，纯计算、不碰 IO。
 * 口径：取值域 [0,1]，0 最素、1 最酽；四条分界把区间切成五段。
 */

/** 处理三态：Empty 未喂入；Ready 落阶成立；Failed 归因到越界或非有限。 */
enum class MirrorboxstepStage {
    Empty,
    Ready,
    Failed
}

/** 归因错误码：越界 / 非有限一律返码不抛，上层按码兜底。 */
enum class MirrorboxstepCode {
    Ok,
    NonFinite,
    OutOfRangeLow,
    OutOfRangeHigh
}

/**
 * 五阶枚举：素 / 淡 / 匀 / 浓 / 酽。
 * index 与落阶序号一一对应，label 为对外展示的阶名，不另散字符串。
 */
enum class MirrorboxStep(val label: String, val index: Int) {
    Su("素", 0),
    Dan("淡", 1),
    Yun("匀", 2),
    Nong("浓", 3),
    Yan("酽", 4);

    companion object {
        /** 按序号反查；越界序号返回 null，由调用方决定兜底，不在枚举内硬塞默认值。 */
        fun byIndex(index: Int): MirrorboxStep? = entries.firstOrNull { it.index == index }
    }
}

/**
 * 一次落阶的不可变结果。
 * @param lower 本段下界（含），upper 本段上界（不含，末段酽含上界 1）
 * @param boundaryHit 原值是否正好压在某条分界上，便于统计临界归属
 */
data class MirrorboxstepModel(
    val stage: MirrorboxstepStage,
    val code: MirrorboxstepCode,
    val raw: Double,
    val step: MirrorboxStep,
    val index: Int,
    val lower: Double,
    val upper: Double,
    val boundaryHit: Boolean,
    val message: String
) {
    companion object {
        /** 空态占位：阶次默认素、区间全零，供无数据时直接持有，不出 null。 */
        val Empty = MirrorboxstepModel(
            stage = MirrorboxstepStage.Empty,
            code = MirrorboxstepCode.Ok,
            raw = 0.0,
            step = MirrorboxStep.Su,
            index = 0,
            lower = 0.0,
            upper = 0.0,
            boundaryHit = false,
            message = "empty"
        )
    }
}
