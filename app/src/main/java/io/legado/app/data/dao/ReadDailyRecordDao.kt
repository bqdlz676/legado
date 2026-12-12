package io.legado.app.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import io.legado.app.data.entities.ReadDailyRecord

/**
 * 逐日阅读时长明细 DAO。
 *
 * 累加口径：同日同书冲突时不替换整行，而是时长 / 字数 / 页数 / 段数就地累加；
 * 书名 / 作者取新段非空值回填，空白不覆盖既有非空身份串；`lastSessionEnd` 取较大值。
 * 读侧按 [dayKey] 区间扫表聚合，无需联表；身份键缺 URL 回落书名的归并规则在写入侧完成。
 */
@Dao
interface ReadDailyRecordDao {

    /** 区间扫表：含首尾两日，按日序升序；空区间返回空表。 */
    @Query("SELECT * FROM read_daily_records WHERE dayKey BETWEEN :fromDay AND :toDay ORDER BY dayKey ASC")
    fun listByRange(fromDay: String, toDay: String): List<ReadDailyRecord>

    /** 全表扫出：备份 / 导出 JSON 用；明细量受事件流保留窗口收口，不做分页。 */
    @Query("SELECT * FROM read_daily_records")
    fun all(): List<ReadDailyRecord>

    /**
     * 收口一段会话并累加进当日明细。
     *
     * 冲突处理：主键 `(dayKey, bookUrl)` 命中时走 `ON CONFLICT DO UPDATE` 累加，
     * 不做整行替换，避免后写短段冲掉先写长段；写入异常由调用方 `runCatching` 收口，不抛穿页面。
     */
    @Query(
        """
        INSERT INTO read_daily_records
            (dayKey, bookUrl, bookName, author, readTime, charsRead, pages, sessionCount, lastSessionEnd, updatedAt)
        VALUES (:dayKey, :bookUrl, :bookName, :author, :readTime, :charsRead, :pages, 1, :endedAt, :now)
        ON CONFLICT(dayKey, bookUrl) DO UPDATE SET
            readTime = readTime + :readTime,
            charsRead = charsRead + :charsRead,
            pages = pages + :pages,
            sessionCount = sessionCount + 1,
            lastSessionEnd = MAX(lastSessionEnd, :endedAt),
            bookName = CASE WHEN excluded.bookName <> '' THEN excluded.bookName ELSE bookName END,
            author = CASE WHEN excluded.author <> '' THEN excluded.author ELSE author END,
            updatedAt = :now
        """,
    )
    fun upsert(
        dayKey: String,
        bookUrl: String,
        bookName: String,
        author: String,
        readTime: Long,
        charsRead: Int,
        pages: Int,
        endedAt: Long,
        now: Long,
    )

    /**
     * 批量恢复 / 回灌落库：主键命中整行 REPLACE，不向本地既有行二次累加。
     * 为什么不用累加 upsert：备份恢复与历史重算都是「整表口径对齐」，重复恢复 / 重复回灌
     * 若走累加会翻倍；REPLACE 保证同键只留一份本轮值。
     */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun insert(vararg record: ReadDailyRecord)

    /** 按复合键 `dayKey|bookUrl` 批量删除：只清上一轮回灌行，原生（实时收口）行不动。 */
    @Query("DELETE FROM read_daily_records WHERE dayKey || '|' || bookUrl IN (:keys)")
    fun deleteKeys(keys: List<String>)

    /**
     * 回灌事务：先清上一轮回灌键，再 REPLACE 写入本轮重算行。
     * 事务收口删除与插入；中断后下一轮按 sidecar 旧键重建，残留行被覆盖，不产生双份；
     * 原生行不在旧键集内，回灌重算不触碰。
     */
    @Transaction
    fun replaceBackfill(oldKeys: List<String>, records: List<ReadDailyRecord>) {
        if (oldKeys.isNotEmpty()) deleteKeys(oldKeys)
        if (records.isNotEmpty()) insert(*records.toTypedArray())
    }
}
