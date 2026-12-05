package io.legado.app.core.port

/**
 * 书架条目变更端口（FU-210：删除必须可撤销——软删 + 撤销窗口）。
 *
 * 为什么需要它：书架删除若直写 DAO 物理删，误删在短窗口内无法撤回；功能器官若直绑
 * 数据库，纯 JVM 单测就要落库才能跑。本端口把删除拆成「软删登记 → 窗口内撤销 /
 * 窗口外提交」三段，生产实现桥到仓内既有书架持久化件，测试实现落内存表。
 *
 * 撤销窗口：[ShelfMutatePolicy.UNDO_WINDOW_MS] 写死 5 000 毫秒（5 秒）；软删落账后
 * 超过该窗口的票据不再接受撤销，需走 [commitDelete] 收口。
 *
 * 单位与参数顺序：
 *  - [softDelete] 入参固定为 `bookId`；
 *  - [DeletionTicket.deletedAtMs] / [DeletionTicket.undoDeadlineMs] 为 epoch 毫秒；
 *  - 票据标识 [DeletionTicket.ticketId] 由实现发号，调用方只透传不臆造。
 *
 * 失败口径：撤销超时 / 票据不存在返回 `false`，不抛异常；读取不到条目返回
 * [DeleteState.ACTIVE] 兜底。零平台包依赖（不引用 android / androidx / ui 包）。
 */
interface ShelfMutatePort {

    /** 软删登记：条目移入可撤销态，返回带撤销截止时刻的票据；同书重复软删按最新票据。 */
    fun softDelete(bookId: String): DeletionTicket

    /** 窗口内撤销：凭票据标识恢复为活跃态；超时 / 票据无效返回 `false`，不外抛。 */
    fun undoDelete(ticketId: String): Boolean

    /** 窗口外物理提交：丢弃撤销余地；实现内收敛失败，不向调用方抛异常。 */
    fun commitDelete(bookId: String)

    /** 读取某条目当前删除态；无记录返回 [DeleteState.ACTIVE] 兜底。 */
    fun stateOf(bookId: String): DeleteState
}

/** 撤销窗口常量：5 000 毫秒 = 5 秒；测试断言本值，禁止实现另立窗口。 */
object ShelfMutatePolicy {
    const val UNDO_WINDOW_MS: Long = 5_000L
}

/** 条目删除态封闭集合：活跃 / 软删待撤 / 已提交物理删。 */
enum class DeleteState { ACTIVE, SOFT_DELETED, COMMITTED }

/**
 * 一条软删票据（纯数据，不携平台句柄）。
 *
 * @property ticketId 票据标识，实现发号；撤销时原样透传。
 * @property bookId 被软删条目唯一标识，与软删入参同值。
 * @property deletedAtMs 软删落账时刻 epoch 毫秒（非秒）。
 * @property undoDeadlineMs 撤销截止时刻 epoch 毫秒；= [deletedAtMs] + [ShelfMutatePolicy.UNDO_WINDOW_MS]。
 */
data class DeletionTicket(
    val ticketId: String,
    val bookId: String,
    val deletedAtMs: Long,
    val undoDeadlineMs: Long,
)
