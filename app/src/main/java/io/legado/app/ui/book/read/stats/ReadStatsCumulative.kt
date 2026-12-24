package io.legado.app.ui.book.read.stats

import io.legado.app.data.appDb

/**
 * 累计快照（书卷口径）：直读 Room 阅读记录表，不经过事件留痕聚合。
 *
 * 口径边界（与逐日图表区分，避免两个数混成一个）：
 * - 书目数 = [ReadRecordDao.allShow] 按书名 + 作者去重后的书卷条数；
 * - 总时长 = [ReadRecordDao.allTime]，即 readTime 全表求和（书卷累计快照，含历史各设备记录）；
 * - 逐日柱图 / 热力来自事件留痕窗口（近 180 天剪枝），只覆盖窗口内会话；本快照与逐日图表
 *   口径不同，不可直接相减，差异偏大属正常，页面已注明。
 * - 读库异常不落假 0：[CumulativeOutcome.Failed] 带中文原因，页面两项显「—」，不把整页打成死态。
 */
object ReadStatsCumulative {

    /** 累计快照封闭两态：成功带出书目数 / 总时长；失败带原因，不抛穿透到页面。 */
    sealed interface CumulativeOutcome {
        data class Ok(val bookCount: Int, val totalMs: Long) : CumulativeOutcome
        data class Failed(val reason: String) : CumulativeOutcome
    }

    /**
     * 读库；任一异常收口为 [CumulativeOutcome.Failed]。
     * 空库回落真实 0（0 卷 / 0 分钟），不显假 0 时长之外的占位文案。
     */
    fun load(): CumulativeOutcome = runCatching {
        val books = appDb.readRecordDao.allShow
        CumulativeOutcome.Ok(bookCount = books.size, totalMs = appDb.readRecordDao.allTime)
    }.getOrElse {
        CumulativeOutcome.Failed("累计记录读取异常：${it.javaClass.simpleName}")
    }
}
