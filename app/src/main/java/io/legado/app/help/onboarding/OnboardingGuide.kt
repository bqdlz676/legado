package io.legado.app.help.onboarding

/**
 * 落文 · 首次打开三步速览（规格锚点：`docs/落文-规格切片/落文-原文-05-缺项清单.md:83`
 * 「用户引导 | 首次打开 App 的 3 步速览」）。
 *
 * 本件只持有纯数据与纯判定，不引 Android / Compose；宿主 Activity 在 `ui/onboarding` 包装配，
 * 读写偏好与失败兜底归 [io.legado.app.help.config.AppConfig]。
 *
 * 三步各对应一个主位：书架 / 阅读 / 地图；标题与说明文案由宿主按主位键从 strings 资源取，
 * 本模型不持有可见字面量，以走多语言翻译与集中校稿。
 */

/**
 * 引导步所指的主位键。
 *
 * 宿主按取值落文案；未来新增主位时此处扩枚举，页面渲染层按清单遍历，不写第二步数。
 */
enum class OnboardingFocus {
    /** 书架主位：收卷成册，续读一键即达。 */
    BOOKSHELF,

    /** 阅读主位：逐页排版，墨香随指翻展。 */
    READER,

    /** 地图主位：山川关隘，星图形势一览。 */
    MAP,
}

/**
 * 单步引导内容。
 *
 * @param focus 主位键；标题 / 竖排说明文案由宿主按 [focus] 从资源取，模型层不存可见串
 */
data class OnboardingStep(
    val focus: OnboardingFocus,
)

/**
 * 三步清单唯一真值。条目顺序即左右滑顺序：书架 → 阅读 → 地图。
 */
object OnboardingGuide {

    val steps: List<OnboardingStep> = listOf(
        OnboardingStep(OnboardingFocus.BOOKSHELF),
        OnboardingStep(OnboardingFocus.READER),
        OnboardingStep(OnboardingFocus.MAP),
    )

    /** 总步数；宿主翻页边界以此收口，不另写第二套步长。 */
    val stepCount: Int get() = steps.size

    /**
     * 按序号取步；越界 / 未知序号回落首步，页面不崩、不出空屏。
     */
    fun stepAt(index: Int): OnboardingStep = steps.getOrElse(index) { steps.first() }
}

/**
 * 首启判定纯函数：未看过才引导，已看过不弹。
 *
 * 偏好层读失败的「按已读处理」兜底在 AppConfig 取值侧完成；本函数只收布尔事实，不碰上下文。
 *
 * @param seen 偏好层回读的「已看过」事实
 * @return true 表示需要展示三步速览
 */
fun shouldShowOnboarding(seen: Boolean): Boolean = !seen
