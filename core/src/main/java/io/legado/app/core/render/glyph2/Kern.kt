package io.legado.app.core.render.glyph2

/**
 * 字距缓存：key = (字号, 前字, 后字)。
 *
 * 口径：命中返回缓存值；未命中返回 0 并记 miss。纯内核不做字体引擎侧
 * 字距查表，0 即「无附加字距」；装配端接字体后可把实测字距回填进 [put]。
 * 兜底理由：未命中若抛异常会打断整行排版；返 0 让排版继续，缺字距只影响
 * 局部疏密，不致丢字或崩页。
 *
 * @param recorder 可选画像累加器；不传只查不计数
 * @param capacity 缓存容量上限，防长文无界膨胀；超容逐出最早写入键
 */
class Kern2(
    private val recorder: GlyphStats2Recorder? = null,
    private val capacity: Int = DEFAULT_CAPACITY,
) {

    private val cache = HashMap<Triple<Int, Char, Char>, Double>()
    private val cap = if (capacity > 0) capacity else DEFAULT_CAPACITY

    /**
     * 查询相邻两字的附加字距。
     *
     * @param sizePx 字号；≤0 视为非法键，返 0 记 miss，不抛异常
     * @param prev 前一字
     * @param next 后一字
     * @return 命中返缓存字距；未命中返 0
     */
    fun kerning(sizePx: Int, prev: Char, next: Char): Double {
        if (sizePx <= 0) {
            recorder?.recordKern(hit = false)
            return 0.0
        }
        val key = Triple(sizePx, prev, next)
        cache[key]?.let {
            recorder?.recordKern(hit = true)
            return it
        }
        recorder?.recordKern(hit = false)
        return 0.0
    }

    /** 回填实测字距；容量满时逐出最早写入键，避免缓存无限增长。 */
    fun put(sizePx: Int, prev: Char, next: Char, value: Double) {
        if (sizePx <= 0) return
        val key = Triple(sizePx, prev, next)
        if (!cache.containsKey(key) && cache.size >= cap) {
            cache.remove(cache.keys.iterator().next())
        }
        cache[key] = value
    }

    /** 当前缓存条数（对账用）。 */
    fun size(): Int = cache.size

    private companion object {
        const val DEFAULT_CAPACITY = 2048
    }
}
