// 纯 JVM 查找器：不依赖 android/java.time/协程/时钟，输入输出均为纯 String 与区间
package io.legado.app.core.hitsegment.find

object HitFinder {

    // limit<=0 视为不限数量；needle 或文本为空时返回空，避免空匹配死循环与无意义切片
    fun findAll(text: String, needle: String, limit: Int): List<HitRange> {
        if (needle.isEmpty() || text.isEmpty()) return emptyList()
        val hay = text.lowercase()   // 大小写不敏感：统一小写比较，原文大小写保留在切片层
        val key = needle.lowercase()
        val n = key.length
        val result = ArrayList<HitRange>()
        var cursor = 0
        while (cursor <= hay.length - n) {
            val at = hay.indexOf(key, cursor)
            if (at < 0) break
            result.add(HitRange(at, at + n))
            if (limit > 0 && result.size >= limit) break // 达上限即停，避免继续无效扫描
            cursor = at + n                              // 非重叠：下一轮从本次命中末尾起搜
        }
        return result                                   // 游标单调前移，start 天然升序
    }
}
