package io.legado.app.core.keymap.chord

/**
 * 把按键组合渲染成可读字符串；通用平台出文字名，mac 平台出修饰符号，末尾始终接键名。
 */
object ChordDisplay {
    const val PLATFORM_GENERIC: Int = 0
    const val PLATFORM_MAC: Int = 1

    // 渲染：修饰键按 CTRL→ALT→SHIFT→META 固定顺序拼，保证跨平台字符串可排序、可比对
    fun render(c: KeyChord, platform: Int): String {
        val parts = mutableListOf<String>()
        if (c.modifiers and KeyChord.CTRL != 0) parts.add(modLabel(KeyChord.CTRL, platform))
        if (c.modifiers and KeyChord.ALT != 0) parts.add(modLabel(KeyChord.ALT, platform))
        if (c.modifiers and KeyChord.SHIFT != 0) parts.add(modLabel(KeyChord.SHIFT, platform))
        if (c.modifiers and KeyChord.META != 0) parts.add(modLabel(KeyChord.META, platform))
        parts.add(keyLabel(c.keyCode))
        return parts.joinToString("+")
    }

    // 修饰键标签：通用出英文单词，mac 出对应符号；平台号未知时按通用兜底
    private fun modLabel(modifier: Int, platform: Int): String = when (platform) {
        PLATFORM_MAC -> when (modifier) {
            KeyChord.CTRL -> "⌃"
            KeyChord.ALT -> "⌥"
            KeyChord.SHIFT -> "⇧"
            KeyChord.META -> "⌘"
            else -> ""
        }
        else -> when (modifier) {
            KeyChord.CTRL -> "Ctrl"
            KeyChord.ALT -> "Alt"
            KeyChord.SHIFT -> "Shift"
            KeyChord.META -> "Meta"
            else -> ""
        }
    }

    // 主键标签：字母/数字还原字符，翻页键出功能名；未知码给兜底名，避免渲染出空白
    private fun keyLabel(code: Int): String = when {
        code in 'a'.code..'z'.code -> code.toChar().toString()
        code in '0'.code..'9'.code -> code.toChar().toString()
        code == 33 -> "PageUp"
        code == 34 -> "PageDown"
        else -> "Key$code"
    }
}
