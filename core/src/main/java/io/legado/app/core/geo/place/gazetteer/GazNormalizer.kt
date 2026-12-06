package io.legado.app.core.geo.place.gazetteer

/**
 * 地名规范化：去首尾空白与全角空格、全角字母数字折半角、拉丁名大小写折叠、
 * 剥离尾部古今 / 沿革后缀；规范化结果为空时由上层落空名兜底分支。
 *
 * 纯度闸：纯函数，不读系统钟、不读网络、不记日志；同输入两次结果逐位一致。
 */
object GazNormalizer {

    /** 待剥离的沿革后缀（古 / 今 / 旧 / 故字样）；按长前缀优先匹配，避免短串先剥。 */
    private val SUFFIXES = listOf(
        "古名", "古称", "旧称", "原名", "旧名",
        "故址", "旧址", "今名", "今地", "旧地", "今址",
    )

    /** 全角 ASCII 可见字符区间（FF01–FF5E）折半角偏移量；全角空格 3000 单独剥除。 */
    private const val FULLWIDTH_OFFSET = 0xFEE0

    /**
     * 规范化主入口；[raw] 为 null 按空串处理（调用方不应传 null，这里兜底不崩）。
     *
     * 分支顺序：去空白 → 全角折半角 → 大小写折叠 → 循环剥后缀；后缀剥除后重新去空白，
     * 防止“长安 古称”这类中间留空被保留下来。
     */
    fun normalize(raw: String?): String {
        if (raw == null) return ""
        var s = raw.trim().trim('　')

        // 全角字母 / 数字折半角：为什么在大小写折叠之前做——全角大写先折半角再折叠，
        // 否则全角大写字母不会被 lowercase 归并到半角小写。
        s = s.map { ch ->
            if (ch.code in 0xFF01..0xFF5E) Char(ch.code - FULLWIDTH_OFFSET) else ch
        }.joinToString("")

        // 拉丁名大小写折叠；汉字与数字不受 lowercase 影响。
        s = s.lowercase()

        // 循环剥尾部后缀：一条地名可能叠两个沿革注记（如“长安古称今地”），
        // 剥到不再命中为止；守卫 length > 后缀长度，避免把整名剥成空串。
        var changed = true
        while (changed) {
            changed = false
            for (suffix in SUFFIXES) {
                if (s.length > suffix.length && s.endsWith(suffix)) {
                    s = s.removeSuffix(suffix).trim().trim('　')
                    changed = true
                }
            }
        }
        return s
    }

    /** 规范化结果是否为空：空名不进查表，直接落空名兜底。 */
    fun isBlank(normalized: String): Boolean = normalized.isBlank()
}
