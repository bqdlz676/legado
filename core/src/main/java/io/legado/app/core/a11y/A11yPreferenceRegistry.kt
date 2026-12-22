package io.legado.app.core.a11y

import io.legado.app.core.a11y.preference.A11yPreferenceSnapshot

/**
 * PRIV-ACCESS-01 无障碍偏好持久化注册表与标签集中管理。
 *
 * 规格落点（§6.6 PRIV-ACCESS-01）：关怀模式/大字体全界面联动；无障碍标签资产集中管理，为自绘控件
 * 提供 contentDescription 与焦点顺序；可访问性树按屏懒构建、动效可减弱、关键控件提供文本替代。
 * 断言：TalkBack 可走完 书架→阅读→听书 主线；开启后帧率不明显下降。
 *
 * 基线差距：`A11yPreferenceSnapshot` 是不可变载体，上游落盘未核到；标签分散在约 100 个自绘控件上。
 * 本件把「偏好字段 → 持久化键」「控件键 → 默认播报标签」收口为注册表，落盘与焦点顺序由宿主接线。
 *
 * 二阶影响：
 *  - 大字体/高对比/减弱动效三开关落盘后全界面同源读取，不逐页面各判；
 *  - 标签集中登记：自绘控件缺 label 时回退注册表默认值，保证 TalkBack 有文本替代；
 *  - 可访问性树按屏懒构建：注册表只提供标签与顺序，不预建树，避免长列表/3D 拖慢读屏。
 */
object A11yPreferenceRegistry {

    /** 持久化键名（与 `PreferKey` 对齐；上层接 SP 时按此名读写）。 */
    const val KEY_READ_ALOUD = "a11yReadAloud"
    const val KEY_LARGE_TEXT = "a11yLargeText"
    const val KEY_HIGH_CONTRAST = "a11yHighContrast"
    const val KEY_REDUCE_MOTION = "a11yReduceMotion"

    /**
     * 快照转持久化 map：四开关逐项落盘；未开启项显式 false。
     */
    fun toPreferenceMap(snapshot: A11yPreferenceSnapshot): Map<String, Boolean> = mapOf(
        KEY_READ_ALOUD to snapshot.readAloud,
        KEY_LARGE_TEXT to snapshot.largeText,
        KEY_HIGH_CONTRAST to snapshot.highContrast,
        KEY_REDUCE_MOTION to snapshot.reduceMotion,
    )

    /**
     * 由持久化 map 还原快照；缺键回落出厂默认 [A11yPreferenceSnapshot.DEFAULT]。
     */
    fun fromPreferenceMap(map: Map<String, Boolean>): A11yPreferenceSnapshot =
        A11yPreferenceSnapshot.derive(
            readAloud = map[KEY_READ_ALOUD],
            largeText = map[KEY_LARGE_TEXT],
            highContrast = map[KEY_HIGH_CONTRAST],
            reduceMotion = map[KEY_REDUCE_MOTION],
        )

    /** 控件播报标签注册表：控件键 → 默认 contentDescription。 */
    private val labelRegistry: Map<String, String> = mapOf(
        "shelf.book" to "书架书籍",
        "shelf.enter" to "进入书籍",
        "reader.page" to "阅读页",
        "reader.tts" to "朗读",
        "reader.highlight" to "划线批注",
        "reader.toc" to "目录",
        "search.input" to "搜索输入框",
        "back" to "返回",
    )

    /** 取控件默认播报标签；未登记回落控件键本身（保证不缺文本替代）。 */
    fun labelFor(controlKey: String): String =
        labelRegistry[controlKey] ?: controlKey

    /** 注册表收录的控件键（供覆盖率核对）。 */
    fun registeredControls(): Set<String> = labelRegistry.keys

    /**
     * 可访问性树是否按屏懒构建：规格要求按屏懒构建，本标识供宿主核对接线口径。
     */
    const val LAZY_TREE_PER_SCREEN = true
}
