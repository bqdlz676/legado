package io.legado.app.core.text.layout.thumb

/**
 * 缩略缓存键：同页同档同尺寸同风格只算一次；风格指纹进键才能在换肤后整体失效。
 *
 * 〔为什么必须带 styleHash〕字号、配色、纸张风格变化会改变色块与条带观感；
 * 键里漏风格哈希，换肤后会命中旧风格缩略，出现旧配色贴在新书页上的错图。
 */
object CacheKey {

    private const val SEP = "|"

    /**
     * 拼稳定键：字段顺序固定，分隔符取数值与枚举名不会出现的 `|`；
     * 同参数多次调用必得同一串，参数任一不同（含风格哈希）必得不同串。
     *
     * 〔非法口径〕pageId / styleHash 空白，或 targetW / targetH 为负，判 invalid 返回 null；
     * 0 尺寸允许通过（尺寸合法性交由上层规格层判），本层只拦负参与空身份。
     */
    fun key(
        pageId: String,
        tier: ThumbTier,
        targetW: Int,
        targetH: Int,
        styleHash: String,
    ): String? {
        if (pageId.isBlank() || styleHash.isBlank()) return null
        if (targetW < 0 || targetH < 0) return null
        return "thumb$SEP$pageId$SEP${tier.name}$SEP${targetW}x$targetH$SEP$styleHash"
    }
}
