package io.legado.app.ui.perf

/**
 * 帧时预算与掉帧判定 · 状态模型、sealed 结论与集中阈值（纯 Kotlin，纯浮点算术）。
 *
 * 为什么存在：渲染帧是否超预算、是否构成连续掉帧、何时触发性能降级，需要一条逐帧可累计
 * 的确定性判定链路。若把帧预算、连续掉帧计数、降级标记藏进 ViewModel 可空字段，刷新率
 * 非法、帧耗时为负 / 超上限、计数为负、采样窗口为空、降级阈值越界都会被静默夹成默认档；
 * 本件把每个出口钉成 sealed 分支，消费方按态穷尽，禁 `null` 兜底、禁默认值兜底、
 * 禁静默降级、禁空白态。
 *
 * 〔判定口径〕
 *  1. 按刷新率算单帧预算：预算 ms = 1000ms ÷ 刷新率；60Hz ≈ 16.67ms、90Hz ≈ 11.11ms、
 *     120Hz ≈ 8.33ms（60Hz 档锚点 `docs/落文-规格切片/切片-08-性能红线.md:9`
 *     「翻页全程 16ms/帧」；90 / 120Hz 规格无条目，兜底按 1000 ÷ hz 物理推导）。
 *  2. 单帧超预算即记掉帧：帧耗时严格大于预算才判掉帧，恰等于预算不算掉帧。
 *  3. 连续 N 帧掉帧触发降级：连续掉帧数达到配置阈值即置降级锁存；降级为锁存态，
 *     后续正常帧不自动解除，由显式重建入口重置。
 *
 * 〔分工边界〕本件只定义模型、状态、结论与阈值；逐帧迁移、窗口折叠与守卫闸见
 * [FrameBudgetJudger]。装饰粒子 / 档位阶梯归 `ui/perf/contract/PerfTierParams`，
 * spring 刚度与动效时长归 `ui/motion/contract/MotionSpec`，折展过渡排程归
 * `ui/rss/RssFoldTimingPlanner`；本件不管粒子密度、不管曲线时长、不管过渡插值。
 *
 * 〔纯度〕零平台依赖：不 import `android.*` / `androidx.*` / `io.legado.app.ui.*`
 * （包声明 `io.legado.app.ui.perf` 非 import；同包类型可直接引用）。
 */

/**
 * 帧时判定集中阈值：魔法数只在此处出现一次，改口径只改本对象，调用方与测试都回源这里。
 */
object FrameBudgetLimits {

    /**
     * 单帧耗时上限（毫秒）：超出视为排程脏数据，整批拒绝，不静默拉长或夹到上限。
     *
     * 〔W21 兜底〕规格切片与仓内既有动效件均无「单帧耗时上限」条目：
     * `core/src/main/java/io/legado/app/core/host/SheetHostContract.kt:98` 的 600f 为
     * Sheet 快速下甩速度阈值（px/s），与帧时长不同义；`ui/components/ComponentPalette.kt`
     * 的 120 / 250 / 350 / 200 / 2800ms 为动效时长档，亦不同义，均无可引行号。
     * 兜底取 500ms：单帧超过半秒已脱离逐帧渲染的现实节奏，超长帧耗时只能是上游错配，
     * 拒绝比静默放任更安全。
     */
    const val MAX_FRAME_MS: Float = 500f

    /** 降级连续帧阈值合法下限：至少连续 1 帧掉帧才可触发降级。 */
    const val MIN_DEGRADE_THRESHOLD: Int = 1

    /**
     * 降级连续帧阈值合法上限：连续掉帧计数窗口不超过 60 帧（约 1s @60fps）；
     * 超出视为配置越界，整批拒绝。
     *
     * 〔W21 兜底〕规格无连续掉帧窗口条目；`docs/立项-补条款-第二批.md` 条文 1.2 的
     * 「连续 30 帧」是 P90 聚合掉线窗口（二级掉线档），与本件单帧连续掉帧计数不同义，
     * 不引其数值；60 帧取常规 1s 观察窗兜底。
     */
    const val MAX_DEGRADE_THRESHOLD: Int = 60

    /**
     * 默认降级阈值：连续 3 帧超预算即置降级锁存。
     *
     * 〔W21 兜底〕规格无单帧连续掉帧条目；取 3 帧：单帧偶发抖动不触发降级，
     * 连续三帧卡顿才进削减，避免档位乒乓；阈值口径待规格 / 用户拍板后回源改一处。
     */
    const val DEFAULT_DEGRADE_THRESHOLD: Int = 3
}

/**
 * 已知刷新率封闭集合；未知 / 非正刷新率在入口即落 [FrameBudgetRejectReason.REFRESH_RATE_INVALID]。
 *
 * @property hz 每秒帧数（正整数）
 * @property budgetMs 单帧预算（毫秒）= 1000 ÷ hz
 */
enum class FrameRefreshRate(val hz: Int, val budgetMs: Float) {

    /** 60Hz：预算 ≈ 16.67ms（锚点切片-08:9「16ms/帧」）。 */
    RATE_60(60, 1000f / 60f),

    /** 90Hz：预算 ≈ 11.11ms（规格无条目，按 1000 ÷ hz 兜底推导）。 */
    RATE_90(90, 1000f / 90f),

    /** 120Hz：预算 ≈ 8.33ms（规格无条目，按 1000 ÷ hz 兜底推导）。 */
    RATE_120(120, 1000f / 120f);

    companion object {
        /** 按 hz 解析；非正、未知 hz 返回 `null`（落刷新率非法拒绝分支）。 */
        fun fromHz(hz: Int?): FrameRefreshRate? =
            values().firstOrNull { it.hz == hz }
    }
}

/** 拒绝细分码：与 [FrameBudgetState.Rejected] / [FrameBudgetVerdict.Rejected] 一一对应。 */
enum class FrameBudgetRejectReason {

    /** 刷新率非正或未知：hz ≤ 0、null 或不在 60 / 90 / 120 集合内。 */
    REFRESH_RATE_INVALID,

    /** 帧耗时为负或 NaN：帧耗时须为非负有限值，整帧 / 整批拒绝，不夹成 0。 */
    FRAME_TIME_NEGATIVE,

    /** 帧耗时超上限：帧耗时 > [FrameBudgetLimits.MAX_FRAME_MS]，判上游脏数据，整批拒绝。 */
    FRAME_TIME_OVER_LIMIT,

    /** 连续掉帧计数为负：状态恢复入参计数 < 0，不回读拒绝前快照猜计数。 */
    CONSECUTIVE_DROP_NEGATIVE,

    /** 采样窗口为空：批量判定入参帧耗时列表为空，不落空白壳、不猜默认档。 */
    SAMPLE_WINDOW_EMPTY,

    /** 降级阈值越界：阈值不在 [MIN_DEGRADE_THRESHOLD, MAX_DEGRADE_THRESHOLD] 闭区间。 */
    DEGRADE_THRESHOLD_OUT_OF_RANGE,
}

/**
 * 帧时判定配置：刷新率档位与降级连续帧阈值，只携纯数值，不挂时钟或视图引用。
 *
 * @property refreshRate 已知刷新率档位
 * @property degradeThreshold 连续掉帧数达到该值即置降级锁存（闭区间
 *   [FrameBudgetLimits.MIN_DEGRADE_THRESHOLD, FrameBudgetLimits.MAX_DEGRADE_THRESHOLD]）
 */
data class FrameBudgetConfig(
    val refreshRate: FrameRefreshRate,
    val degradeThreshold: Int,
)

/**
 * 单帧只读判定结论（sealed 三态；判定是只读查询，不迁移累计状态）。
 */
sealed interface FrameBudgetVerdict {

    /**
     * 帧内：帧耗时未超预算（含恰等于预算的边界）。
     *
     * @property budgetMs 本刷新率单帧预算（毫秒）
     * @property frameTimeMs 本帧耗时（毫秒）
     */
    data class OnTime(
        val budgetMs: Float,
        val frameTimeMs: Float,
    ) : FrameBudgetVerdict

    /**
     * 掉帧：帧耗时严格大于预算。
     *
     * @property budgetMs 本刷新率单帧预算（毫秒）
     * @property frameTimeMs 本帧耗时（毫秒）
     * @property overMs 超预算时长（毫秒，恒为正）
     */
    data class Dropped(
        val budgetMs: Float,
        val frameTimeMs: Float,
        val overMs: Float,
    ) : FrameBudgetVerdict

    /**
     * 拒绝：帧耗时守卫未过；不产出掉帧累计，也不回退默认档。
     *
     * @property reason 拒绝细分码
     * @property detail 人类可读的拒收细节，供提示与单测逐字断言
     */
    data class Rejected(
        val reason: FrameBudgetRejectReason,
        val detail: String,
    ) : FrameBudgetVerdict
}

/**
 * 帧时判定状态（sealed 两态；调用方按分支穷尽，禁 `null` 兜底、禁静默降级）。
 */
sealed interface FrameBudgetState {

    /**
     * 跟踪态：携带累计计数与降级锁存；不可变快照，迁移产出新状态。
     *
     * @property config 判定配置（刷新率档位 + 降级阈值）
     * @property consecutiveDrops 当前连续掉帧数（≥ 0；正常帧清零，掉帧自增）
     * @property totalFrames 已判定帧总数（≥ 0）
     * @property droppedFrames 累计掉帧总数（≥ 0）
     * @property degraded 降级锁存：连续掉帧达阈值后置 true；锁存态不被后续正常帧自动解除
     */
    data class Tracking(
        val config: FrameBudgetConfig,
        val consecutiveDrops: Int,
        val totalFrames: Int,
        val droppedFrames: Int,
        val degraded: Boolean,
    ) : FrameBudgetState

    /**
     * 拒绝：配置 / 帧请求被守卫挡回；不产出累计计数，也不复活既有跟踪态。
     *
     * @property reason 拒绝细分码
     * @property detail 人类可读的拒收细节
     * @property previous 拒绝前状态快照；拒绝发生在首帧前时为 null
     */
    data class Rejected(
        val reason: FrameBudgetRejectReason,
        val detail: String,
        val previous: FrameBudgetState?,
    ) : FrameBudgetState
}
