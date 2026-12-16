package io.legado.app.help.onboarding

/**
 * 落文 · 首次打开三步速览（规格锚点：`docs/落文-规格切片/落文-原文-05-缺项清单.md:83`
 * 「用户引导 | 首次打开 App 的 3 步速览」）。
 *
 * 本件只持有纯数据与纯判定，不引 Android / Compose；宿主 Activity 在 `ui/onboarding` 包装配，
 * 读写偏好与失败兜底归 [io.legado.app.help.config.AppConfig]。
 *
 * 三步各对应一个主位：书架 / 阅读 / 地图，每步一屏，标题 + 竖排说明文案。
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

    /** 地图主位：山川关隘，战场形势一览。 */
    MAP,
}

/**
 * 单步引导内容。
 *
 * @param focus 主位键
 * @param title 屏上标题
 * @param description 竖排说明文案；宿主逐字竖列渲染，空白仅作断句不参与竖排
 */
data class OnboardingStep(
    val focus: OnboardingFocus,
    val title: String,
    val description: String,
)

/**
 * 三步清单唯一真值。条目顺序即左右滑顺序：书架 → 阅读 → 地图。
 */
object OnboardingGuide {

    val steps: List<OnboardingStep> = listOf(
        OnboardingStep(
            focus = OnboardingFocus.BOOKSHELF,
            title = "书架",
            description = "收卷成册 续读一键即达",
        ),
        OnboardingStep(
            focus = OnboardingFocus.READER,
            title = "阅读",
            description = "逐页排版 墨香随指翻展",
        ),
        OnboardingStep(
            focus = OnboardingFocus.MAP,
            title = "地图",
            description = "山川关隘 战场形势一览",
        ),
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
