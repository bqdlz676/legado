package io.legado.app.core.host.layout2

/**
 * 单次测量回执：缓存命中与否、测得高度、是否脏输入。
 *
 * @param height 测得高度；负宽判 invalid 时为 0，不回填缓存
 * @param hit 是否命中既有缓存
 * @param invalid 脏输入标记：宽为负，不入缓存、不触发计算块
 */
data class Measure2Result(
    val height: Int,
    val hit: Boolean,
    val invalid: Boolean,
)

/**
 * 宽→高测量缓存：同宽重复测量直接返缓存高并标 hit；负宽判 invalid 不入缓存。
 *
 * 口径与兜底：
 * - 缓存上限 ≤0 退化为不缓存：每次现算但不报错（容量脏配置不崩链路）。
 * - 命中不重复调用计算块；未命中才执行 [compute] 并回填。
 * - 负宽不入缓存、不进计算块，避免脏宽把脏高钉进映射表。
 */
class Measure(private val maxEntries: Int = DEFAULT_MAX) {

    private val cache = LinkedHashMap<Int, Int>(16, 0.75f, true)

    /** 缓存上限是否失效：≤0 不持缓存。 */
    val invalid: Boolean = maxEntries <= 0

    /**
     * 按宽测量高度。
     *
     * @param width 内容宽；负宽判 invalid
     * @param compute 未命中时现算高度的闭包；命中与脏输入均不调用
     */
    fun measure(width: Int, compute: (Int) -> Int): Measure2Result {
        if (width < 0) {
            return Measure2Result(height = 0, hit = false, invalid = true)
        }
        if (!invalid) {
            cache[width]?.let {
                return Measure2Result(it, hit = true, invalid = false)
            }
        }
        val height = compute(width)
        if (!invalid) {
            cache[width] = height
            trim()
        }
        return Measure2Result(height, hit = false, invalid = false)
    }

    /** 超上限踢最久未用宽；访问序队首即 LRU 首项。 */
    private fun trim() {
        while (cache.size > maxEntries) {
            cache.remove(cache.keys.iterator().next())
        }
    }

    companion object {
        /** 默认缓存条目上限：覆盖一屏常见宽度档位即可，防键空间无限膨胀。 */
        const val DEFAULT_MAX: Int = 64
    }
}
