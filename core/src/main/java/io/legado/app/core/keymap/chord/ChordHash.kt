package io.legado.app.core.keymap.chord

/**
 * 按键组合的稳定位运算哈希：同输入必得同输出，不依赖随机数、系统时钟或外部字典。
 */
object ChordHash {

    // 计算：修饰位放高 32 位、主键码放低 32 位，经移位异或与乘性混合打散低位碰撞
    fun of(c: KeyChord): Long {
        val n = c.normalized()
        var h: Long = (n.modifiers.toLong() shl 32) or (n.keyCode.toLong() and 0xFFFFFFFFL)
        h = h xor (h ushr 16)
        h = h * 0x45D9F3B3D47F2735L // 固定常数，保证哈希分布稳定可复现
        h = h xor (h ushr 13)
        h = h xor (h ushr 7)
        return h
    }
}
