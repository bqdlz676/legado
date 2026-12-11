package io.legado.app.ui.book.read.ink

/**
 * 图集跨章两段式回跳的「待命目标」纯 JVM 状态机（对账 C2 跨章回原位）。
 *
 * 两段式口径：关闭图集时决策为跨章 → 先记待命目标 `(章号, 原位字符位)`，第一段 `openChapter(章, 0)`
 * 把章切到目标章章首；章真正切到目标章后（判据只有一条：当前章号 == 待命章号，不做 sleep / 轮询等待），
 * 第二段 `openChapter(章, 原位位)` 落回原位页。章还没到时比对 → 待命目标保留不动，等下一次章稳定回源再比。
 *
 * 生命周期规则（全部可被单测机械判）：
 *  - **登记**：跨章决策后 `register`；重复登记覆盖前一条，只保留最后一次；
 *  - **命中即清**：章号 == 待命章号 → 取出目标并立即清空，第二段只跳一次；
 *  - **章不符不动**：章号 ≠ 待命章号 → 不出跳、不清待命，保留到目标章真正到达；
 *  - **主动作废**：用户自己翻页 / 进度跳转 / 再开图集前 `invalidate`，清空待命、不出跳，避免把读者送错页。
 *
 * 不变式：不引用 View / Context / ReadBook / 引擎；状态只经本件公开方法改写；不抛异常。
 */

/** 待命回跳目标：目标章序号 + 原位章内字符位。 */
data class GalleryReturnPending(
    val chapterIndex: Int,
    val chapterPos: Int,
)

class InkGalleryPendingReturn {

    /** 当前待命目标；`null` = 无待命中（未登记 / 已命中 / 已作废）。 */
    var pending: GalleryReturnPending? = null
        private set

    /** 是否有待命目标（装配层 / 测试观察用）。 */
    val hasPending: Boolean get() = pending != null

    /**
     * 登记待命目标；重复登记覆盖前一条（连续两次打开图集 / 两次回跳只保留最后一次）。
     */
    fun register(chapterIndex: Int, chapterPos: Int) {
        pending = GalleryReturnPending(chapterIndex, chapterPos)
    }

    /**
     * 章号稳定回源后比对待命目标。
     *
     * @param currentChapterIndex 当前章序号（回源唯一状态源 `ReadBook.durChapterIndex`）。
     * @return 章号命中 → 待命目标（取出即清，调用方据此发第二段 `openChapter`）；
     *         无待命 / 章号不符 → `null`（章不符时待命目标保留，不动）。
     */
    fun match(currentChapterIndex: Int): GalleryReturnPending? {
        val target = pending ?: return null
        if (target.chapterIndex != currentChapterIndex) return null
        pending = null
        return target
    }

    /**
     * 主动作废：清空待命目标，不出跳。用户自己翻页 / 进度跳转 / 再开图集前调，
     * 防止插曲状态把读者送到错页。
     */
    fun invalidate() {
        pending = null
    }
}
