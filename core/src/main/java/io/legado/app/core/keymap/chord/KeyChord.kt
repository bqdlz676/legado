package io.legado.app.core.keymap.chord

/**
 * 一枚按键组合：修饰键用位掩码叠加，主键用整数码；不引用任何 UI 框架，纯 JVM 可测。
 */
data class KeyChord(
    val modifiers: Int,
    val keyCode: Int
) {
    // 修饰键位掩码：各占一位，可按位或叠加，避免枚举携带平台依赖
    companion object {
        const val CTRL: Int = 1
        const val ALT: Int = 2
        const val SHIFT: Int = 4
        const val META: Int = 8
        const val MASK_ALL: Int = CTRL or ALT or SHIFT or META
    }

    // 归一化：修饰位只保留掩码内有效位，字母主键统一折回小写，保证同一物理按键哈希与比较一致
    fun normalized(): KeyChord {
        val mask = modifiers and MASK_ALL
        val lowerCode = if (keyCode in 'A'.code..'Z'.code) {
            keyCode - 'A'.code + 'a'.code
        } else {
            keyCode
        }
        return KeyChord(mask, lowerCode)
    }
}
