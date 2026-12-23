package io.legado.app.ui2.dailyquote

import io.legado.app.BuildConfig
import io.legado.app.utils.getPrefStringSet
import io.legado.app.utils.putPrefStringSet
import splitties.init.appCtx
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * 每日一句仓储：assets 清单读取、当日 / 指定日取句、收藏态持久化。
 *
 * 纯领域规则在 [parseDailyQuotes] / [pickQuote]；本类只做 Android 接缝，
 * 任何读盘 / 偏好异常都收敛为空表 / 空集，不抛穿透、不崩。
 */
object DailyQuoteRepository {

    private const val PREF_FAVORITES = "daily_quote_favorites"

    private val zone: ZoneId get() = ZoneId.systemDefault()
    private val dayFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("MM-dd")
    private val dateParser: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd")

    /** 全量清单进程内缓存；静态资产运行期不变，首读解析后复用，避免每次取句重读 assets 再解析。 */
    @Volatile
    private var cachedQuotes: List<DailyQuote>? = null

    /** 缓存对应的资产版本号；版本变更（升级 / 重装）后缓存作废重读。 */
    @Volatile
    private var cachedVersion: Int = -1

    /** 全量清单；读不到 / 解析失败返空表。 */
    fun loadQuotes(): List<DailyQuote> {
        val version = BuildConfig.VERSION_CODE
        cachedQuotes?.let { cached ->
            if (cachedVersion == version) return cached
        }
        val parsed = runCatching {
            appCtx.assets.open(DAILY_QUOTE_ASSET).bufferedReader().use {
                parseDailyQuotes(it.readText())
            }
        }.getOrElse { emptyList() }
        cachedQuotes = parsed
        cachedVersion = version
        return parsed
    }

    /** 今日句；清单为空返 null，由上层落空态兜底。 */
    fun todayQuote(): DailyQuote? {
        val today = LocalDate.now(zone)
        return pickQuote(loadQuotes(), today.format(dayFormatter), today.dayOfYear)
    }

    /** 历史日历按 `MM-dd` 回查某日句；序号回退口径与当日一致。 */
    fun quoteForDay(day: String): DailyQuote? {
        val dayOfYear = runCatching {
            LocalDate.parse("2000-$day", dateParser).dayOfYear
        }.getOrDefault(1)
        return pickQuote(loadQuotes(), day, dayOfYear)
    }

    /** 全部清单（历史日历列表用）；保持清单原序。 */
    fun allQuotes(): List<DailyQuote> = loadQuotes()

    /** 已收藏日集合（`MM-dd`）。 */
    fun favoriteDays(): Set<String> =
        appCtx.getPrefStringSet(PREF_FAVORITES, mutableSetOf()).orEmpty().toSet()

    /** 切换收藏态并落偏好，返回最新集合。 */
    fun toggleFavorite(day: String): Set<String> {
        val next = toggleFavoriteDay(favoriteDays(), day)
        appCtx.putPrefStringSet(PREF_FAVORITES, next.toMutableSet())
        return next
    }
}
