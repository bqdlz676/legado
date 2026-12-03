package io.legado.app.ui.main

/**
 * 书架封面 → 阅读页转场动效档状态机（ui/main 层纯 JVM 状态定义）。
 *
 * 职责边界：本件只管「封面点入阅读页」这一次过场的动效档选择（共享元素 / 淡入 / 直切）、
 * 档模型（时长毫秒、缓动键）、校验结论快照与事件；不画 Compose、不取平台时钟、不压返回栈。
 * 分域：底部 Tab 跨槽方向 / 去抖归 WB46 [TabTransitionMachine]；壳级页栈归 WB110
 * [BottomNavMachine]；章节级纱幕遮罩浓度 / 色温求解归 core/render SilkVeilTransition；
 * spring 刚度 / 阻尼单源归 ui/motion/contract MotionSpec，本件不引用其类型（同包外 ui 包
 * 禁反向依赖），时长与缓动键表在本件常量区独立登记，并存差异见交付报告 W22 冲突矩阵。
 *
 * 纯 Kotlin：不 import android.* / androidx.* / io.legado.app.ui.*，可在普通 JVM
 * 单测内直接构造与断言；全部集合按固定序登记，结论不依赖 hash 序。
 */

/**
 * 缓动键集：本件认可的缓动曲线键封闭集，键名只做标识，曲线四参数由画面层按键回源规格。
 *
 * 规格锚点（W21，docs/落文-规格切片/切片-15-全局动效铁律.md:7）：
 *  [MASK_FADE] 遮罩淡入淡出 cubic-bezier(0.4,0,0.6,1)；[CARD_ENTER] 卡片浮入
 *  cubic-bezier(0.22,0.61,0.36,1)；[PAGE_PEEL] 翻页掀角 cubic-bezier(0.4,0,0.2,1)；
 *  [OVERSHOOT] 气泡弹入 cubic-bezier(0.34,1.56,0.64,1)；[EASE_OUT] Sheet 弹起默认
 *  ease-out；[NONE] 直切无曲线，规格直切条目无曲线原文，兜底取值。
 */
object TransitionEasingKeys {

    /** 直切：无动画曲线，与 [TransitionSpecKind.DIRECT] 配套。 */
    const val NONE: String = "none"

    /** 遮罩淡入淡出曲线键：cubic-bezier(0.4,0,0.6,1)，对称进出不抢。 */
    const val MASK_FADE: String = "mask_fade"

    /** 卡片浮入曲线键：cubic-bezier(0.22,0.61,0.36,1)，减速入稳落。 */
    const val CARD_ENTER: String = "card_enter"

    /** 翻页掀角曲线键：cubic-bezier(0.4,0,0.2,1)，匀速掀、急落。 */
    const val PAGE_PEEL: String = "page_peel"

    /** 气泡弹入曲线键：cubic-bezier(0.34,1.56,0.64,1)，欠阻尼过冲。 */
    const val OVERSHOOT: String = "overshoot"

    /** 默认 ease-out 曲线键：Sheet 弹起量级，规格未给四参数。 */
    const val EASE_OUT: String = "ease_out"

    /** 固定序登记的缓动键全表；成员判定走 [ALL]，遍历一律走本表固定序，不依赖 hash 序。 */
    val ORDER: List<String> = listOf(
        NONE,
        MASK_FADE,
        CARD_ENTER,
        PAGE_PEEL,
        OVERSHOOT,
        EASE_OUT,
    )

    /** 缓动键封闭集；不在集内的键由解析器显式拒绝，不静默兜底曲线。 */
    val ALL: Set<String> = ORDER.toSet()
}

/**
 * 转场动效档封闭集：书架封面 → 阅读页的三种进入方式。
 *
 * 档模型：每档携带默认时长毫秒数与默认缓动键；解析器允许宿主按档覆盖时长 / 缓动键，
 * 覆盖值仍须过本件校验（时长非正、缓动键不在集内一律拒绝）。
 *
 * 时长锚点（W21，docs/落文-规格切片/切片-15-全局动效铁律.md:7）：
 *  [SHARED_ELEMENT] 承接封面点触，对齐点触反馈 120ms；[FADE] 对齐遮罩淡入淡出 200ms；
 *  [DIRECT] 直切 0ms 无动画，规格无直切条目，兜底取瞬时档。共享元素曲线取卡片浮入键
 *  [TransitionEasingKeys.CARD_ENTER]（元素随封面形态收拢入画，同减速落位量级）。
 */
enum class TransitionSpecKind(

    /** 本档默认动画时长毫秒数；[DIRECT] 恒为 0。 */
    val defaultDurationMillis: Long,

    /** 本档默认缓动键，取值见 [TransitionEasingKeys] 封闭集。 */
    val defaultEasingKey: String,
) {

    /** 共享元素：封面缩略图形态过渡到阅读页，120ms 点触反馈量级。 */
    SHARED_ELEMENT(120L, TransitionEasingKeys.CARD_ENTER),

    /** 淡入：遮罩式进出阅读页，200ms 遮罩淡入淡出量级。 */
    FADE(200L, TransitionEasingKeys.MASK_FADE),

    /** 直切：无动画瞬时落终态，0ms、无曲线。 */
    DIRECT(0L, TransitionEasingKeys.NONE);

    companion object {

        /**
         * 档名键 → 档位；大小写不敏感，空白 / 未知键返回 null，由解析器走显式拒绝分支，
         * 不做静默兜底档位。
         */
        fun byKey(key: String?): TransitionSpecKind? = when (key?.trim()?.uppercase()) {
            "SHARED_ELEMENT", "SHARED", "ELEMENT" -> SHARED_ELEMENT
            "FADE", "FADE_IN", "FADEIN" -> FADE
            "DIRECT", "CUT", "INSTANT" -> DIRECT
            else -> null
        }
    }
}

/**
 * 拒绝原因：每条边界分支显式登记，禁 null 兜底、禁静默吞请求。
 *
 * 被拒绝的请求不产出动效档；原始请求随 [TransitionSpecState.Rejected] 原样保留，
 * 便于改输入后直接重试。
 */
enum class TransitionSpecRejectReason {

    /** 档名键空白 / 无法解析到在册三档之一（共享元素 / 淡入 / 直切）。 */
    UNKNOWN_KIND,

    /** 动画档请求时长为 0 或负数；直切档恒 0 不触发本原因。 */
    NON_POSITIVE_DURATION,

    /** 显式传入的缓动键为空白串。 */
    BLANK_EASING,

    /** 缓动键不在 [TransitionEasingKeys.ALL] 封闭集之内。 */
    UNKNOWN_EASING,
}

/**
 * 降级原因：系统侧关闭动画时一律降级直切，原因随结论留痕，禁静默直切不留记录。
 */
enum class TransitionSpecDegradeReason {

    /** 系统动画 / 无障碍 reduce-motion 开关关闭：任何档都降级为瞬时直切。 */
    SYSTEM_ANIMATION_OFF,
}

/**
 * 转场档解析结论（sealed 三态）。
 *
 * 态族：校验通过落 [Settled]（携带档、时长、缓动键与夹取留痕）；系统动画关闭落
 * [DegradedDirect]（携带降级原因与解析出的原档）；任一校验失败落 [Rejected]
 * （携带原因码与原始请求）。无 null 兜底、无空白态。
 */
sealed class TransitionSpecState {

    /**
     * 已定档：校验通过，可交画面层装配转场。
     *
     * @property kind 解析在册的动效档
     * @property durationMillis 最终生效时长毫秒数；超上限时已夹回 [MAX_DURATION_MILLIS]
     * @property easingKey 最终生效缓动键，属于 [TransitionEasingKeys.ALL]
     * @property clamped 时长是否被上限夹取过；true 时 [durationMillis] 等于上限，原值见
     *   [requestedDurationMillis]
     * @property requestedDurationMillis 宿主原始请求时长；未覆盖档默认值时为 null
     */
    data class Settled(
        val kind: TransitionSpecKind,
        val durationMillis: Long,
        val easingKey: String,
        val clamped: Boolean,
        val requestedDurationMillis: Long?,
    ) : TransitionSpecState()

    /**
     * 已降级直切：系统动画关闭等不可用条件下，瞬时落终态；降级原因必须随结论回报，
     * 不允许静默直切。
     *
     * @property reason 降级原因码
     * @property requestedKind 关闭前尝试解析出的档；档名未知时为 null，供日志回源
     */
    data class DegradedDirect(
        val reason: TransitionSpecDegradeReason,
        val requestedKind: TransitionSpecKind?,
    ) : TransitionSpecState()

    /**
     * 拒绝：请求未通过校验，未产出动效档。
     *
     * @property reason 拒绝原因码
     * @property request 原始请求原样保留，便于改输入后直接重试
     */
    data class Rejected(
        val reason: TransitionSpecRejectReason,
        val request: TransitionSpecRequest,
    ) : TransitionSpecState()

    companion object {

        /**
         * 时长上限：超过该值的请求时长夹回本上限并在 [Settled.clamped] 留痕。
         *
         * 兜底取值：切片-15:7 表内最长动画条目为翻页掀角 400ms；上限取该最长档，
         * 超出即视为异常输入夹回，不向更慢的档放行。
         */
        const val MAX_DURATION_MILLIS: Long = 400L

        /** 初始态：未收到任何解析请求；按拒绝态留空请求，避免 null 兜底结论。 */
        val Initial: TransitionSpecState = Rejected(
            TransitionSpecRejectReason.UNKNOWN_KIND,
            TransitionSpecRequest(kindKey = null, durationMillis = null, easingKey = null, animationsEnabled = true),
        )
    }
}

/**
 * 解析请求：状态机唯一输入快照，由宿主组装后交 [TransitionSpecResolver]。
 *
 * @property kindKey 档名键（沿 [TransitionSpecKind.byKey] 口径）；null 走档默认值前先解析
 * @property durationMillis 请求覆盖时长毫秒数；null 取档默认时长
 * @property easingKey 请求覆盖缓动键；null 取档默认缓动键
 * @property animationsEnabled 系统动画 / reduce-motion 开关；false 一律降级直切
 */
data class TransitionSpecRequest(
    val kindKey: String?,
    val durationMillis: Long?,
    val easingKey: String?,
    val animationsEnabled: Boolean,
)

/**
 * 转场档事件：状态机唯一入口。
 *
 * 宿主只发事件、不直接改 [TransitionSpecState]；解析规则见 [TransitionSpecResolver]，
 * 纯函数，不碰平台 / 网络 / Compose。
 */
sealed interface TransitionSpecEvent {

    /**
     * 解析请求：按请求快照装配动效档；校验失败落拒绝态，系统关闭动画落降级直切态。
     *
     * @property request 本次解析请求快照
     */
    data class Resolve(val request: TransitionSpecRequest) : TransitionSpecEvent
}
