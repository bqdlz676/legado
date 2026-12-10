package io.legado.app.assembly

/**
 * 真实数据 → host 入参的构造规则（纯函数，无 Android 依赖）。
 *
 * 为什么单独一层：四个调用点（书架、阅读、搜索、笔记）分属四条线，
 * 若各自随手拼 Seeds，同一个域在不同入口会拿到口径不同的数，指标就失去可比性。
 * 这里把「空值怎么算、极值怎么夹、脏数据怎么挡」一次性钉死，四条线只调这里。
 */
object HostInputs {

    /** 书架：首本书名当文本样本，书数当规模；空书架给空文本与 1，避免 host 走除零分支。 */
    fun shelf(titles: List<String>): HostBus.Seeds {
        val clean = titles.map { it.trim() }.filter { it.isNotEmpty() }
        val text = clean.firstOrNull() ?: ""
        val count = clean.size
        return HostBus.Seeds(text = text, number = count.toDouble(), count = count.coerceAtLeast(1))
    }

    /** 阅读：章节序号与页序号，负数与越界一律夹到 0 起；count 用章节数表达进度规模。 */
    fun reader(chapterIndex: Int, pageIndex: Int): HostBus.Seeds {
        val chapter = chapterIndex.coerceAtLeast(0)
        val page = pageIndex.coerceAtLeast(0)
        return HostBus.Seeds(
            text = "chapter-$chapter",
            number = page.toDouble(),
            count = (chapter + 1).coerceAtLeast(1),
        )
    }

    /** 搜索：查询词原样保留（去首尾空白），命中数负数夹到 0；空查询表明是空态入口。 */
    fun search(query: String, hits: Int): HostBus.Seeds {
        val q = query.trim()
        val n = hits.coerceAtLeast(0)
        return HostBus.Seeds(text = q, number = n.toDouble(), count = n.coerceAtLeast(1))
    }

    /** 笔记/设置：正文截前 64 字当样本，长度当规模；NaN 与无穷不来自这里，整数天然安全。 */
    fun note(text: String, size: Int): HostBus.Seeds {
        val sample = text.trim().take(64)
        val n = size.coerceAtLeast(0)
        return HostBus.Seeds(text = sample, number = n.toDouble(), count = n.coerceAtLeast(1))
    }
}
