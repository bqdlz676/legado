package io.legado.app.ui.config.b3

import io.legado.app.constant.PreferKey

/**
 * R14 墨水屏静态模式 · 状态聚合（纯 JVM，零 Android / Compose 依赖，可直接单测）。
 *
 * 输入为四项开关的布尔值：关动画 / 关粒子 / 关 3D / 黑白灰配色；本件只归拢状态与
 * 生成摘要文案，不读 SharedPreferences、不触发副作用。四项开关相互独立，任意组合
 * 都允许出现，不互相绑定。
 *
 * @param animDisabled 关动画是否生效（对应 [PreferKey.noAnimScrollPage]）
 * @param particlesDisabled 关粒子是否生效（对应 [PreferKey.noParticle]）
 * @param threeDDisabled 关 3D 是否生效（对应 [PreferKey.no3D]）
 * @param grayPalette 黑白灰配色是否生效（对应 [PreferKey.enableMangaGray]）
 */
data class B3EInkState(
    val animDisabled: Boolean,
    val particlesDisabled: Boolean,
    val threeDDisabled: Boolean,
    val grayPalette: Boolean,
) {

    /** 已生效的降级项；顺序与规格切片-05:39 一致。 */
    private val activeEntries: List<Pair<String, Boolean>> = listOf(
        "关动画" to animDisabled,
        "关粒子" to particlesDisabled,
        "关 3D" to threeDDisabled,
        "黑白灰配色" to grayPalette,
    )

    /** 已生效降级项数量。 */
    val degradedCount: Int get() = activeEntries.count { it.second }

    /** 是否处于墨水屏（静态降级）模式：至少一项降级生效即为 true。 */
    val isEInkMode: Boolean get() = degradedCount > 0

    /**
     * 当前降级项摘要：全关显「标准模式」；有生效项时罗列已生效项，
     * 顺序与规格切片-05:39 一致，供设置行 / 状态栏直接展示。
     */
    val summary: String
        get() {
            val active = activeEntries.filter { it.second }.map { it.first }
            return if (active.isEmpty()) "标准模式" else "已降级 · ${active.joinToString(" · ")}"
        }
}
