package io.legado.app.core.library.model

/**
 * 章节元数据快照（纯 JVM 值对象，零平台依赖）。
 *
 * 与 [BookMeta] 同口径：只做字段映射，不解析列表串、不抓取章节正文、不读磁盘。
 *
 * @param index 全书内章节序号；排序主用键，可由上游重复（重复时先出现者保留，见 [ordered]）
 * @param title 章节标题原文；全空标题是断链三判之一（见 validate 包断链检测）
 * @param url 章节正文地址；空串由校验层判定，本对象不填默认值
 * @param wordCount 本章字数；负值不归零，是否合法归校验层口径
 */
data class ChapterMeta(
    val index: Int,
    val title: String,
    val url: String,
    val wordCount: Int,
)

/**
 * 按章节序号升序整理清单；序号重复时保留先出现者，后到的同序号项丢弃。
 *
 * 确定性口径：
 * - 先按出现顺序以 [ChapterMeta.index] 去重，重复序号不覆盖先到项，避免上游目录重排造成翻页跳变；
 * - 再按序号升序输出；同序号已在去重阶段坍缩为一项，排序结果唯一。
 * - 入参列表不被就地修改，返回新列表。
 */
fun ordered(list: List<ChapterMeta>): List<ChapterMeta> {
    val firstByIndex = LinkedHashMap<Int, ChapterMeta>()
    for (chapter in list) {
        if (!firstByIndex.containsKey(chapter.index)) {
            firstByIndex[chapter.index] = chapter
        }
    }
    return firstByIndex.values.sortedBy { it.index }
}
