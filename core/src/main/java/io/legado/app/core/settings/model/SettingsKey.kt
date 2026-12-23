package io.legado.app.core.settings.model

/**
 * 偏好键的类型化包装（@JvmInline，运行时不产生装箱开销）。
 *
 * 为什么要白名单而不是放任任意字符串：同步 / 迁移 / 落库三条路径都按键名流转，未知键可能是
 * 旧版本残留、拼写错误或对端塞来的私货；白名单把「认识的键」与「需要保留但不参与语义解释的键」
 * 分开，未知键在作用域裁决时归 Local、在解码时不污染已知字段。
 */
@JvmInline
value class SettingsKey(val path: String) {

    /** 该键是否在已知白名单内。 */
    val isKnown: Boolean get() = isKnown(path)

    companion object {
        /** 已知偏好键白名单，与 [AppSettings] 字段一一对应；新增字段必须同步这里。 */
        val KNOWN_KEYS: Set<String> = setOf(
            "themeId",
            "fontScale",
            "lineSpacing",
            "pageAnim",
            "keepScreenOn",
            "autoNight",
            "nightStartHour",
            "nightEndHour",
            "syncEnabled",
        )

        /** 未知键视为非法（不在白名单）；空串同样非法，不抛异常只返回 false。 */
        fun isKnown(path: String): Boolean = path in KNOWN_KEYS
    }
}
