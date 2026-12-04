package io.legado.app.core.render

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import io.legado.app.core.render.GlowSweepContract.SweepDirection
import io.legado.app.core.render.GlowSweepContract.TriggerType

/**
 * 暖金扫光与呼吸辉光时序内核契约（功能侧冻结项，规则收口在 core，纯 JVM 无绘制）。
 *
 * 本契约只做「时序参数求解」：输入元素尺寸、触发类型、缓动、扫动方向、能力档、时长、
 * 采样时刻 t、上一次同类触发时刻与在场辉光数，输出 t 时刻的扫光带位置 / 宽度、辉光强度 /
 * 半径、扫动轴向长度与淘汰标记；Compose 绘制、动画时钟驱动、帧采集归视觉层另单，core 零
 * `android.*` / `io.legado.app.ui.*` import（纯度闸 `data_scripts/check-core-purity.py`
 * 机械判红）。
 *
 * 〔规格依据〕暖金辉光口径回 [FrostedGlassContract]：默认辉光强度 0.30 / 半径 12.0dp、
 * 悬浮档 0.45 / 20.0dp（切片-25:10-11）；相位 / 时间口径回 [PageTurnMotionContract]：
 * t 必须 ≥ 0 且有限，时间倒流与非有限值分别落边界态，不回拨已完成帧。低端机按
 * 落文-设计规格:531 同类降级原则：只保留呼吸辉光、关闭扫光带，并显式标 `degraded`，
 * 不静默砍辉光、不留空白态。
 *
 * 〔边界口径·冻结〕非有限输入（NaN / ±Infinity）落 [GlowSweepOutcome.InsufficientData]；
 * 触发类型未知、缓动未知、方向未知、档位未知、元素尺寸 ≤ 0、时长 ≤ 0、t 为负、在场数为负
 * 落 [GlowSweepOutcome.Rejected]，带可读理由，不猜默认值、不就近截断、不抛运行时异常。
 * 本函数纯：不读时钟、不读平台状态、不持有可变池、不分配绘制对象；同输入两次求解逐位相等。
 */
interface GlowSweepContract {

    /**
     * 触发类型：决定辉光包络与同类触发的最小节流间隔。
     *
     * 〔为什么分立四式〕点击 / 翻页是一次性扫光事件，自动呼吸是周期包络，胜利是强提示
     * 长辉光；包络形状与节流间隔不同，合并成单一「事件」会把呼吸周期误判成一次性扫光。
     */
    enum class TriggerType {
        /** 点击：一次性暖金扫光，沿元素边缘快速扫过；节流间隔最短。 */
        CLICK,

        /** 翻页：翻章 / 卷轴转场扫光，节奏略缓于点击；节流间隔居中。 */
        PAGE_TURN,

        /** 自动呼吸：无交互的周期辉光起伏，不扫光，强度按正弦包络周期涨落。 */
        BREATHE,

        /** 胜利 / 达成：强提示长辉光，包络峰值最高；节流间隔最长。 */
        VICTORY,
    }

    /**
     * 扫动方向：扫光带沿哪条轴向推进；与竖排 / 横排镜像解耦，镜像归接线层解释。
     */
    enum class SweepDirection {
        /** 左 → 右：扫光带沿元素宽度方向推进，轴向长度 = 宽度。 */
        LEFT_TO_RIGHT,

        /** 上 → 下：扫光带沿元素高度方向推进，轴向长度 = 高度。 */
        TOP_TO_BOTTOM,

        /** 对角：扫光带沿元素对角线推进，轴向长度 = 宽高对角线长度。 */
        DIAGONAL,
    }

    /**
     * 缓动曲线：把线性进度 p0 ∈ [0,1] 映成节奏进度；未知缓动不就近取线性兜底。
     */
    enum class Easing {
        /** 线性：匀速扫过，p = p0。 */
        LINEAR,

        /** 缓入缓出：smoothstep p = p0²(3 − 2p0)，起止两端减速，中段加速。 */
        EASE_IN_OUT,

        /** 缓出：起步快、收尾慢，p = 1 − (1 − p0)²；适合扫光收尾压在边缘。 */
        EASE_OUT,
    }

    /**
     * 设备能力档：低 / 中 / 高三档；档位决定扫光是否启用与辉光半径，低端降级显式上报。
     *
     * 〔为什么三档〕与磨砂 / 绢帛契约同口径：机型探测归上层端口注入，core 只认档位枚举，
     * 不在内核里读系统服务。
     */
    enum class CapabilityTier {
        /** 低档：关闭扫光带，只保留呼吸式辉光，结果标 degraded。 */
        LOW,

        /** 中档：扫光启用，辉光半径收窄，平衡观感与帧率。 */
        MEDIUM,

        /** 高档：扫光全量，辉光半径取满档。 */
        HIGH,
    }

    /**
     * 元素尺寸（纯数据，不绑定平台 Rect / Size 类型）。
     *
     * @param width 元素宽度（dp 口径，求解回推的输入值）；必须 > 0 且有限
     * @param height 元素高度（dp 口径）；必须 > 0 且有限
     */
    data class ElementSize(
        val width: Double,
        val height: Double,
    )

    /**
     * 单帧扫光 / 辉光快照（不可变纯数据；供接线层逐帧读取，core 不绑定帧时钟）。
     *
     * @param trigger 本次触发类型
     * @param direction 扫动方向
     * @param progress 缓动后进度，闭区间 [0, 1]；0 = 扫光起点，1 = 扫光结束
     * @param bandPosition 扫光带中心在轴向上的归一化位置，闭区间 [0, 1]；低档降级时恒为 0
     * @param bandWidthRatio 扫光带宽度占轴向长度的比例；低档降级时恒为 0
     * @param axisLengthDp 扫动轴向长度（dp）：左→右取宽度，上→下取高度，对角取对角线
     * @param glowStrength 辉光强度，闭区间 [0, 1]；0 表示不叠加辉光
     * @param glowRadiusDp 辉光扩散半径（dp）；随档位收窄
     * @param evictedOldest 本帧是否因叠加封顶而顶掉了一名最旧在场辉光；淘汰是显式策略
     */
    data class GlowFrame(
        val trigger: TriggerType,
        val direction: SweepDirection,
        val progress: Double,
        val bandPosition: Double,
        val bandWidthRatio: Double,
        val axisLengthDp: Double,
        val glowStrength: Double,
        val glowRadiusDp: Double,
        val evictedOldest: Boolean,
    )

    /**
     * 时序求解封闭结果四态，禁 null 兜底；每个边界态都带可读理由。
     * [Sampled] 采样成功；[Throttled] 同类触发距上次间隔不足，返回剩余等待毫秒；
     * [Rejected] 规格外输入 / 非法参数；[InsufficientData] 输入含非有限值。
     */
    sealed interface GlowSweepOutcome {

        /**
         * 采样成功：时序参数落可达区间。
         *
         * @param frame 单帧扫光 / 辉光快照
         * @param degraded 是否走了低端降级（低档无扫光只留呼吸辉光时为 true）；
         *   上层据此挂降级标识，但不得把 degraded 解释为不可用
         */
        data class Sampled(
            val frame: GlowFrame,
            val degraded: Boolean,
        ) : GlowSweepOutcome

        /**
         * 节流未放行：距上一次同类触发不足最小间隔；[waitMs] 为还需等待的毫秒数，
         * 上层按此延迟重发，不得在间隔内强行叠辉光。
         */
        data class Throttled(val waitMs: Double) : GlowSweepOutcome

        /** 不可受理：触发类型 / 缓动 / 方向 / 档位未知、尺寸 ≤ 0、时长 ≤ 0、t 为负等；[reason] 带数值与处置方向。 */
        data class Rejected(val reason: String) : GlowSweepOutcome

        /** 数据不足：输入含 NaN / ±Infinity 等非有限值；[reason] 说明缺哪一项，上层补值后重算。 */
        data class InsufficientData(val reason: String) : GlowSweepOutcome
    }

    /** 求解规则口径（纯函数，规则常量单一来源，供单测逐例核对）。 */
    object Contract {

        /** 同时在场辉光数上限：超过即按最旧淘汰腾位；集中一处，禁散落魔法数。 */
        const val MAX_CONCURRENT_GLOWS = 4

        /** 扫光带宽度占轴向长度比例：过宽糊成整面亮斑，过窄看不见扫过轨迹。 */
        const val BAND_WIDTH_RATIO = 0.18

        /** 高档辉光默认半径（dp）：回切片-25:10 默认档 12px。 */
        const val HIGH_GLOW_RADIUS_DP = 12.0

        /** 中档辉光半径（dp）：高档与低档之间的过渡，收窄到 8.0dp。 */
        const val MEDIUM_GLOW_RADIUS_DP = 8.0

        /** 低档辉光半径（dp）：降级后只留呼吸辉光，半径压到 6.0dp 以省绘制开销。 */
        const val LOW_GLOW_RADIUS_DP = 6.0

        /** 扫光事件辉光峰值强度：回切片-25:11 悬浮档 0.45。 */
        const val SWEEP_GLOW_PEAK = 0.45

        /** 呼吸辉光强度基调：周期包络的下沿，闭区间 [0, 1]。 */
        const val BREATHE_GLOW_BASE = 0.12

        /** 呼吸辉光起伏幅度：叠加在基调之上的增量峰值，基调度 + 幅度 ≤ 1。 */
        const val BREATHE_GLOW_AMPLITUDE = 0.20

        /** 呼吸周期（毫秒）：一个完整涨落周期；首半周期强度单调上升。 */
        const val BREATHE_PERIOD_MS = 1600.0

        /** 触发类型 → 同类触发最小节流间隔（毫秒）；间隔内重发落 [GlowSweepOutcome.Throttled]。 */
        private val THROTTLE_MS: Map<TriggerType, Double> = mapOf(
            TriggerType.CLICK to 120.0,
            TriggerType.PAGE_TURN to 200.0,
            TriggerType.BREATHE to 400.0,
            TriggerType.VICTORY to 300.0,
        )

        /**
         * 求解单帧时序参数。
         *
         * 校验顺序：非有限闸 → 触发类型闸 → 缓动闸 → 方向闸 → 档位闸 → 尺寸闸 → 时长闸 →
         * 时刻倒流闸 → 在场数闸 → 节流闸；任一不合法直接返回对应边界态，不猜默认参数。
         *
         * @param width 元素宽度（dp），必须 > 0 且有限
         * @param height 元素高度（dp），必须 > 0 且有限
         * @param trigger 触发类型；null 表示未知，落 Rejected
         * @param easing 缓动曲线；null 表示未知，落 Rejected
         * @param direction 扫动方向；null 表示未知，落 Rejected
         * @param tier 设备能力档；null 表示未知，落 Rejected
         * @param durationMs 扫光 / 事件时长（毫秒），必须 > 0 且有限
         * @param t 自触发起算的时刻（毫秒），必须 ≥ 0 且有限
         * @param lastTriggerAtMs 上一次同类触发时刻（毫秒时钟口径由上层提供）；
         *   null 表示无历史触发，不做节流
         * @param nowMs 当前时刻（毫秒）；用于与上一次触发做差，必须有限
         * @param activeGlowCount 当前同时在场辉光数；≥ [MAX_CONCURRENT_GLOWS] 时淘汰最旧一名
         */
        fun sample(
            width: Double,
            height: Double,
            trigger: TriggerType?,
            easing: GlowSweepContract.Easing?,
            direction: SweepDirection?,
            tier: FrostedGlassContract.CapabilityTier?,
            durationMs: Double,
            t: Double,
            lastTriggerAtMs: Double?,
            nowMs: Double,
            activeGlowCount: Int,
        ): GlowSweepOutcome {
            if (!width.isFinite() || !height.isFinite() || !durationMs.isFinite() ||
                !t.isFinite() || !nowMs.isFinite() ||
                (lastTriggerAtMs != null && !lastTriggerAtMs.isFinite())
            ) {
                return GlowSweepOutcome.InsufficientData(
                    "输入含非有限值（NaN / ±Infinity）：宽 $width 高 $height 时长 $durationMs " +
                        "t $t 当前 $nowMs 上次 $lastTriggerAtMs；须上层补有效采样后重算",
                )
            }
            if (trigger == null) {
                return GlowSweepOutcome.Rejected("触发类型未知：null；不猜默认触发类型，须上层显式传入四式之一")
            }
            if (easing == null) {
                return GlowSweepOutcome.Rejected("缓动未知：null；不就近取线性兜底，须上层显式传入缓动枚举")
            }
            if (direction == null) {
                return GlowSweepOutcome.Rejected("扫动方向未知：null；不猜默认轴向，须上层显式传入方向枚举")
            }
            if (tier == null) {
                return GlowSweepOutcome.Rejected("能力档未知：null；不猜最近档位，须上层经端口注入档位")
            }
            if (width <= 0.0 || height <= 0.0) {
                return GlowSweepOutcome.Rejected(
                    "元素尺寸非法：宽 $width 高 $height（须 > 0）；零尺寸元素无边缘可扫，不夹取到最小边长",
                )
            }
            if (durationMs <= 0.0) {
                return GlowSweepOutcome.Rejected(
                    "时长非法：$durationMs ms（须 > 0）；时长为 0 无法构成扫光轨迹，不静默按默认时长兜底",
                )
            }
            if (t < 0.0) {
                return GlowSweepOutcome.Rejected(
                    "时间倒流：t = $t（< 0）；轨迹只能沿触发时刻向前推演，不回拨已完成帧",
                )
            }
            if (activeGlowCount < 0) {
                return GlowSweepOutcome.Rejected(
                    "在场辉光数为负：$activeGlowCount；计数由上层维护，负值属状态破裂，不按 0 兜底",
                )
            }

            // 节流闸：同类触发距上次不足最小间隔，返回剩余等待毫秒；不进叠加淘汰流程。
            if (lastTriggerAtMs != null) {
                val elapsed = nowMs - lastTriggerAtMs
                val interval = THROTTLE_MS.getValue(trigger)
                if (elapsed < interval) {
                    return GlowSweepOutcome.Throttled(waitMs = interval - elapsed)
                }
            }

            // 叠加封顶：满员时显式淘汰最旧一名腾位；淘汰事实进快照，不在内核里静默丢弃。
            val evictedOldest = activeGlowCount >= MAX_CONCURRENT_GLOWS
            val axisLength = axisLength(width, height, direction)
            val rawProgress = (t / durationMs).coerceIn(0.0, 1.0)
            val progress = applyEasing(easing, rawProgress)
            val degraded = tier == FrostedGlassContract.CapabilityTier.LOW

            val bandPosition: Double
            val bandWidthRatio: Double
            if (degraded) {
                // 低端降级：扫光带关闭（位置 / 宽度归零），只保留呼吸式辉光，不删辉光本身。
                bandPosition = 0.0
                bandWidthRatio = 0.0
            } else {
                bandPosition = progress
                bandWidthRatio = BAND_WIDTH_RATIO
            }

            val glowStrength = glowStrength(trigger, tier, rawProgress, t)
            val glowRadiusDp = radiusForTier(tier)

            val frame = GlowFrame(
                trigger = trigger,
                direction = direction,
                progress = progress,
                bandPosition = bandPosition,
                bandWidthRatio = bandWidthRatio,
                axisLengthDp = axisLength,
                glowStrength = glowStrength.coerceIn(0.0, 1.0),
                glowRadiusDp = glowRadiusDp,
                evictedOldest = evictedOldest,
            )
            return GlowSweepOutcome.Sampled(frame = frame, degraded = degraded)
        }

        /** 轴向长度：左→右取宽，上→下取高，对角取宽高对角线；纯几何，不依赖平台类型。 */
        private fun axisLength(width: Double, height: Double, direction: SweepDirection): Double =
            when (direction) {
                SweepDirection.LEFT_TO_RIGHT -> width
                SweepDirection.TOP_TO_BOTTOM -> height
                SweepDirection.DIAGONAL -> sqrt(width * width + height * height)
            }

        /** 缓动求值：三式闭式映射，同输入逐位相等；未知枚举已在入口闸拒掉。 */
        private fun applyEasing(easing: Easing, x: Double): Double = when (easing) {
            Easing.LINEAR -> x
            Easing.EASE_IN_OUT -> x * x * (3.0 - 2.0 * x)
            Easing.EASE_OUT -> 1.0 - (1.0 - x) * (1.0 - x)
        }

        /**
         * 辉光强度包络：呼吸触发走周期正弦（首半周期单调上升）；其余事件走单周期
         * 半正弦包络（起 / 收为 0，中段达峰）。低档统一压到呼吸基调包络，配合扫光关闭。
         */
        private fun glowStrength(
            trigger: TriggerType,
            tier: FrostedGlassContract.CapabilityTier,
            rawProgress: Double,
            t: Double,
        ): Double {
            if (tier == FrostedGlassContract.CapabilityTier.LOW || trigger == TriggerType.BREATHE) {
                val phase = (2.0 * PI * t / BREATHE_PERIOD_MS) % (2.0 * PI)
                return BREATHE_GLOW_BASE + BREATHE_GLOW_AMPLITUDE * (1.0 - cos(phase)) / 2.0
            }
            return SWEEP_GLOW_PEAK * sin(PI * rawProgress)
        }

        /** 档位 → 辉光半径；低档 / 中档 / 高档收窄口径集中一处。 */
        private fun radiusForTier(tier: FrostedGlassContract.CapabilityTier): Double = when (tier) {
            FrostedGlassContract.CapabilityTier.LOW -> LOW_GLOW_RADIUS_DP
            FrostedGlassContract.CapabilityTier.MEDIUM -> MEDIUM_GLOW_RADIUS_DP
            FrostedGlassContract.CapabilityTier.HIGH -> HIGH_GLOW_RADIUS_DP
        }
    }
}

/**
 * 暖金扫光 / 呼吸辉光时序纯函数门面（归功能侧）：规则全部收口在
 * [GlowSweepContract.Contract]，本对象只做转发，供壳层按同一口径调用。
 *
 * 〔写法口径·勿回退〕object 实现接口时实现体内一律用全限定名
 * [GlowSweepContract.GlowSweepOutcome]，不裸写嵌套类型。
 */
object GlowSweepResolver : GlowSweepContract {

    /** 采样门面：委托 [GlowSweepContract.Contract.sample]，纯函数无附加状态。 */
    fun sample(
        width: Double,
        height: Double,
        trigger: GlowSweepContract.TriggerType?,
        easing: GlowSweepContract.Easing?,
        direction: GlowSweepContract.SweepDirection?,
        tier: GlowSweepContract.CapabilityTier?,
        durationMs: Double,
        t: Double,
        lastTriggerAtMs: Double?,
        nowMs: Double,
        activeGlowCount: Int,
    ): GlowSweepContract.GlowSweepOutcome =
        GlowSweepContract.Contract.sample(
            width,
            height,
            trigger,
            easing,
            direction,
            tier,
            durationMs,
            t,
            lastTriggerAtMs,
            nowMs,
            activeGlowCount,
        )
}
