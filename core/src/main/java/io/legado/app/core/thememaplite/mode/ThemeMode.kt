package io.legado.app.core.thememaplite.mode

/**
 * 三模式：日读 / 夜读 / 护眼；core 只认枚举，不收自由字符串。
 *
 * 为什么枚举收口：模式名在持久化、同步、展示之间流转，自由字符串易出别名漂移；
 * 枚举原名是唯一键，中文别名只在解析入口做一次性映射。
 */
enum class ThemeMode {
    /** 日读：纸本暖底，默认回落档。 */
    DAY,

    /** 夜读：深底浅墨。 */
    NIGHT,

    /** 护眼：低饱和暖绿纸。 */
    EYE_CARE,
    ;

    companion object {
        /** 缺失 / 非法之外的默认回落档：日读纸本。 */
        val DEFAULT: ThemeMode = DAY

        /**
         * 键名解析：接受枚举原名与中文别名，忽略大小写与首尾空白；
         * 空串 / 不匹配返回 null，由回退层区分「缺失」与「非法」。
         */
        fun fromKey(raw: String?): ThemeMode? {
            val text = raw?.trim().orEmpty()
            if (text.isEmpty()) return null
            return when (text.uppercase()) {
                "DAY", "日", "日读", "白天" -> DAY
                "NIGHT", "夜", "夜读", "暗色" -> NIGHT
                "EYE_CARE", "护眼", "护目" -> EYE_CARE
                else -> null
            }
        }
    }
}
