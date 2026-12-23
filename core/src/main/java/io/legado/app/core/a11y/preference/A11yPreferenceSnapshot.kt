package io.legado.app.core.a11y.preference

/**
 * 无障碍偏好不可变快照：朗读、大字、高对比、减少动效四个开关的纯数据模型，供宿主读取。
 *
 * 为什么需要它：无障碍开关分散在设置层与系统接线层之间流转，需要一个不随界面状态变化、可被
 * core 规则件直接消费的不可变载体；本件只持有四个布尔值，提供出厂默认派生与空值回落，
 * 不读系统无障碍服务、不碰 IO / 时钟 / 随机、不引平台 API。
 *
 * 〔派生口径〕入参为 `null` 的开关回落到出厂默认 [DEFAULT]；显式布尔原样保留。模型自身不可变，
 * 调整开关经 `copy` 产出新快照，不在原对象上改值。纯数据：同输入两次相等。
 */
data class A11yPreferenceSnapshot(
    /** 朗读（读屏 / 语音播报）开关。 */
    val readAloud: Boolean,
    /** 大字模式开关。 */
    val largeText: Boolean,
    /** 高对比模式开关。 */
    val highContrast: Boolean,
    /** 减少动效开关：开启后翻页 / 高亮动画让位给静态切换。 */
    val reduceMotion: Boolean,
) {

    companion object {

        /** 出厂默认快照：四开关初始全关；上层用户开启后再经派生覆盖。 */
        val DEFAULT: A11yPreferenceSnapshot = A11yPreferenceSnapshot(
            readAloud = false,
            largeText = false,
            highContrast = false,
            reduceMotion = false,
        )

        /**
         * 由默认值派生快照：任一开关传 `null` 回落 [DEFAULT] 对应项，显式布尔原样保留。
         * @param readAloud 朗读开关；null 走默认。
         * @param largeText 大字开关；null 走默认。
         * @param highContrast 高对比开关；null 走默认。
         * @param reduceMotion 减少动效开关；null 走默认。
         */
        fun derive(
            readAloud: Boolean? = null,
            largeText: Boolean? = null,
            highContrast: Boolean? = null,
            reduceMotion: Boolean? = null,
        ): A11yPreferenceSnapshot = A11yPreferenceSnapshot(
            readAloud = readAloud ?: DEFAULT.readAloud,
            largeText = largeText ?: DEFAULT.largeText,
            highContrast = highContrast ?: DEFAULT.highContrast,
            reduceMotion = reduceMotion ?: DEFAULT.reduceMotion,
        )
    }
}
