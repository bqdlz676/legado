package io.legado.app.core.permdeepen.probe

/**
 * 能力封闭分型：权限探测最终落到哪一类功能能力上。纯 JVM 枚举，不引用任何平台权限符号。
 *
 * 为什么独立成枚举而不直接用平台权限名：core 单测不能碰 android 包；枚举收口在纯计算层，
 * 接线层再把平台真实权限串翻成本包规范 key，新增能力只扩枚举，不改探测 / 报告两侧签名。
 */
enum class ProbeCapability(
    /** 规范 key：与权限串映射表对齐，大小写不敏感由 [fromKey] 统一收口。 */
    val key: String,
    /** 人读短名：留痕与报告展示用，恒非空，避免 UI 再翻一套口径。 */
    val label: String,
) {

    /** 本地存储：缓存落盘、导出文本、读内置 / 下载资源。 */
    LOCAL_STORAGE("storage", "本地存储"),

    /** 联网获取：书源规则、在线字典、按需下载资源。 */
    NETWORK_FETCH("network", "联网获取"),

    /** 通知提醒：章节完成 / 后台下载提醒。 */
    NOTIFICATION("notification", "通知提醒"),

    /** 位置筛选：附近 / 地域相关的内容筛选。 */
    LOCATION("location", "位置筛选"),

    /** 语音录入：语音朗读录入 / 语音输入。 */
    VOICE_MIC("microphone", "语音录入");

    companion object {

        /**
         * 按规范 key 反查能力；未登记 key 返回 `null`，不抛异常。
         *
         * 为什么反查失败给 null 而不是默认枚举：未登记权限属于「未知权限」，
         * 由探测件落 [ProbeStatus.UNKNOWN]，不能硬塞进某类能力造成误归因。
         */
        fun fromKey(key: String?): ProbeCapability? {
            val normalized = key?.trim()?.lowercase().orEmpty()
            if (normalized.isEmpty()) return null
            return enumValues<ProbeCapability>().firstOrNull { it.key == normalized }
        }
    }
}
