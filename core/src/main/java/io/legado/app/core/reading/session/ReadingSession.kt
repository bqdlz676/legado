package io.legado.app.core.reading.session

import io.legado.app.core.reading.model.ReadingPosition

/**
 * 阅读会话：持有当前位置，提供翻章、定位、页内推进的纯状态机。
 *
 * 〔为什么以章为推进边界〕字号、行距、两端对齐一变，章内分页线就整体漂移；而章号与
 * 章边界不随版面重排。故页内推进先吃到本章边界（章尾 / 章首），再决定是否跨章，
 * 不把「跨章的一页」拆成两段错位状态。会话只出位置状态，不绑视图、不读时钟、不发事件。
 *
 * 〔首尾封闭〕撞到书首 / 书末后原地停住，不越界、不回绕；越界定位由 [seek] 夹取到
 * 最近合法位置。所有变更落位前先经归一化，脏章号 / 脏偏移不会把状态带飞。
 *
 * @param index 章表只读索引
 * @param start 起始位置；构造时归一化到章表
 */
class ReadingSession(
    private val index: ChapterIndex,
    start: ReadingPosition,
) {

    private var current: ReadingPosition = start.normalized(index.chapters)

    /** 当前位置快照；返回值即当前状态，外部改不动内部。 */
    fun position(): ReadingPosition = current

    /**
     * 翻到下一章首字；已是末章则原地停住（书末不越界）。
     * @return 翻章后的位置
     */
    fun nextChapter(): ReadingPosition {
        val next = index.chapterAt(current.chapterIndex + 1) ?: return current
        current = settle(next.index, 0)
        return current
    }

    /**
     * 翻到上一章末字；已是首章则原地停住（书首不越界）。
     * @return 翻章后的位置
     */
    fun prevChapter(): ReadingPosition {
        val prev = index.chapterAt(current.chapterIndex - 1) ?: return current
        current = settle(prev.index, prev.length)
        return current
    }

    /**
     * 定位到指定章号 / 偏移；越界值夹到最近合法位置。
     * @return 落位后的位置
     */
    fun seek(chapterIndex: Int, charOffset: Int): ReadingPosition {
        current = settle(chapterIndex, charOffset)
        return current
    }

    /**
     * 翻一页：页内先吃到章边界，到章尾自动进下一章，到章首自动退回上一章末。
     *
     * @param forward true 向后翻（朝书末），false 向前翻（朝书首）
     *
     * 边界规则：当前未到章尾时，向后一页吃到章尾；已在章尾则跨入下一章首字。向前对称。
     * 全书首尾再翻也原地停住，不越界、不回绕。
     */
    fun onPageTurned(forward: Boolean) {
        val ref = index.chapterAt(current.chapterIndex) ?: return
        if (forward) {
            if (current.charOffset < ref.length) {
                current = settle(current.chapterIndex, ref.length)
            } else {
                val next = index.chapterAt(ref.index + 1) ?: return
                current = settle(next.index, 0)
            }
        } else {
            if (current.charOffset > 0) {
                current = settle(current.chapterIndex, 0)
            } else {
                val prev = index.chapterAt(ref.index - 1) ?: return
                current = settle(prev.index, prev.length)
            }
        }
    }

    /** 归一化落位：章号 / 偏移夹取，percent 按全书重算。 */
    private fun settle(chapterIndex: Int, charOffset: Int): ReadingPosition =
        ReadingPosition(chapterIndex, charOffset, 0f).normalized(index.chapters)
}
