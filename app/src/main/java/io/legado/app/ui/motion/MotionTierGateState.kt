package io.legado.app.ui.motion

/**
 * 动效降级档判定 · 状态与结论封闭集合（纯 Kotlin，零 android / androidx 依赖，JVM 可直测）。
 *
 * 〔为什么需要本件〕上层一次交互动效给定一段**任意基准时长**与**高 / 中 / 低**档位（可带降级
 * 系数），需要先过一道换算闸：把基准时长换算成实际取用时长，低档退化为零时长即时切换；任何
 * 输入缺陷都必须落到显式拒绝态，不允许 `null`、不允许静默降级、不允许默认值兜底。选档策略
 * （偏好 / 帧率 / 省电归并）归 `core/motion/MotionTierPolicy.kt`，本件只承接「基准 → 实际
 * 时长」的判定结论与状态轨迹，两类职责不互换。
 *
 * 〔六类边界 · 各走 sealed 拒绝态〕
 * 1. 基准时长非正：[Rejected.BaseDurationNonPositive]；
 * 2. 档位未知：[Rejected.UnknownTier]（给了档位名但识别不出三档之一）；
 * 3. 降级系数越界：[Rejected.CoefficientOutOfBounds]；
 * 4. 换算后时长超上限：[Rejected.DurationOverCap]；
 * 5. 时长为零但档位非低：[Rejected.ZeroDurationNotLow]；
 * 6. 档位输入缺失：[Rejected.TierMissing]（未给档位或档位名空白）。
 *
 * 〔纯度承诺〕本件只声明类型与数据，无 IO、无时钟、无随机、无可变全局；不 import
 * `android.*` / `androidx.*`。
 */

/**
 * 判定档位枚举：高 / 中 / 低三档；降级沿单向向下，低档为下限。
 *
 * @param label 档位中文名（留痕与调试用）
 * @param tierFactor 档位因子：基准时长先乘此因子，再乘降级系数；低档因子为 0，退化为即时切换
 */
enum class MotionGateTier(
    val label: String,
    val tierFactor: Float,
) {
    /** 高档：保留满时长，因子 1.0。 */
    HIGH("高", 1.0f),

    /** 中档：压缩到基准的七成，因子 0.7。 */
    MID("中", 0.7f),

    /** 低档：零时长即时切换，因子 0.0，无中间帧。 */
    LOW("低", 0.0f),
}

/**
 * 一次判定的纯数据输入；调用方负责采集，本件不读系统信号。
 *
 * @param baseDurationMillis 基准时长（毫秒）；必须为正，非正走拒绝态
 * @param tierLabel 档位名原文；`null` 或空白走 [Rejected.TierMissing]，识别不出走 [Rejected.UnknownTier]
 * @param coefficient 降级系数（0.0..1.0，含端点）；1.0 表示不再额外压缩，越界走拒绝态
 */
data class MotionTierGateRequest(
    val baseDurationMillis: Long,
    val tierLabel: String?,
    val coefficient: Float,
)

/**
 * 判定结论封闭集合：收口只出一项；正常收口为 [Accepted]，其余六类边界各为一个拒绝分支。
 * 禁 `null`、禁静默降级、禁空白态。
 */
sealed interface MotionTierGateResult {

    /**
     * 正常收口：基准时长已按档位因子与降级系数换算为实际取用时长。
     *
     * @param tier 最终档位
     * @param baseDurationMillis 入参基准时长（毫秒）
     * @param coefficient 入参降级系数
     * @param convertedDurationMillis 换算后实际时长（毫秒）；低档恒为 0
     * @param dropToTerminal 是否直落终态：低档或结果为零显式为 true，无中间帧
     * @param notes 换算 / 降级原因留痕；无附加说明时为空表
     */
    data class Accepted(
        val tier: MotionGateTier,
        val baseDurationMillis: Long,
        val coefficient: Float,
        val convertedDurationMillis: Long,
        val dropToTerminal: Boolean,
        val notes: List<String>,
    ) : MotionTierGateResult

    /** 拒绝分支封闭集合：六类边界各一项，[reason] 写明可回源的口径，不猜档、不夹取。 */
    sealed interface Rejected : MotionTierGateResult {

        /**
         * 档位输入缺失：未给档位或档位名空白；与「给了但识别不出」的 [UnknownTier] 区分。
         *
         * @param reason 缺失口径的可读说明
         */
        data class TierMissing(val reason: String) : Rejected

        /**
         * 档位未知：档位名已给，但不属于高 / 中 / 低三档任一别名。
         *
         * @param rawLabel 入参档位名原文（留痕，便于回源脏值）
         * @param reason 识别口径的可读说明
         */
        data class UnknownTier(val rawLabel: String, val reason: String) : Rejected

        /**
         * 基准时长非正：基准时长 ≤ 0；无过渡时长不属于本闸换算范围。
         *
         * @param baseDurationMillis 入参基准时长（毫秒）
         * @param reason 非正口径的可读说明
         */
        data class BaseDurationNonPositive(
            val baseDurationMillis: Long,
            val reason: String,
        ) : Rejected

        /**
         * 降级系数越界：系数不在 [MotionTierGateCalculator.COEFFICIENT_MIN,
         * MotionTierGateCalculator.COEFFICIENT_MAX] 闭区间内。
         *
         * @param coefficient 入参系数原文
         * @param reason 越界口径的可读说明
         */
        data class CoefficientOutOfBounds(
            val coefficient: Float,
            val reason: String,
        ) : Rejected

        /**
         * 换算后时长超上限：结果大于 [MotionTierGateCalculator.MAX_CONVERTED_DURATION_MILLIS]；
         * 拒绝而非静默夹取，由调用方回退基准档位或上报。
         *
         * @param convertedMillis 超上限的换算结果（毫秒）
         * @param capMillis 时长上限锚点（毫秒）
         * @param reason 超上限口径的可读说明
         */
        data class DurationOverCap(
            val convertedMillis: Long,
            val capMillis: Long,
            val reason: String,
        ) : Rejected

        /**
         * 时长为零但档位非低：换算结果为零，却落在高档 / 中档；零时长属低档即时切换语义，
         * 二者不一致即拒绝，避免把非低档误判成瞬时切换。
         *
         * @param tier 入参档位
         * @param reason 不一致口径的可读说明
         */
        data class ZeroDurationNotLow(val tier: MotionGateTier, val reason: String) : Rejected
    }
}

/**
 * 状态机轨迹：从等待输入，到收齐输入待换算，到收口落结论；不支持回退、不支持重复迁移。
 *
 * - [Idle]：尚未提交判定；
 * - [Checking]：输入已收齐，正在按固定守卫序换算；
 * - [Closed]：判定收口，结论落 [MotionTierGateResult]，轨迹终止。
 */
sealed interface MotionTierGateState {

    /** 等待基准时长与档位输入。 */
    object Idle : MotionTierGateState

    /**
     * 输入已收齐、待换算。
     *
     * @param request 本次判定的纯数据输入
     */
    data class Checking(val request: MotionTierGateRequest) : MotionTierGateState

    /**
     * 判定收口，轨迹终止。
     *
     * @param result 收口结论（正常 [MotionTierGateResult.Accepted] 或某一拒绝分支）
     */
    data class Closed(val result: MotionTierGateResult) : MotionTierGateState
}
