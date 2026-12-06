package io.legado.app.core.host.permplan.deny

/**
 * 降级路径封闭枚举：权限被拒后功能往哪条退路走。纯 JVM 分型，不接触平台能力开关。
 */
enum class DenyPath {

    /** 改走只读：只看不写，不改动本机数据。 */
    READ_ONLY,

    /** 改走缓存：先吃本机已有缓存，不触发被拒能力。 */
    USE_CACHE,

    /** 改走手动输入：由用户手动补全原本靠权限自动化的内容。 */
    MANUAL_INPUT,

    /** 关功能：整条能力下线，并配说明告知用户。 */
    DISABLE_FEATURE,
}
