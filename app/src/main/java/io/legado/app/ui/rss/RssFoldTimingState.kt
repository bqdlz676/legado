package io.legado.app.ui.rss

/**
 * RSS 订阅分组折叠 / 展开动画时长、插值与打断重定向的状态模型、sealed 状态、事件与集中阈值定义
 * （纯 Kotlin，纯浮点与时间算术，不碰平台 / 视图类型）。
 *
 * 为什么存在：分组行折叠 / 展开除了「折还是展」的离散记忆（归 [RssGroupFoldState] /
 * [RssGroupFolder]），还需要一条动画节奏链路：单次过渡多长时间、按什么缓动插值、在途动画被
 * 反向手势打断时从当前进度重定向到新目标、在给定时刻采样进度落在哪一帧。若把时长、缓动系数、
 * 在途记录藏进 ViewModel 的可空字段，零 / 负时长、目标进度越界、重复触发、无在途却打断、采样
 * 落在区间外、缓动参数非法都会被静默夹成默认动画；本件把每个出口钉成 sealed 分支，消费方按态
 * 穷尽，禁 `null` 兜底、禁静默降级、禁空白态。
 *
 * 〔分工〕本件只定义模型、状态、事件、采样结论与集中阈值；时长守卫、打断重定向、进度插值与
 * 采样规则见 [RssFoldTimingPlanner]。可见性 / 折叠记忆归 [RssGroupFoldState]，置顶归排序链
 * [FeedOrderMachine]，未读计数归 [UnreadCounter]；本件不管可见性、不管未读计数、不管置顶，
 * 不读系统时钟（时间戳全为入参），不持有视图对象。
 *
 * 〔纯度〕本件零平台依赖：不 import `android.*` / `androidx.*` / `io.legado.app.ui.*`
 * （包声明 `io.legado.app.ui.rss` 非 import；同包类型可直接引用）。
 */

/**
 * 折叠动画链路集中阈值：魔法数只在此处出现一次，改口径只改本对象，调用方与测试都回源这里。
 */
object RssFoldTimingLimits {

    /**
     * 单次折叠 / 展开过渡默认时长（毫秒）。
     *
     * 〔W21 锚点〕`docs/落文-规格切片/切片-15-全局动效铁律.md:7` 全局动效时长表列「遮罩淡入
     * 淡出 200ms cubic-bezier(0.4,0,0.6,1)」；该表无「分组折叠 / 展开」条目（其余为 120 /
     * 250 / 350 / 400 / 600ms 档）。分组行高度过渡与遮罩淡入淡出同属短过渡，取 200ms 兜底；
     * 规格补分组折叠条目后回源改一处。
     */
    const val DEFAULT_DURATION_MS: Long = 200L

    /**
     * 单次过渡时长上限（毫秒）：超出视为排程脏数据，整批拒绝，不静默拉长。
     *
     * 〔W21 兜底〕规格切片与设计规格均无折叠动画时长上限条目；仓内既有 6000 数值为
     * `core/chronicle/SexagenaryCycle.kt` 干支跨度与 `core/anomaly/AnomalyDirector.kt`
     * 演出总时长，均与界面过渡不同义，无可引行号。兜底取 6_000ms：手势过渡超过 6s 已脱离
     * 「点按折展」现实节奏，超长排程只能是上游错配，拒绝比静默放任更安全。
     */
    const val MAX_DURATION_MS: Long = 6_000L

    /**
     * 落位判定占比：打断重定向时，当前进度与新目标进度之差不超过该占比，视为已落位，直接收口
     * 不再起新动画。
     *
     * 〔W21 锚点〕`core/src/main/java/io/legado/app/core/host/SheetHostContract.kt:94`
     * `DISMISS_THRESHOLD = 0.15f`（仓内既有 0.15 占比阈值口径；该处判 Sheet 拖拽回弹，本件
     * 借同数值作动画落位邻域，语义不同义，数值回源同一既有常量口径）。
     */
    const val SETTLE_FRACTION: Float = 0.15f

    /**
     * 快速甩动速度阈值（px/s，正值）：打断时手势速度不低于该阈值，视为快速反向重定向，不受
     * [SETTLE_FRACTION] 落位邻域约束，强制从当前进度起新过渡。
     *
     * 〔W21 锚点〕`core/src/main/java/io/legado/app/core/host/SheetHostContract.kt:98`
     * `DISMISS_VELOCITY_PX_PER_SEC = 600f`（仓内既有 600 速度阈值；该处判 Sheet 快速下甩
     * 关闭，本件借同数值作快速重定向门槛，数值回源既有常量口径；本件只存阈值数值，不接平台
     * 速度采集）。
     */
    const val FLING_VELOCITY_PX_PER_SEC: Float = 600f
}

/**
 * 缓动曲线封闭集合：曲线名自给命名，视觉层按名映射实现曲线；本件只给纯函数插值系数，不引动画库。
 *
 * @property easingName 稳定曲线名（拒绝分支与单测按名对账，不靠自由文案猜曲线）
 */
enum class RssFoldTimingEasing(val easingName: String) {

    /** 线性：匀速过渡，f(t)=t。 */
    LINEAR("linear"),

    /** 外缓动：起步快、收尾慢，f(t)=1-(1-t)²。 */
    EASE_OUT("ease-out"),

    /** 两端缓动：中段快、首尾慢，分段二次曲线。 */
    EASE_IN_OUT("ease-in-out"),

    /** 回弹超调：收尾轻微越过目标再回稳，回弹幅度受配置 overshoot 系数缩放。 */
    OVERSHOOT("overshoot");

    companion object {
        /** 按曲线名解析；大小写敏感，未知名返回 `null`（落 [RssFoldTimingState.Rejected] 缓动非法分支）。 */
        fun fromName(name: String?): RssFoldTimingEasing? =
            values().firstOrNull { it.easingName == name }
    }
}

/**
 * 单次折叠 / 展开过渡配置：时长、缓动曲线与回弹系数，只携纯数值字段，不挂时钟或视图引用。
 *
 * @property durationMs 过渡时长（毫秒，必须 > 0 且不超过 [RssFoldTimingLimits.MAX_DURATION_MS]）
 * @property easing 缓动曲线；非法曲线名入口见 [RssFoldTimingEasing.fromName]
 * @property overshoot 回弹幅度系数（闭区间 [0,1]；仅 [RssFoldTimingEasing.OVERSHOOT] 使用，
 *   0 表示不超调；越界 / NaN 落缓动非法拒绝分支）
 */
data class RssFoldTimingConfig(
    val durationMs: Long,
    val easing: RssFoldTimingEasing,
    val overshoot: Float,
) {
    companion object {

        /** 回源 [RssFoldTimingLimits] 默认阈值与线性曲线构造一份配置；默认值只在此入口集中取用。 */
        fun defaults(): RssFoldTimingConfig = RssFoldTimingConfig(
            durationMs = RssFoldTimingLimits.DEFAULT_DURATION_MS,
            easing = RssFoldTimingEasing.LINEAR,
            overshoot = 0f,
        )
    }
}

/**
 * 一条在途过渡记录：从起始进度到目标进度，落在给定时间窗内；不可变快照，迁移产出新记录。
 *
 * @property groupKey 分组稳定键（归一形式；空白键在入口即拒收）
 * @property fromProgress 起始进度（闭区间 [0,1]；0 = 全折叠，1 = 全展开）
 * @property toProgress 目标进度（闭区间 [0,1]）
 * @property startMs 过渡起始时刻（epoch 毫秒；入参给定，本件不读系统时钟）
 * @property durationMs 过渡时长（毫秒，必须 > 0）
 * @property easing 本记录使用的缓动曲线
 * @property overshoot 回弹幅度系数（闭区间 [0,1]）
 */
data class RssFoldTimingRecord(
    val groupKey: String,
    val fromProgress: Float,
    val toProgress: Float,
    val startMs: Long,
    val durationMs: Long,
    val easing: RssFoldTimingEasing,
    val overshoot: Float,
)

/** 拒绝细分码：与 [RssFoldTimingState.Rejected] 一一对应；每条守卫闸一个码，原因可直接展示核对。 */
enum class RssFoldTimingRejectReason {

    /** 组键为空白串：空白在入口即拒收，不落空白分组记录。 */
    BLANK_GROUP_KEY,

    /** 时长为零或负：durationMs ≤ 0，排不出正时间窗；整批拒绝，不静默夹成默认时长。 */
    DURATION_NON_POSITIVE,

    /** 目标进度越界：目标 / 重定向进度 < 0、> 1 或为 NaN；整批拒绝，不静默夹到边界。 */
    TARGET_OUT_OF_RANGE,

    /** 同一组重复触发：目标组已有在途过渡，再次显式起新过渡被拒收；反向改走打断重定向入口。 */
    REPEATED_TRIGGER,

    /** 打断时无在途动画：被打断组空闲 / 已收口 / 未登记，无在途记录可重定向；显式拒绝。 */
    INTERRUPT_WHEN_IDLE,

    /** 缓动参数非法：曲线名解析不到枚举，或回弹系数越界 / NaN；整批拒绝，不静默回退线性。 */
    INVALID_EASING,
}

/**
 * 折叠动画链路状态（sealed 三态；调用方按分支穷尽，禁 `null` 兜底、禁静默降级）。
 */
sealed interface RssFoldTimingState {

    /**
     * 空闲态：没有任何在途过渡；已落位分组及其定格进度留存在 [settled]。
     *
     * @property settled 已落位分组键 → 定格进度（闭区间 [0,1]；快照副本，外部改原 Map 不影响状态）
     */
    data class Idle(val settled: Map<String, Float>) : RssFoldTimingState

    /**
     * 在途态：携带尚未收口的过渡记录；同组至多一条记录。
     *
     * @property active 在途记录（组键 → 记录，快照副本）
     * @property settled 已落位分组键 → 定格进度（不含在途组；在途组进度由记录投影）
     */
    data class Running(
        val active: Map<String, RssFoldTimingRecord>,
        val settled: Map<String, Float>,
    ) : RssFoldTimingState

    /**
     * 拒绝：配置或请求被守卫挡回；不产出在途记录，也不复活既有过渡。
     *
     * @property reason 拒绝细分码
     * @property groupKey 触发拒绝的组键；空白键场景保留原始入参供提示与断言，可能为空串
     * @property detail 人类可读的拒收细节，供提示与单测逐字断言
     * @property previous 拒绝前状态快照；拒绝发生在首帧前时为 null
     */
    data class Rejected(
        val reason: RssFoldTimingRejectReason,
        val groupKey: String?,
        val detail: String,
        val previous: RssFoldTimingState?,
    ) : RssFoldTimingState
}

/**
 * 进度采样结论（sealed 四态；采样是只读查询，不迁移状态）。
 *
 * 采样时刻落在动画区间外不抛异常、不返回 null，按时刻分落 [BeforeStart] / [AfterEnd] 两个
 * 确定分支；组未登记落 [UnknownGroup]。
 */
sealed interface RssFoldTimingSample {

    /**
     * 命中帧：时刻落在在途区间（含端点）内，返回插值后的进度。
     *
     * @property groupKey 被采样分组键
     * @property progress 采样进度（闭区间 [0,1]，按缓动曲线插值）
     * @property fraction 归一化时间比例（闭区间 [0,1]，未套缓动的原始时间比）
     */
    data class Sampled(
        val groupKey: String,
        val progress: Float,
        val fraction: Float,
    ) : RssFoldTimingSample

    /** 采样时刻早于过渡起始时刻；区间外确定分支，进度不向前外推。 */
    data class BeforeStart(
        val groupKey: String,
        val atMs: Long,
        val startMs: Long,
    ) : RssFoldTimingSample

    /** 采样时刻晚于过渡结束时刻；区间外确定分支，进度不向后外推。 */
    data class AfterEnd(
        val groupKey: String,
        val atMs: Long,
        val endMs: Long,
    ) : RssFoldTimingSample

    /** 组键不在已知集内；不落空白壳，不猜默认进度。 */
    data class UnknownGroup(val groupKey: String) : RssFoldTimingSample
}

/**
 * 折叠动画链路事件（sealed 两类：起新过渡、打断重定向）；采样走 [RssFoldTimingPlanner.sample]
 * 只读查询，不进事件流。
 */
sealed interface RssFoldTimingEvent {

    /**
     * 起新过渡：把分组从当前定格进度推到目标进度；目标组已有在途记录落重复触发拒绝。
     *
     * @property groupKey 分组稳定键
     * @property targetProgress 目标进度（闭区间 [0,1]；0 全折叠，1 全展开）
     * @property startMs 过渡起始时刻（epoch 毫秒，入参给定）
     * @property config 过渡配置（时长 / 缓动 / 回弹系数）
     */
    data class Start(
        val groupKey: String,
        val targetProgress: Float,
        val startMs: Long,
        val config: RssFoldTimingConfig,
    ) : RssFoldTimingEvent

    /**
     * 打断重定向：在途过渡被反向手势打断，从打断时刻的当前进度改推到新目标；无在途记录落
     * 打断空闲拒绝。
     *
     * @property groupKey 分组稳定键
     * @property redirectToProgress 重定向目标进度（闭区间 [0,1]）
     * @property atMs 打断时刻（epoch 毫秒，入参给定）
     * @property velocityPxPerSec 打断手势速度（px/s；用于快速甩动门槛判定，负值按 0 口径处理）
     */
    data class Interrupt(
        val groupKey: String,
        val redirectToProgress: Float,
        val atMs: Long,
        val velocityPxPerSec: Float,
    ) : RssFoldTimingEvent
}
