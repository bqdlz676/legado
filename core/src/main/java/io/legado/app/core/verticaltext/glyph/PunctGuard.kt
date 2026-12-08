package io.legado.app.core.verticaltext.glyph

/**
 * 判断标点是否可悬挂（避头尾行尾禁则：句读类允许贴边悬挂）。
 * 覆盖 。、，」） 五类；其他字符返回 false。
 */
object PunctGuard {

    fun isHanging(cp: Int): Boolean = when (cp) {
        0x3002, // 。句号
        0x3001, // 、顿号
        0xFF0C, // ，全角逗号
        0x300D, // 」右角括号
        0xFF09 -> true // ）右括号
        else -> false
    }
}
