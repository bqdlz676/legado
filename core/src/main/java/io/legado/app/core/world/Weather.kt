package io.legado.app.core.world

/**
 * 天气封闭枚举：世界状态快照的天气维度（MAP-STATE-01 单一快照五要素之一）。
 *
 * 为什么用封闭枚举：天气取值只此四种，`when` 穷尽可拦住漏分支；wire 字符串
 * （clear / cloudy / rain / snow）与后续 biome 天气预设键逐字对齐。
 * 未知串不抛穿透，回落 [CLEAR] 内置默认天气，与季节枚举同一套缺件兜底口径。
 *
 * 边界：本枚举只携天气类别与直显名，不携温度 / 降水量等 biome 数值——
 * 地域气候数值属 MAP-SEASON-01 另单，本件不抢其配置。
 */
enum class Weather(
    /** wire 键：与天气预设 `weather` 字段一一对应。 */
    val wire: String,
    /** 卡片 / 状态条直显名。 */
    val label: String,
) {
    CLEAR("clear", "晴"),
    CLOUDY("cloudy", "阴"),
    RAIN("rain", "雨"),
    SNOW("snow", "雪");

    companion object {
        /**
         * 按 wire 键解析；大小写 / 前后空白不敏感。
         * 认不出或空白回落 [CLEAR]——内置默认天气，保证任何畸形输入都能落合法快照。
         */
        fun fromWire(raw: String?): Weather =
            entries.firstOrNull { it.wire == raw?.trim()?.lowercase() } ?: CLEAR
    }
}
