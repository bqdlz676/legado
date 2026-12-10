package io.legado.app.core.srsreview.queue

/**
 * 队列兜底三态：全库无卡 / 有卡无到期 / 队列非空；三态必须都有文案，不留空白态。
 * 纯函数：入参计数由调用方统计，本函数不读库、不读时钟。
 */
object QueueFallback {

    const val NO_CARDS: String = "NO_CARDS"     // 全库无卡：引导用户添加生词
    const val DUE_EMPTY: String = "DUE_EMPTY"   // 有卡但今日无到期：展示等待下次复习
    const val ALL_DONE: String = "ALL_DONE"     // 有到期卡：队列非空，兜底态不触发，供调用方对照

    /**
     * 判定兜底态：totalCards<=0 → NO_CARDS；dueCards<=0 → DUE_EMPTY；其余 → ALL_DONE。
     * 先判空库再判无到期：避免把无卡误判成今日无事可做。
     */
    fun reason(totalCards: Int, dueCards: Int): String = when {
        totalCards <= 0 -> NO_CARDS
        dueCards <= 0 -> DUE_EMPTY
        else -> ALL_DONE
    }
}
