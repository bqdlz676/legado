package io.legado.app.core.index.toc.nav

/**
 * 阅读游标前后跳 / 跨卷跳纯规则内核。
 *
 * 为什么归 core/index：当前章序的上一条 / 下一条、跨卷落到相邻顶层卷，都是给定扁平条目表与
 * 当前章序后的纯位次规则，可在纯 JVM 下单测；本件不读时钟 / 网络、不持有滚动状态，不引用
 * 平台包与视觉层包。翻页动画、面板滚动归接线层，本件只出目标章序。
 *
 * 〔口径冻结〕
 * - 章序 = 扁平表 0 起始下标对应的回源键；条目表内 chapterNo 唯一（由压树层闸住）。
 * - 首条再往前、末条再往后：原地停住，返回 null，不回绕、不越界。
 * - 当前章序为 null（未定位）：next 落首条，prev 落 null；跨卷跳同理。
 * - 跨卷跳：上一跳 / 下一跳落到相邻顶层卷的卷首条；已是全书首卷 / 末卷返回 null。
 */
object TocCursor {

    /**
     * 导航用扁平条目（不可变纯数据快照）。
     *
     * @param chapterNo 章序回源键，唯一。
     * @param title 标题原文。
     * @param level 层级；0 = 顶层卷。
     * @param charCount 字数。
     * @param updatedAt 更新时间戳；由调用方传入，本件不读系统钟，离线可重放。
     */
    data class NavChapter(
        val chapterNo: Int,
        val title: String,
        val level: Int,
        val charCount: Int,
        val updatedAt: Long,
    )

    /** 下一条章序；末条或空表返回 null。 */
    fun next(items: List<NavChapter>, current: Int?): Int? {
        val index = resolveIndex(items, current) ?: return if (items.isEmpty()) null else items.first().chapterNo
        return if (index >= items.lastIndex) null else items[index + 1].chapterNo
    }

    /** 上一条章序；首条或空表返回 null。 */
    fun prev(items: List<NavChapter>, current: Int?): Int? {
        val index = resolveIndex(items, current) ?: return null
        return if (index <= 0) null else items[index - 1].chapterNo
    }

    /** 下一卷首条章序；已是末卷或空表返回 null。 */
    fun nextVolume(items: List<NavChapter>, current: Int?): Int? {
        val currentIndex = resolveIndex(items, current) ?: return items.firstOrNull()?.chapterNo
        val currentLevel = items[currentIndex].level
        for (i in currentIndex + 1..items.lastIndex) {
            if (items[i].level <= currentLevel) {
                // 回到同层 / 更外层即属另一卷；顶层卷之间 level 恒 0。
                return items[i].chapterNo
            }
        }
        return null
    }

    /** 上一卷卷首条章序；已是首卷或空表返回 null。 */
    fun prevVolume(items: List<NavChapter>, current: Int?): Int? {
        val currentIndex = resolveIndex(items, current) ?: return null
        // 先定位当前所属顶层卷首条（向前回到最近的 level=0 表头），再找上一卷的顶层卷首条；
        // 不能把当前卷自己的表头误判为上一卷。
        var header = currentIndex
        while (header >= 0 && items[header].level != 0) header--
        for (i in header - 1 downTo 0) {
            if (items[i].level == 0) {
                return items[i].chapterNo
            }
        }
        return null
    }

    /** 章序 → 表内下标；未定位返回 null；章序不在表内按越界处理返回 null（不猜最近）。 */
    private fun resolveIndex(items: List<NavChapter>, current: Int?): Int? {
        if (current == null) return null
        return items.indexOfFirst { it.chapterNo == current }.takeIf { it >= 0 }
    }
}
