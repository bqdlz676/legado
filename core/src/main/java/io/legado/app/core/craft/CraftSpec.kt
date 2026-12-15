package io.legado.app.core.craft

import kotlin.math.abs

/**
 * 通用工艺状态机的声明式规格层。
 *
 * 约束：本文件与 [CraftKernel] 内不得出现任何具体物料专属分支；
 * 物料差异全部以参数形式落在 [CraftSpecs] 的数据表行内。
 * 主代码只依赖 Kotlin 标准库（kotlin.math），不引入 Android / Compose / Room。
 */

/** 单侧参数归一方式。kernel 按枚举分支计算，枚举本身不含物料名。 */
enum class CraftNorm {

    /** 原值恒等归一。 */
    Identity,

    /** (max - v)/(max - min)：细度类反向归一。 */
    InverseSpan,

    /** 1 - |v - ideal|/spread：离差类归一。 */
    IdealGap,

    /** v / base：比率类归一。 */
    Ratio,
}

/** 阈值闸门取值来源。 */
enum class CraftGateSource {

    /** 读第一参数。 */
    ParamA,

    /** 读第二参数。 */
    ParamB,

    /** 读折算后的指标值。 */
    Metric,
}

/** 闸门比较符。 */
enum class CraftCmp { GT, LE }

/** 标记裁决顺序：钳制先于阈值标记，或阈值标记先于钳制。 */
enum class CraftMarkOrder { ClampedFirst, FlagFirst }

/** 阈值计数落在哪一侧事件。 */
enum class CraftCountSide {

    /** 两侧成功事件都计。 */
    Both,

    /** 仅第一参数事件计。 */
    PrimaryOnly,

    /** 仅第二参数事件计。 */
    SecondaryOnly,
}

/** 阈值计数触发口径。 */
enum class CraftTrigger {

    /** 每次成功命中都重复计数。 */
    Repeated,

    /** 仅 false→true 跃迁时计一次。 */
    Edge,
}

/** 幂等比对口径：原始入参比对，或钳制后值比对。 */
enum class CraftIdempotentCompare { Raw, Clamped }

/** 单侧参数规格。 */
data class CraftParamSpec(
    val min: Float,
    val max: Float,
    val norm: CraftNorm,
    val weight: Float,
    /** Ratio 归一基准；其余归一方式忽略。 */
    val base: Float = 1f,
    /** IdealGap 理想值；其余归一方式忽略。 */
    val ideal: Float = 0f,
    /** IdealGap 离差满档跨度；其余归一方式忽略。 */
    val spread: Float = 1f,
    /** 旧机该参数为整型（事件入参 Int），kernel 内部仍以 Float 承载。 */
    val isInteger: Boolean = false,
) {

    /** 按本侧归一方式把钳制后的值折算成指标分量。 */
    fun normalize(v: Float): Float = when (norm) {
        CraftNorm.Identity -> v
        CraftNorm.InverseSpan -> (max - v) / (max - min)
        CraftNorm.IdealGap -> 1f - abs(v - ideal) / spread
        CraftNorm.Ratio -> v / base
    }

    /** 钳到本侧区间。 */
    fun clamp(v: Float): Float = v.coerceIn(min, max)
}

/** 单条闸门比较：阈值 + 比较符。 */
data class CraftGateCheck(val threshold: Float, val cmp: CraftCmp) {

    fun test(v: Float): Boolean = when (cmp) {
        CraftCmp.GT -> v > threshold
        CraftCmp.LE -> v <= threshold
    }
}

/**
 * 整物料规格。
 *
 * @param gateSource 闸门读值来源
 * @param checkA 作用于第一参数（Metric 来源时作用于指标值）的闸门；null 表示该侧不参与
 * @param checkB 作用于第二参数的闸门；null 表示该侧不参与
 * @param requireBothKnownForIdempotent 幂等判定是否要求两侧参数都已设置
 * @param rejectAfterFailed 进入 Failed 后，非 Reset 事件是否拒收
 * @param rejectSecondBeforeFirst 第一参数未设时，第二参数事件是否拒收
 * @param finiteCheckPrimary 第一参数是否做非有限浮点（NaN/Inf）检查
 * @param finiteCheckSecondary 第二参数是否做非有限浮点检查
 */
data class CraftSpec(
    val material: String,
    val primary: CraftParamSpec,
    val secondary: CraftParamSpec,
    val gateSource: CraftGateSource,
    val checkA: CraftGateCheck? = null,
    val checkB: CraftGateCheck? = null,
    val markOrder: CraftMarkOrder = CraftMarkOrder.ClampedFirst,
    val countSide: CraftCountSide = CraftCountSide.Both,
    val trigger: CraftTrigger = CraftTrigger.Repeated,
    val idempotentCompare: CraftIdempotentCompare = CraftIdempotentCompare.Raw,
    val requireBothKnownForIdempotent: Boolean = true,
    val rejectAfterFailed: Boolean = true,
    val rejectSecondBeforeFirst: Boolean = true,
    val finiteCheckPrimary: Boolean = true,
    val finiteCheckSecondary: Boolean = true,
    /** 第一参数事件是否在幂等判定前置位 known 标记（对齐各旧机 fruitKnown / coverKnown 顺序）。 */
    val primaryKnownBeforeIdempotent: Boolean = false,
)
