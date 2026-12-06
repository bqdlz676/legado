package io.legado.app.core.settingsdeepen.reset

/**
 * 批量重置口径枚举：全量重置或按分类重置（纯 JVM，封闭枚举无逃逸口）。
 *
 * 为什么口径在请求构造期写死而不是执行时挑：分类名随 [ResetScope.CATEGORY] 一起校验，
 * 避免执行到一半才发现「选了分类却没给分类名」；枚举两值穷尽，`when` 分派无漏支。
 */
enum class ResetScope {

    /** 全量：重置项表内所有未进白名单的键。 */
    ALL,

    /** 按分类：只重置 [ResetRequest.category] 命中的项；分类名由请求构造期校验非空白。 */
    CATEGORY,
}
