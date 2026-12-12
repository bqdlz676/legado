package io.legado.app.data.entities

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index

/**
 * 逐日阅读时长记录（一书一日一行；明细表，跨设备可统计）。
 *
 * 口径（与事件留痕流 `ReadStatsEvent` 并列，互不覆盖）：
 * - [dayKey] 归属日本地日期 `yyyy-MM-dd`（系统默认时区，收口时刻落日）；与读侧日界锚点同口径。
 * - [bookUrl] 身份键：事件 `bookUrl` 缺回落 `bookName`；仍为空回落会话 id，保证同日同书可归并。
 * - [readTime] 当日累计净时长毫秒（同书同日多次会话累加，不替换）；
 *   [charsRead] 当日累计推进字数；[pages] 当日累计翻页 / 滚动次数；
 *   [sessionCount] 当日已收口会话段数（诊断口径，不上屏）；
 *   [lastSessionEnd] 当日最近一段收口时刻 epoch 毫秒；[updatedAt] 本行最后累加时刻。
 * - 空段（零时长零字数）不落行；挂机超阈段由内核口径在回落聚合侧剔除，本表不二次判定。
 */
@Entity(
    tableName = "read_daily_records",
    primaryKeys = ["dayKey", "bookUrl"],
    indices = [Index(
        name = "index_read_daily_records_dayKey",
        value = ["dayKey"],
    )],
)
data class ReadDailyRecord(
    val dayKey: String,
    val bookUrl: String,
    @ColumnInfo(defaultValue = "")
    val bookName: String = "",
    @ColumnInfo(defaultValue = "")
    val author: String = "",
    @ColumnInfo(defaultValue = "0")
    val readTime: Long = 0L,
    @ColumnInfo(defaultValue = "0")
    val charsRead: Int = 0,
    @ColumnInfo(defaultValue = "0")
    val pages: Int = 0,
    @ColumnInfo(defaultValue = "0")
    val sessionCount: Int = 0,
    @ColumnInfo(defaultValue = "0")
    val lastSessionEnd: Long = 0L,
    @ColumnInfo(defaultValue = "0")
    val updatedAt: Long = 0L,
)
