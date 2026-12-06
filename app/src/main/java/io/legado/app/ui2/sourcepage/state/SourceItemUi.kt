package io.legado.app.ui2.sourcepage.state

/**
 * 单条书源条目：标识、名称、规则地址、分组、启用态与最近检查时间戳。
 * 纯 Kotlin 数据契约，零 Compose 依赖；相对时间文案由 [statusText] 按传入的当前时刻换算。
 *
 * @property id 书源唯一标识；用于回灌启用态与详情抽屉。
 * @property name 书源展示名，非空展示。
 * @property url 规则地址（baseUrl / 规则链接），可能为空串，域名由视图层剥离协议提取。
 * @property group 分组名；空白由分组函数归「未分组」。
 * @property enabled 是否启用；停用项不参与检索，筛选三档据此分流。
 * @property lastCheckMs 最近一次检查的 epoch 毫秒；≤0 表示尚未检查。
 */
data class SourceItemUi(
    val id: String,
    val name: String,
    val url: String,
    val group: String,
    val enabled: Boolean,
    val lastCheckMs: Long,
) {

    /**
     * 最近检查时间的相对文案，时钟倒挂 / 非法时间一律兜底、不抛异常：
     * - 未检查（≤0）→「尚未检查」；
     * - 一分钟内 / 时钟倒挂 →「刚刚」；
     * - 分钟 / 小时 / 天阶梯；超过一周 →「较久以前」。
     */
    fun statusText(nowMs: Long): String {
        if (lastCheckMs <= 0L) return "尚未检查"
        val diff = nowMs - lastCheckMs
        if (diff <= 0L) return "刚刚"
        val minute = diff / 60_000L
        val hour = diff / 3_600_000L
        val day = diff / 86_400_000L
        return when {
            minute < 1L -> "刚刚"
            hour < 1L -> "${minute} 分钟前"
            day < 1L -> "${hour} 小时前"
            day < 7L -> "${day} 天前"
            else -> "较久以前"
        }
    }
}
