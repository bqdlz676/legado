package io.legado.app.core.world

/**
 * 四季封闭枚举：世界状态快照的季节维度。
 *
 * 为什么用封闭枚举：季节取值只此四种，`when` 穷尽可拦住漏分支；wire 字符串
 * （spring / summer / autumn / winter）与资产 JSON `season` 字段逐字一致。
 * 未知串不抛穿透，回落 [SPRING] 内置默认季，由装配侧留痕（缺配置不崩口径）。
 */
enum class Season(
    /** wire 键：与 assets/presets/season 目录下 season 键的 `season` 字段一一对应。 */
    val wire: String,
    /** 季名标签：总纲「春桃夏荷秋菊冬雪」口径下的单字季名。 */
    val label: String,
) {
    SPRING("spring", "春"),
    SUMMER("summer", "夏"),
    AUTUMN("autumn", "秋"),
    WINTER("winter", "冬");

    companion object {
        /**
         * 按 wire 键解析；大小写 / 前后空白不敏感。
         * 认不出或空白回落 [SPRING]——内置默认季，保证任何畸形输入都能落一份合法快照。
         */
        fun fromWire(raw: String?): Season =
            entries.firstOrNull { it.wire == raw?.trim()?.lowercase() } ?: SPRING
    }
}
