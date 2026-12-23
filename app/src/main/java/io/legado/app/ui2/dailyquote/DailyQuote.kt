package io.legado.app.ui2.dailyquote

import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import java.time.Instant
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/**
 * 每日一诗 / 一段文：数据契约与纯领域规则。
 *
 * 本文件不持有 Android Context、不持有 Compose 状态，全部规则可在纯 JVM 单测内直接调用；
 * Android 接缝（assets 读取、偏好持久化）归 [DailyQuoteRepository]。
 */
data class DailyQuote(
    /** `MM-dd`，与清单条目一一对应；缺条日由 [pickQuote] 按序号回退。 */
    val day: String,
    /** 诗句 / 文句正文，通知栏与 Sheet 竖排展示。 */
    val text: String,
    /** 出处，如《诗经·周南·关雎》；Sheet 横排石青色 12sp。 */
    val source: String,
    /** 作者，佚名留空；与出处分行展示。 */
    val author: String,
)

/** APK 内清单相对路径，与 [DailyQuoteRepository] 读取口径一致。 */
const val DAILY_QUOTE_ASSET = "daily/daily_quotes.json"

private val gson by lazy { Gson() }

/**
 * 解析清单 JSON。
 *
 * 兜底口径：入参为空 / 空白、JSON 损坏、根节点非数组、成员正文为空，一律返空表，
 * 不抛异常穿透到 UI 或 Worker；正文空白的成员剔除，避免通知栏落到空白句。
 */
fun parseDailyQuotes(json: String?): List<DailyQuote> {
    if (json.isNullOrBlank()) return emptyList()
    val type = object : TypeToken<List<DailyQuote>>() {}.type
    return runCatching { gson.fromJson<List<DailyQuote>>(json, type) }
        .getOrNull()
        .orEmpty()
        .filter { !it.text.isBlank() }
        .map { it.copy(day = it.day.trim(), author = it.author.trim()) }
}

/**
 * 按日取句。
 *
 * 先精确匹配 `MM-dd`；当日缺条时按年内序号回退（[dayOfYear] 对条数取模），
 * 保证 365 条未凑满的阶段每天仍有句可读；清单为空返 null。
 */
fun pickQuote(quotes: List<DailyQuote>, day: String, dayOfYear: Int): DailyQuote? {
    if (quotes.isEmpty()) return null
    quotes.firstOrNull { it.day == day }?.let { return it }
    val size = quotes.size
    val index = ((dayOfYear - 1) % size + size) % size
    return quotes[index]
}

/**
 * 计算下一次定时触发时刻：目标每天 [hour]:[minute]。
 *
 * 若当前时刻已过今日目标点，落到明日同一时刻；恰好相等时按已过处理，顺延一天，
 * 避免边界时刻反复触发。
 */
fun nextTriggerAt(now: Instant, zone: ZoneId, hour: Int, minute: Int): Instant {
    val nowZoned = now.atZone(zone)
    var candidate = nowZoned.toLocalDate().atTime(hour, minute).atZone(zone)
    if (!candidate.isAfter(nowZoned)) {
        candidate = candidate.plusDays(1)
    }
    return candidate.toInstant()
}

/** 初始延迟毫秒数：到下一次目标点的间隔，负值兜底归零。 */
fun initialDelayMillis(now: Instant, zone: ZoneId, hour: Int, minute: Int): Long {
    val delay = ChronoUnit.MILLIS.between(now, nextTriggerAt(now, zone, hour, minute))
    return delay.coerceAtLeast(0L)
}

/**
 * 收藏集合纯编解码：落 SharedPreferences 的字符串形态，JVM 可测。
 * 逗号分隔；空白条目不入库；解码容错空串 / 空白 / 零散逗号。
 */
fun encodeFavoriteDays(days: Set<String>): String =
    days.filter { it.isNotBlank() }.joinToString(",")

/** 解码收藏日集合；入参为空 / 空白返空集，损坏形态不抛。 */
fun decodeFavoriteDays(raw: String?): Set<String> {
    if (raw.isNullOrBlank()) return emptySet()
    return raw.split(",").map { it.trim() }.filter { it.isNotBlank() }.toSet()
}

/** 切换某一日的收藏态，返回新集合；纯函数，不写偏好。 */
fun toggleFavoriteDay(days: Set<String>, day: String): Set<String> {
    val next = days.toMutableSet()
    if (!next.add(day)) next.remove(day)
    return next
}
