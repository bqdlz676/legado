package io.legado.app.core.permdeepen.degrade

/**
 * 降级退路封闭枚举：主能力不可用时按哪条退让路径承接。纯 JVM 分型，不接触平台能力开关。
 *
 * 为什么枚举只承载路径标签、不自带顺序：退让顺序由 [DegradeChain.routes] 显式给定，
 * 同一能力在不同场景下退路次序可以不同；顺序收进规格而不是钉死在枚举里。
 */
enum class DegradeRoute(
    /** 人读短名：留痕与兜底说明取用，恒非空。 */
    val label: String,
) {

    /** 只读：只看不写，不改动本机数据。 */
    READ_ONLY("只读"),

    /** 缓存：先吃本机已有缓存，不触发被拒能力。 */
    USE_CACHE("缓存"),

    /** 手动补全：由用户手动补全原本靠权限自动化的内容。 */
    MANUAL_INPUT("手动补全"),

    /** 关闭功能：整条能力下线，并配说明告知用户。 */
    DISABLE_FEATURE("关闭功能"),
}
