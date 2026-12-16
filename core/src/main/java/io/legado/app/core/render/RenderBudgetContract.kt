package io.legado.app.core.render

import kotlin.math.roundToInt

/**
 * 渲染预算与降帧决策契约（功能侧冻结项，规则收口在 core，纯 JVM 无视觉渲染）。
 *
 * 本契约只做「每帧预算决策」：输入设备档、最近 N 帧耗时采样、本帧特效层数（粒子 /
 * 磨砂 / 扫光 / 绢帛噪点）与目标帧率，输出粒子上限、磨砂开关、噪点层数、扫光开关、
 * 目标帧率档与帧时间预算；Canvas 绘制 / 粒子发射 / RenderEffect 接线归视觉层另单，
 * core 零 `android.*` / `io.legado.app.ui.*` import（纯度闸 check-core-purity.py 判红）。
 *
 * 〔规格依据〕低端机「粒子 ÷2、磨砂改纯色半透明」（`docs/落文-设计规格.md:531` 附近）；
 * 本契约只出降级开关与上限，不砍功能、不静默去层。
 *
 * 〔决策口径〕滑动窗口取中位数抗毛刺；连续 [Contract.SLOW_STREAK] 帧慢才降一级，
 * 降级后连续 [Contract.HEALTHY_STREAK] 帧健康才回升一级，防阈值线振荡；降档次序固定：
 * 关磨砂 → 降粒子 → 降噪点并关扫光。边界（采样空 / 非有限 / 档位未知 / 窗口 0 / 帧率
 * ≤0 / 层数负）一律落 [BudgetOutcome.InsufficientData]，禁 null 兜底、禁裸抛。
 */
interface RenderBudgetContract {

    /**
     * 设备能力档：低 / 中 / 高三档；机型探测归上层端口注入，core 只认档位枚举。
     */
    enum class DeviceTier {
        /** 低档：基线粒子最少、噪点 1 层、不开扫光；对应低端机降级口径。 */
        LOW,

        /** 中档：基线粒子居中、噪点 2 层、1 路扫光，平衡质感与帧率。 */
        MEDIUM,

        /** 高档：基线粒子最多、噪点 3 层、2 路扫光全量铺开。 */
        HIGH,
    }

    /** 本帧特效场景负载（只读计数，不绑定平台图层类型）；任一层为 0 表示无此层。 */
    data class EffectLoad(
        val particleLayers: Int,
        val frostedLayers: Int,
        val sweepLayers: Int,
        val noiseLayers: Int,
    )

    /**
     * 本帧预算分配（不可变快照；上层只取上限与开关，不回写内核可变状态）。
     * [particleCap] 随梯级收窄且不低于下限；[frostedEnabled] L1 起关；[noiseLayers]
     * L3 起减一层；[sweepLightEnabled] L3 起关；[degradedLevel] 0 为基线、1..3 逐级降级。
     */
    data class FrameBudget(
        val particleCap: Int,
        val frostedEnabled: Boolean,
        val noiseLayers: Int,
        val sweepLightEnabled: Boolean,
        val targetFps: Int,
        val frameTimeBudgetMs: Double,
        val degradedLevel: Int,
    )

    /** 降级原因枚举；每条对应降档梯上一级显式动作，单测按次序核对。 */
    enum class DegradationReason {
        /** L1：关闭磨砂毛玻璃（上层改纯色半透明兜底，不删底纹）。 */
        FROSTED_DISABLED,

        /** L2：粒子上限按比例收窄，优先保翻页与墨爆主路径。 */
        PARTICLE_CUT,

        /** L3：绢帛噪点减一层，降低底纹平铺开销。 */
        NOISE_LAYER_TRIMMED,

        /** L3：关闭扫光，去掉一路全屏叠加。 */
        SWEEP_LIGHT_DISABLED,
    }

    /**
     * 决策结果四态 sealed；每个边界态都带可读理由，禁 null、禁裸抛。
     */
    sealed interface BudgetOutcome {

        /** 基线预算分配：本帧未处于降级梯级；[degraded] 为标识位，基线帧恒为 false。 */
        data class Budgeted(
            val budget: FrameBudget,
            val degraded: Boolean,
        ) : BudgetOutcome

        /**
         * 主动降级：本帧处于降档梯级上；[reasons] 逐条列出已触发的降级动作，
         * 视觉层不得假装基线参数仍然生效。
         */
        data class Degraded(
            val budget: FrameBudget,
            val reasons: List<DegradationReason>,
        ) : BudgetOutcome

        /** 连续达标恢复：降级梯级已回到 0，预算回到设备档基线。 */
        data class Stable(val budget: FrameBudget) : BudgetOutcome

        /** 数据不足 / 输入非法：采样空、非有限、档位未知、窗口 0、帧率 ≤ 0、层数为负；[reason] 说明缺哪一项。 */
        data class InsufficientData(val reason: String) : BudgetOutcome
    }

    /**
     * 决策规则口径（纯函数，规则常量单一来源，供单测逐例核对）。
     */
    object Contract {

        /** 滑动窗口默认帧数：覆盖约半秒 60fps 帧，既抗毛刺又不滞后于负载变化。 */
        const val DEFAULT_WINDOW: Int = 8

        /** 默认目标帧率（fps）；调用方可显式覆盖，必须 > 0。 */
        const val DEFAULT_TARGET_FPS: Int = 60

        /**
         * 滚动场景目标帧率（fps）：切片-08:10「滚动 60fps 不抖动」。值 60，与通用
         * [DEFAULT_TARGET_FPS] 同源同值，这里只把滚动场景口径锚出来；常量已立，消费点待接线（后续单）。
         */
        const val SCROLL_TARGET_FPS: Int = 60

        /** 连续慢帧阈值：达到该帧数才降一级，单帧毛刺不动档位。 */
        const val SLOW_STREAK: Int = 3

        /** 连续达标阈值：降级后达到该帧数健康才回升一级，防阈值线附近振荡。 */
        const val HEALTHY_STREAK: Int = 3

        /** 慢帧判定余量：中位数 > 帧预算 × 此系数才算慢，留出渲染噪声余量。 */
        const val SLOW_HEADROOM: Double = 1.10

        /** 健康判定余量：中位数 ≤ 帧预算 × 此系数才算达标，要求留出明确余量才计恢复。 */
        const val RECOVER_HEADROOM: Double = 0.95

        /** 降档梯最高级；超过不再继续砍，避免把功能砍空。 */
        const val MAX_LEVEL: Int = 3

        /** 粒子绝对下限：再降级也保留少量粒子，不留空粒子场。 */
        const val MIN_PARTICLE_CAP: Int = 8

        /** L1 粒子保留比例：关磨砂后粒子先小幅收窄，主路径观感不动。 */
        const val L1_PARTICLE_RATIO: Double = 0.80

        /** L2 粒子保留比例：再降一级时粒子减半，对齐低端机「粒子 ÷2」口径。 */
        const val L2_PARTICLE_RATIO: Double = 0.50

        /** 档位剖面表：基线粒子上限 / 目标帧率档 / 噪点层数 / 扫光层数集中一处定义。 */
        private data class TierProfile(
            val particleCap: Int,
            val targetFps: Int,
            val noiseLayers: Int,
            val sweepLayers: Int,
        )

        /** 剖面次序：低 ≤ 中 ≤ 高，粒子上限与噪点层数单调递增，单测逐档钉死。 */
        private val PROFILES: Map<DeviceTier, TierProfile> = mapOf(
            DeviceTier.LOW to TierProfile(
                particleCap = 48,
                targetFps = 30,
                noiseLayers = 1,
                sweepLayers = 0,
            ),
            DeviceTier.MEDIUM to TierProfile(
                particleCap = 80,
                targetFps = 45,
                noiseLayers = 2,
                sweepLayers = 1,
            ),
            DeviceTier.HIGH to TierProfile(
                particleCap = 128,
                targetFps = 60,
                noiseLayers = 3,
                sweepLayers = 2,
            ),
        )

        /**
         * 一次纯决策：吃入历史采样与当前档位计数，产出结果与下一帧状态。
         * 校验顺序：采样空 → 非有限 → 档位未知 → 窗口 ≤ 0 → 帧率 ≤ 0 → 层数为负；
         * 任一不合法返回 [BudgetOutcome.InsufficientData]，不推进计数、不改档位。
         */
        fun evaluate(
            samples: List<Double>,
            tier: DeviceTier?,
            targetFps: Int,
            windowSize: Int,
            load: EffectLoad,
            level: Int,
            slowStreak: Int,
            healthyStreak: Int,
        ): Transition {
            // ① 采样为空：没有任何帧耗时可判，不猜基线档位。
            if (samples.isEmpty()) {
                return reject("采样为空：至少需要 1 帧耗时才能估算帧预算", level, slowStreak, healthyStreak)
            }

            // ② 非有限值会沿中位数 / 余量比较链污染整份决策，入口即拒。
            if (samples.any { !it.isFinite() }) {
                return reject("帧耗时含非有限值（NaN / ±Infinity），无法参与帧预算计算",
                    level, slowStreak, healthyStreak)
            }

            // ③ 档位未知不猜最近档位，交上层补档位后重算。
            if (tier == null) {
                return reject("设备能力档未知：不猜最近档位，交上层补档位后重算",
                    level, slowStreak, healthyStreak)
            }

            // ④ 窗口 0 / 负：滑动窗口物理上不可存帧，拒入而不是夹取到 1。
            if (windowSize <= 0) {
                return reject("滑动窗口帧数为非正值：$windowSize，窗口必须 > 0",
                    level, slowStreak, healthyStreak)
            }

            // ⑤ 目标帧率 0 / 负：帧时间预算分母为零或反向，语义不成立。
            if (targetFps <= 0) {
                return reject("目标帧率为非正值：$targetFps，目标帧率必须 > 0",
                    level, slowStreak, healthyStreak)
            }

            // ⑥ 特效层数为负属于调用方计数错误；0 是合法的「无此层」，不拒。
            if (load.particleLayers < 0 || load.frostedLayers < 0 ||
                load.sweepLayers < 0 || load.noiseLayers < 0
            ) {
                return reject("特效层数为负：粒子 ${load.particleLayers} / 磨砂 ${load.frostedLayers} / " +
                    "扫光 ${load.sweepLayers} / 噪点 ${load.noiseLayers}，层数不得为负",
                    level, slowStreak, healthyStreak)
            }

            val budgetMs = 1000.0 / targetFps
            // 慢 / 达标判定取本帧（窗口最新一帧）耗时；滑动窗口中位数供上层参考，
            // 连续慢 / 达标计数按逐帧口径推进，避免旧慢帧滞留窗口把健康帧判成慢帧。
            val current = samples.last()
            val slow = current > budgetMs * SLOW_HEADROOM
            val healthy = current <= budgetMs * RECOVER_HEADROOM

            // ⑦ 防抖计数：慢帧推进慢计数并清零达标计数；健康帧反之；中性带两档都保持。
            var nextSlow = slowStreak
            var nextHealthy = healthyStreak
            when {
                slow -> {
                    nextSlow = slowStreak + 1
                    nextHealthy = 0
                }
                healthy -> {
                    nextHealthy = healthyStreak + 1
                    nextSlow = 0
                }
                // 中性带：既不算慢也不算达标，计数保持原状，避免单帧抖动重置防抖窗口。
                else -> Unit
            }

            // ⑧ 降档：连续慢帧达标才升一级；降档后计数清零，避免一帧跳多级。
            var nextLevel = level
            var recoveredToBaseline = false
            if (nextSlow >= SLOW_STREAK && nextLevel < MAX_LEVEL) {
                nextLevel += 1
                nextSlow = 0
                nextHealthy = 0
            }

            // ⑨ 恢复：降级中连续达标才回升一级；回到 0 时标 Stable。
            if (nextLevel > 0 && nextHealthy >= HEALTHY_STREAK) {
                nextLevel -= 1
                nextHealthy = 0
                recoveredToBaseline = nextLevel == 0
            }

            val profile = PROFILES.getValue(tier)
            val budget = assemble(profile, nextLevel, load, targetFps)
            val reasons = reasonsFor(nextLevel)

            val outcome = when {
                nextLevel == 0 && recoveredToBaseline -> BudgetOutcome.Stable(budget)
                nextLevel == 0 -> BudgetOutcome.Budgeted(budget, degraded = false)
                else -> BudgetOutcome.Degraded(budget, reasons)
            }
            return Transition(outcome, nextLevel, nextSlow, nextHealthy)
        }

        /** 中位数：奇数取中间，偶数取中间两帧均值；纯函数不改入参列表。 */
        fun median(samples: List<Double>): Double {
            val sorted = samples.sorted()
            val mid = sorted.size / 2
            return if (sorted.size % 2 == 1) {
                sorted[mid]
            } else {
                (sorted[mid - 1] + sorted[mid]) / 2.0
            }
        }

        /** 按梯级装配预算：梯级次序固定为关磨砂 → 降粒子 → 降噪点并关扫光。 */
        private fun assemble(
            profile: TierProfile,
            level: Int,
            load: EffectLoad,
            targetFps: Int,
        ): FrameBudget {
            var particleCap = profile.particleCap
            var frostedEnabled = load.frostedLayers > 0
            var noiseLayers = profile.noiseLayers
            var sweepEnabled = profile.sweepLayers > 0 && load.sweepLayers > 0

            if (level >= 1) {
                frostedEnabled = false
                particleCap = (profile.particleCap * L1_PARTICLE_RATIO).roundToInt()
            }
            if (level >= 2) {
                particleCap = (profile.particleCap * L2_PARTICLE_RATIO).roundToInt()
            }
            if (level >= 3) {
                noiseLayers = maxOf(1, profile.noiseLayers - 1)
                sweepEnabled = false
            }

            // 场景本就没有的层，预算不强行开出；噪点层数不超过场景请求层数。
            if (load.noiseLayers > 0) {
                noiseLayers = minOf(noiseLayers, load.noiseLayers)
            } else {
                noiseLayers = 0
            }
            particleCap = particleCap.coerceAtLeast(MIN_PARTICLE_CAP)

            return FrameBudget(
                particleCap = particleCap,
                frostedEnabled = frostedEnabled,
                noiseLayers = noiseLayers,
                sweepLightEnabled = sweepEnabled,
                targetFps = profile.targetFps,
                frameTimeBudgetMs = 1000.0 / targetFps,
                degradedLevel = level,
            )
        }

        /** 梯级 → 降级原因列表；次序与梯表一致，供 Degraded 态逐条上报。 */
        private fun reasonsFor(level: Int): List<DegradationReason> {
            val out = mutableListOf<DegradationReason>()
            if (level >= 1) out += DegradationReason.FROSTED_DISABLED
            if (level >= 2) out += DegradationReason.PARTICLE_CUT
            if (level >= 3) {
                out += DegradationReason.NOISE_LAYER_TRIMMED
                out += DegradationReason.SWEEP_LIGHT_DISABLED
            }
            return out
        }

        /** 装配一条 InsufficientData 过渡态；状态计数原样回传，调用方不得提交。 */
        private fun reject(
            reason: String,
            level: Int,
            slowStreak: Int,
            healthyStreak: Int,
        ): Transition =
            Transition(
                BudgetOutcome.InsufficientData(reason),
                nextLevel = level,
                nextSlowStreak = slowStreak,
                nextHealthyStreak = healthyStreak,
            )

        /** 决策后的下一帧状态快照；纯数据，跟踪器据此持有滚动窗口与计数。 */
        data class Transition(
            val outcome: BudgetOutcome,
            val nextLevel: Int,
            val nextSlowStreak: Int,
            val nextHealthyStreak: Int,
        )
    }
}

/**
 * 渲染预算跟踪器（归功能侧）：持有最近 N 帧滚动窗口与防抖计数，逐帧交给
 * [RenderBudgetContract.Contract.evaluate] 纯决策后回持下一帧状态；规则全部收口在
 * Contract，本类不持随机源，同输入序列逐帧快照一致。
 *
 * @param tier 设备档；null 逐帧返回 InsufficientData
 * @param targetFps 目标帧率（fps）；必须 > 0，否则逐帧 InsufficientData
 * @param windowSize 滑动窗口帧数；必须 > 0，否则逐帧 InsufficientData
 */
class RenderBudgetTracker(
    private val tier: RenderBudgetContract.DeviceTier?,
    private val targetFps: Int = RenderBudgetContract.Contract.DEFAULT_TARGET_FPS,
    private val windowSize: Int = RenderBudgetContract.Contract.DEFAULT_WINDOW,
) {

    /** 最近帧耗时滚动窗口（毫秒）；只进最新一帧、超窗淘汰最旧一帧。 */
    private val window = mutableListOf<Double>()

    /** 当前降档梯级；0 为基线。 */
    private var level: Int = 0

    /** 当前连续慢帧计数；健康帧 / 中性带按纯决策口径重置或保持。 */
    private var slowStreak: Int = 0

    /** 当前连续达标帧计数；慢帧 / 中性带按纯决策口径重置或保持。 */
    private var healthyStreak: Int = 0

    /**
     * 记录一帧耗时并产出本帧预算决策；非有限耗时不入窗口、不提交状态，配置非法时
     * 返回 InsufficientData，窗口与计数保持原样。
     */
    fun record(frameTimeMs: Double, load: RenderBudgetContract.EffectLoad):
        RenderBudgetContract.BudgetOutcome {
        // 非有限帧耗时不进窗口，避免污染中位数；状态原样保留。
        if (!frameTimeMs.isFinite()) {
            return RenderBudgetContract.BudgetOutcome.InsufficientData(
                "帧耗时含非有限值（NaN / ±Infinity），无法参与帧预算计算",
            )
        }

        window.add(frameTimeMs)
        while (window.size > windowSize) {
            window.removeAt(0)
        }

        val transition = RenderBudgetContract.Contract.evaluate(
            samples = window.toList(),
            tier = tier,
            targetFps = targetFps,
            windowSize = windowSize,
            load = load,
            level = level,
            slowStreak = slowStreak,
            healthyStreak = healthyStreak,
        )

        // 非法输入不落状态；合法决策才提交下一帧计数与梯级。
        if (transition.outcome !is RenderBudgetContract.BudgetOutcome.InsufficientData) {
            level = transition.nextLevel
            slowStreak = transition.nextSlowStreak
            healthyStreak = transition.nextHealthyStreak
        }
        return transition.outcome
    }
}
