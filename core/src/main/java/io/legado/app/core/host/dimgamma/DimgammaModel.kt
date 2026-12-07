package io.legado.app.core.host.dimgamma

/**
 * 伽马校正查表纯数据模型（纯 JVM，不碰平台取色）。
 *
 * 本包解决的问题：给定护眼档位与色温偏置，经内置查表与伽马校正收口出 RGB 三通道
 * 增益整数（0–255）；档位表、偏置方向与越界钳制规则全部封在 [DimgammaHost]。
 * 独立声明事件、标记与状态枚举，不引用其他 host 包。
 */

/** 伽马档位：SOFT 柔化 / STANDARD 标准 / VIVID 鲜活。 */
enum class GammaGrade {
    SOFT,
    STANDARD,
    VIVID,
}

/**
 * RGB 三通道增益（不可变，通道域 [0, 255]）。
 *
 * @property r 红通道增益。
 * @property g 绿通道增益。
 * @property b 蓝通道增益。
 */
data class GammaGain(
    val r: Int,
    val g: Int,
    val b: Int,
)

/**
 * 伽马查表快照（不可变，外部只读）。
 *
 * @property grade 当前档位。
 * @property bias 色温偏置，合法域 [-100, 100]；正值偏暖（R 抬 B 压），负值偏冷。
 * @property gamma 伽马系数，合法域 [1.0, 2.6]。
 * @property gain 三通道增益整数。
 */
data class GammaState(
    val grade: GammaGrade,
    val bias: Int,
    val gamma: Float,
    val gain: GammaGain,
)

/** 事件封闭集合：壳层发动作，迁移规则收口在 [DimgammaHost]。 */
sealed interface DimgammaEvent {
    /** 切换伽马档位。 */
    data class SetGrade(val grade: GammaGrade) : DimgammaEvent

    /** 下发色温偏置，合法域 [-100, 100]。 */
    data class SetTempBias(val bias: Int) : DimgammaEvent

    /** 下发伽马系数，合法域 [1.0, 2.6]。 */
    data class SetGamma(val gamma: Float) : DimgammaEvent

    /** 复位到未初始化态。 */
    data object Reset : DimgammaEvent
}

/** 本包内收口标记：常规 / 被拒 / 非法 / 越界钳制 / 色温偏移 / 命中档位表。 */
enum class DimgammaMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非法输入（非有限浮点等），状态不变并进 Failed。 */
    INVALID,

    /** 偏置或伽马越界被钳在合法域内。 */
    CLAMPED,

    /** 色温偏置改动了通道增益。 */
    SHIFTED,

    /** 切换档位并命中内置查表。 */
    TABLEHIT,
}

/** 宿主四态：Ready / Degraded（越界钳制）/ Empty（未设档位）/ Failed（携带 reason）。 */
enum class DimgammaStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
