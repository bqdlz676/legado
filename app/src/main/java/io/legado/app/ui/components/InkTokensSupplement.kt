package io.legado.app.ui.components

/**
 * 派生档位增补色 · **冻结件绕行件**。
 *
 * 为什么有这个文件：`ComponentPalette.kt` 与 `ComponentTokens.kt` 都在冻结名单里，
 * 但 `patch196-skin` / `patch198-dimensions` 各自往这两个文件里加了同一组三个颜色
 * （逐字相同：`SHADOW_GOLD_HOVER` / `SHADOW_ACCENT_PRESSED` / `SKELETON_SHADE`）。
 * 两个桶各带一份 → 后推的会把先推的覆盖掉，且合并时是"同行重叠"。
 *
 * 本件把这三个值收在一个**新文件里的新 object**，两边都改成引用它，两个冻结文件即可零改动。
 *
 * 取值口径（与两桶原本写进 ComponentPalette 的值逐位一致，来源见各自 KDoc）：
 *  - `SHADOW_GOLD_HOVER_ARGB` = `0x73D4A54A`：暖金悬浮阴影 rgba(212,165,74,.45)
 *  - `SHADOW_ACCENT_PRESSED_ARGB` = `0x4DC23B2E`：朱砂按下阴影 rgba(194,59,46,.30)
 *  - `SKELETON_SHADE_ARGB` = `0x269B9687`：骨架灰 rgba(155,150,135,.15)
 *
 * 为什么这里只存 `Long` 不存 `Color`：本件要保持**纯 JVM**（可直接单测、不引 Android / Compose）。
 * 用的时候在外面包一层：`Color(InkTokensSupplement.SHADOW_GOLD_HOVER_ARGB)`。
 */
object InkTokensSupplement {

    /** 暖金悬浮阴影（ARGB，alpha 0x73 = 45%）。 */
    const val SHADOW_GOLD_HOVER_ARGB: Long = 0x73D4A54AL

    /** 朱砂按下阴影（ARGB，alpha 0x4D = 30%）。 */
    const val SHADOW_ACCENT_PRESSED_ARGB: Long = 0x4DC23B2EL

    /** 骨架灰占位块底色（ARGB，alpha 0x26 = 15%）。 */
    const val SKELETON_SHADE_ARGB: Long = 0x269B9687L

    /** 自检用清单：名字 → ARGB。供"三档增补色是否撞值 / 是否漏项"的纯 JVM 断言。 */
    val all: List<Pair<String, Long>> = listOf(
        "SHADOW_GOLD_HOVER" to SHADOW_GOLD_HOVER_ARGB,
        "SHADOW_ACCENT_PRESSED" to SHADOW_ACCENT_PRESSED_ARGB,
        "SKELETON_SHADE" to SKELETON_SHADE_ARGB,
    )

    /** ARGB 的 alpha 通道（0..255）。 */
    fun alphaOf(argb: Long): Int = ((argb ushr 24) and 0xFF).toInt()

    /** 三个值必须互不相同（同值时三态视觉不可分辨，属配置错）。 */
    fun hasNoDuplicateValues(): Boolean = all.map { it.second }.toSet().size == all.size
}
