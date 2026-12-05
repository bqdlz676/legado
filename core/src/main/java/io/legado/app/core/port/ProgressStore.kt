package io.legado.app.core.port

/**
 * 阅读进度保存端口（FU-211：按书持久化阅读位置）。
 *
 * 为什么需要它：阅读页需要在翻章、退出、重进时恢复「读到哪」；功能器官若直写数据库或
 * 私有目录，纯 JVM 单测就要落盘才能跑。本端口把进度的保存与读取抽象出去：生产实现桥到
 * 仓内既有持久化件，测试实现落内存表。
 *
 * 写入幂等：对同一 [bookId] 重复写入完全相同的 `(offset, chapterIndex)`，实现不得产生
 * 重复记录，也不得刷新 [SavedProgress.savedAtMs]；只有取值真正变化时才覆盖旧记录。
 *
 * 单位与参数顺序：
 *  - [save] 入参顺序固定为 `bookId, offset, chapterIndex`；
 *  - `offset` 是章节内**字符偏移**（字符序号），不是页码、不是百分比；
 *  - [SavedProgress.savedAtMs] 是 epoch **毫秒**时间戳，不是秒。
 *
 * 失败口径：保存失败在实现内收敛，不向调用方抛异常；读取不到进度返回 `null`。零平台包
 * 依赖（不引用 android / androidx / ui 包）。
 */
interface ProgressStore {

    /** 保存某书的阅读位置；同值重复写入幂等，不落重复记录、不刷新时间戳。 */
    fun save(bookId: String, offset: Long, chapterIndex: Int)

    /** 读取某书最近一次保存的进度；无记录返回 `null`，不抛异常。 */
    fun load(bookId: String): SavedProgress?
}

/**
 * 一条已落盘的阅读进度记录。
 *
 * @property bookId 书籍唯一标识，与保存入参同值。
 * @property offset 章节内字符偏移（非页码、非百分比）。
 * @property chapterIndex 章节序号（从 0 起的下标）。
 * @property savedAtMs 本次落盘的 epoch 毫秒时间戳（非秒）。
 */
data class SavedProgress(
    val bookId: String,
    val offset: Long,
    val chapterIndex: Int,
    val savedAtMs: Long,
)
