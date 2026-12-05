package io.legado.app.core.host.bookloancard

/**
 * 一条借书记录（不可变值对象）。
 *
 * @param bookKey 书籍唯一键；同键多条记录由 Host 按借出时间归一
 * @param borrower 借阅人；空白由 Host 兜底为「未登记」
 * @param outMs 借出时刻（毫秒，外部参照时刻，Host 不读取系统时钟）
 * @param dueMs 应还时刻（毫秒）；早于 [outMs] 视为脏数据丢弃
 * @param returnedMs 归还时刻；null 表示仍在借
 */
data class LoanRecord(
    val bookKey: String,
    val borrower: String,
    val outMs: Long,
    val dueMs: Long,
    val returnedMs: Long?,
)

/**
 * 借书卡片只读快照：当前在册记录 + 逾期判定所用参照时刻。
 *
 * @param records 已过滤脏数据、已按 bookKey 归一、已兜底借阅人的在册记录
 * @param nowMs 当前参照时刻；逾期 = returnedMs 为空且 nowMs > dueMs
 */
data class LoanState(
    val records: List<LoanRecord>,
    val nowMs: Long,
)

/**
 * 借书卡片状态机输入事件封闭集合。
 *
 * 视觉层只把借阅行为与批量装载翻译成这些事件；归一与判定全部收口在
 * [BookLoanCardHost]，外部不得就地改快照。
 */
sealed interface BookLoanCardEvent {

    /** 批量载入借阅记录；脏数据 / 重复键 / 空白借阅人在本事件内归一。 */
    data class DataReady(
        val list: List<LoanRecord>,
    ) : BookLoanCardEvent

    /** 推进参照时刻；逾期列表按新时刻重算。 */
    data class SetNow(
        val ms: Long,
    ) : BookLoanCardEvent

    /** 标记某书已归还；不存在或已归还的 bookKey 被驳回。 */
    data class MarkReturned(
        val bookKey: String,
        val atMs: Long,
    ) : BookLoanCardEvent

    /** 复位到空快照；累计统计不清零。 */
    data object Reset : BookLoanCardEvent
}

/** 事件处置标记：OK 正常通过；REJECTED 被规则拦截；DROPPED 脏数据；OVERWRITE 同键归一；FILLED 借阅人兜底。 */
enum class BookLoanCardMark {

    OK,
    REJECTED,
    DROPPED,
    OVERWRITE,
    FILLED,
}

/** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
enum class BookLoanCardStage {

    Ready,
    Degraded,
    Empty,
    Failed,
}
