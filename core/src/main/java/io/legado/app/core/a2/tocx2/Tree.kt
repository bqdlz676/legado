package io.legado.app.core.a2.tocx2

/**
 * 目录原始条目：解析层给出的标题与层级深度。
 *
 * @param title 标题原文
 * @param depth 层级：0=卷，1=章；大于 [Tree.MAX_DEPTH] 视为深度超限，拍平归并
 */
data class TocEntry(
    val title: String,
    val depth: Int,
)

/**
 * 目录章节点。
 *
 * @param title 标题原文
 * @param clamped 深度超限被拍平到章级；不丢标题，只降层级
 */
data class TocChapter(
    val title: String,
    val clamped: Boolean,
)

/**
 * 目录卷节点。
 *
 * @param title 卷标题；章先于卷出现时挂入匿名卷，标题为空串
 * @param chapters 卷内章序列
 * @param emptyVolume 卷下无章；空卷保留不删除，供上层提示「此卷缺章」
 */
data class TocVolume(
    val title: String,
    val chapters: List<TocChapter>,
    val emptyVolume: Boolean,
)

/**
 * 两级目录树构建结果。
 *
 * @param volumes 卷→章两级序列
 * @param maxDepthSeen 输入里出现过的最大层级；超过 [Tree.MAX_DEPTH] 即有拍平发生
 */
data class TreeOutcome(
    val volumes: List<TocVolume>,
    val maxDepthSeen: Int,
)

/**
 * 目录树：卷→章两级归并，空卷保留，深度超限拍平。
 *
 * 为什么只做两级：阅读目录的操作口径是「选卷→选章」，更深的三级以上嵌套
 * 在手机窄屏上无法展开成可点层级；拍平不是删信息，而是把深层标题降级为
 * 当前卷下的章，标题原文仍然留在节点上。
 */
object Tree {

    /** 允许的最大层级：0 卷 + 1 章，两级。 */
    const val MAX_DEPTH: Int = 2

    /**
     * 由原始条目序列构建两级目录树。
     *
     * @param entries 按目录出现次序传入的条目
     */
    fun build(entries: List<TocEntry>): TreeOutcome {
        val volumes = mutableListOf<TocVolume>()
        var chapterBuf = mutableListOf<TocChapter>()
        var volumeTitle = ""
        var hasVolume = false
        var maxDepthSeen = 0

        fun openVolume(title: String) {
            if (hasVolume) {
                volumes.add(TocVolume(volumeTitle, chapterBuf.toList(), chapterBuf.isEmpty()))
            }
            volumeTitle = title
            chapterBuf = mutableListOf()
            hasVolume = true
        }

        for (entry in entries) {
            if (entry.depth > maxDepthSeen) maxDepthSeen = entry.depth
            when {
                entry.depth <= 0 -> openVolume(entry.title)

                else -> {
                    if (!hasVolume) openVolume("")
                    val clamped = entry.depth > 1
                    chapterBuf.add(TocChapter(entry.title, clamped = clamped))
                }
            }
        }
        if (hasVolume) {
            volumes.add(TocVolume(volumeTitle, chapterBuf.toList(), chapterBuf.isEmpty()))
        }

        return TreeOutcome(volumes = volumes, maxDepthSeen = maxDepthSeen)
    }
}
