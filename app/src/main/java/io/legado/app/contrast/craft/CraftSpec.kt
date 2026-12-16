package io.legado.app.contrast.craft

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

    /** 1 - v：反向补数归一（墨杏旧机墨密项 (1f - dot) × 0.4）。 */
    Complement,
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
        CraftNorm.Complement -> 1f - v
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
    /**
     * 幂等命中后是否早退（不累计 clamped / flag / 计数）。
     * 为什么要有：茜素红旧机命中幂等后仍走完钳制与泛紫计数，只把标记改成 IDEMPOTENT；
     * 其余五台旧机命中即早退——这是行为差异，不是实现细节，必须由数据表声明。
     */
    val idempotentEarlyReturn: Boolean = true,
    /**
     * 钳制命中时还计不计阈值标记计数。
     * 为什么要有：墨杏 / 地沥青 / 石青旧机用 `when { clamped -> ...; flag -> ... }` 互斥记数，
     * 同事件既钳制又命中闸门时只记 clamped；锑黄墨 / 茜素红 / 墨灰用独立 if，两者都记。
     */
    val flagCountWhenClamped: Boolean = true,
    /**
     * 闸门是否要求第二参数已设置过。
     * 为什么要有：石青旧机 `efflorescent = washKnown && wash <= 2 && powder > 40`，
     * 漂洗未设置时即使 powder > 40 也不得判返碱。
     */
    val gateRequiresSecondaryKnown: Boolean = false,
    /**
     * 第一参数幂等判定是否额外要求第二参数原始值未被钳过（raw == clamped）。
     * 为什么要有：墨杏旧机 `rawDot == dot` 拿上一次墨密的原始入参比当前钳制值，
     * 越界的一次墨密会让随后的同果数事件不再算幂等——这是旧机既有口径，须逐事件保留。
     */
    val idempotentRequiresSecondaryUnclamped: Boolean = false,
    /**
     * 第一参数成功时是否把第二参数原始值同步回当前钳制值（rawB = b）。
     * 为什么要有：墨杏旧机 onSetFruits 末尾 `rawDot = dot`，会让下一次墨密比较的基准变成钳制值。
     */
    val resyncSecondaryRawOnPrimarySuccess: Boolean = false,
    /**
     * 参数未设置时对外快照 / 归一采用的取值（对齐旧机字段初值）。
     * 为什么要有：地沥青旧机 mesh 初值与 Reset 后都是 MESH_MIN=80，
     * 不是 0；不声明默认值，Reset 后的快照 b 与沉厚度都会跟旧机分叉。
     */
    val defaultPrimary: Float = 0f,
    val defaultSecondary: Float = 0f,
)
