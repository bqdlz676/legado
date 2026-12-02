package io.legado.app.core.motion

/**
 * 动效档位与降级策略（core 纯 JVM 内核 · 只算参数，不做动画）。
 *
 * 〔为什么需要本文件〕上层一次交互动效需要落到哪一档（完整 / 精简 / 关闭）、用多长时长、
 * 是否启用弹簧、是否直落终态；档位又受三股力量拉扯：用户显式选档、运行期帧率信号、
 * 省电信号。本件把「三股输入 → 唯一 sealed 结论」的归并规则收成纯函数簇，视觉层只消费
 * 结论数值，不再各自判降级口径。
 *
 * 〔分工边界〕本件只产出档位、时长、弹簧开关、直落终态标记与留痕；不持有动画实现，
 * 不读系统帧率 / 时钟 / 电池状态，所有信号由调用方作为纯数据传入。
 *
 * 〔纯度承诺〕无 IO、无 clock、无随机、无可变全局；同一 [MotionTierRequest] 两次
 * [decide] 必得同一 [MotionTierResult]。不 import `android.*` / `androidx.*` /
 * `io.legado.app.ui.*`。
 */
object MotionTierPolicy {

    // —— 档位基准参数与阈值集中定义（只此一处，禁散落魔法数）——

    /** 完整档基准时长（毫秒）：细节动效与弹簧都保留。 */
    const val FULL_DURATION_MILLIS: Long = 300L

    /** 精简档基准时长（毫秒）：保留过渡，去掉弹簧与冗余幅度。 */
    const val REDUCED_DURATION_MILLIS: Long = 180L

    /** 关闭档基准时长（毫秒）：无过渡，直落终态。 */
    const val OFF_DURATION_MILLIS: Long = 0L

    /** 低帧判定阈值（fps）：样本低于此值才计入「连续低帧」窗口。 */
    const val LOW_FPS_THRESHOLD: Double = 45.0

    /** 连续低帧窗口长度（帧）：最近 N 帧全部低于阈值才触发降一档。 */
    const val LOW_FPS_WINDOW: Int = 3

    /** 合法帧率下界（fps）：样本 ≤ 此值判非法。 */
    const val FPS_MIN: Double = 0.0

    /** 合法帧率上界（fps）：样本 > 此值判非法。 */
    const val FPS_MAX: Double = 240.0

    /**
     * 动效档位枚举：完整 / 精简 / 关闭三档，降级沿此顺序单向向下，关闭为下限。
     *
     * @param baseDurationMillis 该档基准时长（毫秒）
     * @param springEnabled 弹簧参数是否启用；仅完整档启用
     * @param label 档位中文名（留痕与调试用）
     */
    enum class MotionTier(
        val baseDurationMillis: Long,
        val springEnabled: Boolean,
        val label: String,
    ) {
        /** 完整档：基准 300ms，启用弹簧。 */
        FULL(MotionTierPolicy.FULL_DURATION_MILLIS, true, "完整"),

        /** 精简档：基准 180ms，关闭弹簧。 */
        REDUCED(MotionTierPolicy.REDUCED_DURATION_MILLIS, false, "精简"),

        /** 关闭档：0ms，无中间帧，直落终态。 */
        OFF(MotionTierPolicy.OFF_DURATION_MILLIS, false, "关闭"),
    }

    /**
     * 用户持久化偏好档位：存读侧可能给出枚举外的旧值 / 脏值，单列 [UNRECOGNIZED]
     * 让「未知档位」走显式回落分支，而不是静默套完整档不留痕。
     */
    enum class StoredPreference {
        /** 用户显式选完整档。 */
        FULL,

        /** 用户显式选精简档。 */
        REDUCED,

        /** 用户显式选关闭档。 */
        OFF,

        /** 存读值无法识别：回落完整档并在结论留痕。 */
        UNRECOGNIZED,
    }

    /**
     * 一次判定的纯数据输入：偏好 + 最近帧率窗口 + 省电信号；调用方负责采集，本件不读系统。
     *
     * @param preference 用户显式偏好；[StoredPreference.UNRECOGNIZED] 表示存读脏值
     * @param recentFps 最近帧率样本（fps，按时间先后排列，末尾为最新帧）；空表表示无帧率信号
     * @param powerSaver 省电模式信号；true 表示系统处于省电约束
     */
    data class MotionTierRequest(
        val preference: StoredPreference = StoredPreference.UNRECOGNIZED,
        val recentFps: List<Double> = emptyList(),
        val powerSaver: Boolean = false,
    )

    /**
     * 判定入口：三股输入归并为唯一 sealed 结论。
     *
     * 归并顺序（前置分支命中即收口，不再向下编排）：
     * 1. 帧率窗口含非法样本（≤ [FPS_MIN] 或 > [FPS_MAX]）→ [MotionTierResult.IllegalFrameRate]；
     * 2. 显式偏好可识别 → 该档胜出；若同时存在低帧 / 省电信号，登记「信号被覆盖」留痕；
     * 3. 无可识别显式偏好 → 从完整档起按信号链降级：省电直降精简，连续低帧再降一档；
     * 4. 任何降级在关闭档处钳位，不继续下探。
     */
    fun decide(request: MotionTierRequest): MotionTierResult {
        val illegalSample = request.recentFps.firstOrNull { it <= FPS_MIN || it > FPS_MAX }
        if (illegalSample != null) {
            return MotionTierResult.IllegalFrameRate(
                "帧率非法：样本 $illegalSample fps 不在 (${FPS_MIN}, ${FPS_MAX}] 区间"
            )
        }

        val notes = mutableListOf<String>()
        val lowFrame = hasTrailingLowFrame(request.recentFps)
        val saver = request.powerSaver

        val explicitTier: MotionTier? = when (request.preference) {
            StoredPreference.FULL -> MotionTier.FULL
            StoredPreference.REDUCED -> MotionTier.REDUCED
            StoredPreference.OFF -> MotionTier.OFF
            StoredPreference.UNRECOGNIZED -> {
                notes.add("未知档位回落完整档：存读偏好无法识别，按完整档兜底并留痕")
                null
            }
        }

        if (explicitTier != null) {
            val suppressedSignals = buildList {
                if (saver) add("省电模式")
                if (lowFrame) add("连续低帧")
            }
            val suppressed = suppressedSignals.isNotEmpty()
            if (suppressed) {
                notes.add("显式选档覆盖信号：${suppressedSignals.joinToString("、")} 被用户偏好压制")
            }
            return resolve(explicitTier, notes, signalSuppressed = suppressed)
        }

        var current = MotionTier.FULL
        if (saver) {
            current = MotionTier.REDUCED
            notes.add("省电模式：直降精简档")
        }
        if (lowFrame) {
            val before = current
            current = downgradeClamped(current)
            if (current == before) {
                notes.add("连续 ${LOW_FPS_WINDOW} 帧低于 ${LOW_FPS_THRESHOLD} fps：已处关闭档下限，钳位不再下探")
            } else {
                notes.add("连续 ${LOW_FPS_WINDOW} 帧低于 ${LOW_FPS_THRESHOLD} fps：降一档至 ${current.label}")
            }
        }
        return resolve(current, notes, signalSuppressed = false)
    }

    /**
     * 降一档并在关闭档钳位：完整 → 精简 → 关闭；已是关闭则保持关闭，不允许跌破。
     * 暴露为公开纯函数，供信号链复用，也让单测能直接验证下限钳位口径。
     */
    fun downgradeClamped(tier: MotionTier): MotionTier = when (tier) {
        MotionTier.FULL -> MotionTier.REDUCED
        MotionTier.REDUCED -> MotionTier.OFF
        MotionTier.OFF -> MotionTier.OFF
    }

    /** 最近窗口是否连续低帧：样本数不足窗口长度时不触发（信号不足不等于低帧）。 */
    private fun hasTrailingLowFrame(fps: List<Double>): Boolean {
        if (fps.size < LOW_FPS_WINDOW) return false
        val window = fps.takeLast(LOW_FPS_WINDOW)
        return window.all { it < LOW_FPS_THRESHOLD }
    }

    /** 收口装配：档位派生时长 / 弹簧 / 直落终态标记；结论字段全部落值，不留 null。 */
    private fun resolve(
        tier: MotionTier,
        notes: List<String>,
        signalSuppressed: Boolean,
    ): MotionTierResult.Resolved = MotionTierResult.Resolved(
        tier = tier,
        durationMillis = tier.baseDurationMillis,
        springEnabled = tier.springEnabled,
        dropToTerminal = tier == MotionTier.OFF,
        signalSuppressed = signalSuppressed,
        notes = notes,
    )
}

/**
 * 判定结论封闭集合：两态穷尽，边界全部落类型，禁 null / 静默降级 / 空白态。
 *
 * - [Resolved]：档位已收口，带时长、弹簧开关、直落终态标记与留痕；
 * - [IllegalFrameRate]：帧率样本越界，不产出档位，[reason] 写明非法样本。
 */
sealed interface MotionTierResult {

    /**
     * 正常收口：一次交互动效取用的完整参数。
     *
     * @param tier 最终档位
     * @param durationMillis 基准时长（毫秒）；关闭档为 0
     * @param springEnabled 是否启用弹簧参数；仅完整档为 true
     * @param dropToTerminal 是否直落终态：关闭档显式为 true，无中间帧
     * @param signalSuppressed 显式选档是否压制过运行期信号（覆盖留痕）
     * @param notes 降级 / 回落 / 覆盖原因留痕；无信号时为空表
     */
    data class Resolved(
        val tier: MotionTierPolicy.MotionTier,
        val durationMillis: Long,
        val springEnabled: Boolean,
        val dropToTerminal: Boolean,
        val signalSuppressed: Boolean,
        val notes: List<String>,
    ) : MotionTierResult

    /**
     * 输入非法收口：帧率样本越界，不降级、不猜档。
     *
     * @param reason 非法样本与区间口径的可读说明
     */
    data class IllegalFrameRate(val reason: String) : MotionTierResult
}
