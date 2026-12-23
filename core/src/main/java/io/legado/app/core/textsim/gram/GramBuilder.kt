package io.legado.app.core.textsim.gram

object GramBuilder {

    // 2166136261 超 Int 正区间，按 32 位补码写 0x811C9DC5（位模式不变，补码值 -2128831035）；Int 异或 / 乘法按 32 位回绕
    private const val FNV_OFFSET_BASIS: Int = 0x811C9DC5.toInt() // FNV-1a 32 位固定初始常量
    private const val FNV_PRIME: Int = 16777619 // FNV-1a 32 位固定乘子
    private const val DEFAULT_WINDOW: Int = 3 // window<=0 时兜底窗口，避免退化到单字符后哈希区分度不足

    // 滑动窗口切 n-gram：窗口非法兜底 3；文本短于窗口退化为单 shingle，保证短文本也有可比较指纹
    fun build(text: String, window: Int): List<Shingle> {
        val w = if (window <= 0) DEFAULT_WINDOW else window
        if (text.isEmpty()) return emptyList()
        if (text.length <= w) {
            return listOf(Shingle(fnvHash(text, 0, text.length), 0))
        }
        val result = ArrayList<Shingle>(text.length - w + 1)
        var start = 0
        while (start + w <= text.length) {
            result.add(Shingle(fnvHash(text, start, w), start))
            start++
        }
        return result
    }

    // 手写 FNV-1a：纯整数位运算与固定常量，不依赖随机数或外部哈希库，保证同输入跨进程稳定
    private fun fnvHash(text: String, start: Int, len: Int): Int {
        var hash = FNV_OFFSET_BASIS
        var i = start
        val end = start + len
        while (i < end) {
            hash = hash xor text[i].code
            hash = hash * FNV_PRIME
            i++
        }
        return hash
    }
}
