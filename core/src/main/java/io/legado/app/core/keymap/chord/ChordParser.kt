package io.legado.app.core.keymap.chord

/**
 * 解析 "Ctrl+Shift+K" / "alt+1" 这类字符串为按键组合；任何畸形输入回 null，不抛异常。
 */
object ChordParser {
    private const val SEPARATOR: String = "+"

    // 入口：空白串直接判空；逐段拆分，修饰键并位，其余必须且只能解析出一枚主键
    fun parse(raw: String): KeyChord? {
        if (raw.isBlank()) return null // 空串或纯空白视为无效，避免生成无键绑定

        var modifiers = 0
        var keyCode = -1
        for (part in raw.split(SEPARATOR)) {
            val token = part.trim().lowercase()
            if (token.isEmpty()) return null // 首尾加号或连续加号产生空段，记为畸形输入
            when (token) {
                "ctrl", "control" -> modifiers = modifiers or KeyChord.CTRL
                "alt" -> modifiers = modifiers or KeyChord.ALT
                "shift" -> modifiers = modifiers or KeyChord.SHIFT
                "meta" -> modifiers = modifiers or KeyChord.META
                else -> {
                    if (keyCode != -1) return null // 出现第二枚非修饰键，按键定义冲突
                    keyCode = nameToCode(token) ?: return null // 未知修饰/未知键名回 null
                }
            }
        }
        if (keyCode == -1) return null // 只有修饰键没有主键，组合不完整
        return KeyChord(modifiers, keyCode).normalized()
    }

    // 键名到整数码：单字符取小写字母或数字 ASCII；翻页键保留固定功能码，其余未知名回 null
    private fun nameToCode(name: String): Int? {
        if (name.length == 1) {
            val ch = name[0]
            if (ch in 'a'..'z') return ch.code
            if (ch in '0'..'9') return ch.code
            return null
        }
        return when (name) {
            "pageup", "page_up", "pgup" -> 33 // PageUp 固定码，供翻页默认绑定使用
            "pagedown", "page_down", "pgdn" -> 34 // PageDown 固定码
            else -> null
        }
    }
}
