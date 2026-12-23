package io.legado.app.ui.book.read.ink

import android.content.Context
import io.legado.app.utils.getPrefInt
import io.legado.app.utils.getPrefLong
import io.legado.app.utils.getPrefString
import io.legado.app.utils.putPrefInt
import io.legado.app.utils.putPrefLong
import io.legado.app.utils.putPrefString
import java.util.Calendar

/**
 * D20 阅读计时 + 目标（交付 6 接线）。
 *
 * 规格依据：
 *  - 前台计时、切后台暂停，按分钟累计；设置每日分钟目标 + 每周天数目标；
 *  - 自然周 周一 → 周日，归属周以 `weekStart`（本周一日期串）为锚，跨周清零重计；
 *  - 状态可持久化：计时快照与目标经偏好端口落盘，进程中断后从快照恢复。
 *
 * 边界（文件域 / F-73）：
 *  - `ReadRecord` 实体的 `week_start` 列属数据域，不在本层改动；本层以偏好键维护周快照，
 *    后续数据域接线时把 [weekStart] / 累计分钟并入 ReadRecord 链路；
 *  - 默认目标数值规格未给，未设置（0）时进度按 0 计，不自拟默认目标。
 */

/** 偏好持久化端口：纯逻辑层不直接碰 SharedPreferences，便于离线 JVM 单测灌入内存假实现。 */
interface D20PrefsPort {
    fun getInt(key: String, def: Int): Int
    fun getLong(key: String, def: Long): Long
    fun getString(key: String): String?
    fun putInt(key: String, value: Int)
    fun putLong(key: String, value: Long)
    fun putString(key: String, value: String)
}

/** 阅读目标：每日分钟数 + 每周达标天数（自然周去重计天）。 */
data class ReadingGoals(
    val dailyMinutes: Int,
    val weeklyDays: Int,
) {
    val dailySet: Boolean get() = dailyMinutes > 0
    val weeklySet: Boolean get() = weeklyDays > 0
}

/**
 * 阅读计时状态机。
 *
 * 状态流转：`start()`（前台开始 / 恢复）→ 计时中；`pause()`（切后台 / 离开阅读页）→ 暂停并入账；
 * `addInterval(ms)` 为中断补偿 / 外部喂帧入口。不足一分钟的区间不计入（按分钟计）。
 *
 * 不变式：
 *  - 所有累计值非负；负区间先夹 0，不回绕成负；
 *  - 跨日 / 跨周在每次入账前按时钟判定并清零对应桶，不依赖定时回调；
 *  - 持久化失败不抛到 UI：端口实现负责兜底，本层只做读写调用。
 */
class D20ReadingTimer(
    private val prefs: D20PrefsPort,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    @Volatile private var running: Boolean = false
    private var lastTick: Long = 0L

    // ── 持久化快照（构造时从端口恢复） ──
    private var weekStart: String? = prefs.getString(D20PrefKeys.TIMER_WEEK_START)
    private var weekMinutes: Long = prefs.getLong(D20PrefKeys.TIMER_WEEK_MINUTES, 0L).coerceAtLeast(0L)
    private var weekDays: Int = prefs.getInt(D20PrefKeys.TIMER_WEEK_DAYS, 0).coerceAtLeast(0)
    private var todayKey: String? = null
    private var todayMinutes: Long = prefs.getLong(D20PrefKeys.TIMER_TODAY_MINUTES, 0L).coerceAtLeast(0L)
    /** 本周已计入达标天数的最近一天日期串；跨日才 +1，避免同一天重复计天。 */
    private var lastReadDay: String? = prefs.getString(D20PrefKeys.TIMER_LAST_READ_DAY)

    val isRunning: Boolean get() = running

    /** 开始 / 恢复计时；先做跨日跨周清算，再记起点。 */
    fun start() {
        rolloverIfNeeded()
        running = true
        lastTick = clock()
    }

    /** 暂停计时：把起点到现在的区间入账后落盘；未在计时中为安全空操作。 */
    fun pause() {
        if (!running) return
        accrue(clock() - lastTick)
        running = false
        persist()
    }

    /**
     * 外部补偿入账（中断恢复 / 喂帧）：区间毫秒数先夹非负，按分钟累计；落盘快照。
     * 不足一分钟返回 `false`（未产生入账），不抛异常。
     */
    fun addInterval(intervalMs: Long): Boolean {
        rolloverIfNeeded()
        val before = weekMinutes
        accrue(intervalMs)
        val changed = weekMinutes != before
        if (changed) persist()
        return changed
    }

    /** 当前今日累计分钟。 */
    fun todayMinutes(): Long {
        rolloverIfNeeded()
        return todayMinutes
    }

    /** 本周累计分钟。 */
    fun weekMinutes(): Long {
        rolloverIfNeeded()
        return weekMinutes
    }

    /** 本周已达标天数（自然周去重）。 */
    fun weekDays(): Int {
        rolloverIfNeeded()
        return weekDays
    }

    /** 当前归属自然周锚点（本周一日期串，yyyy-MM-dd）；无快照时按时钟现算。 */
    fun currentWeekStart(): String {
        rolloverIfNeeded()
        return weekStart ?: weekKey(clock())
    }

    /** 读取目标；未设置项为 0。 */
    fun goals(): ReadingGoals = ReadingGoals(
        dailyMinutes = prefs.getInt(D20PrefKeys.GOAL_DAILY_MINUTES, 0).coerceAtLeast(0),
        weeklyDays = prefs.getInt(D20PrefKeys.GOAL_WEEKLY_DAYS, 0).coerceAtLeast(0),
    )

    /** 设置目标；负值夹 0，落盘。 */
    fun setGoals(dailyMinutes: Int, weeklyDays: Int) {
        prefs.putInt(D20PrefKeys.GOAL_DAILY_MINUTES, dailyMinutes.coerceAtLeast(0))
        prefs.putInt(D20PrefKeys.GOAL_WEEKLY_DAYS, weeklyDays.coerceAtLeast(0))
    }

    /** 今日目标完成度 0f..1f；未设置目标返回 0f（不除零）。 */
    fun dailyProgress(): Float {
        val goal = goals().dailyMinutes
        if (goal <= 0) return 0f
        return (todayMinutes().toFloat() / goal).coerceIn(0f, 1f)
    }

    /** 本周目标完成度 0f..1f；未设置目标返回 0f（不除零）。 */
    fun weeklyProgress(): Float {
        val goal = goals().weeklyDays
        if (goal <= 0) return 0f
        return (weekDays().toFloat() / goal).coerceIn(0f, 1f)
    }

    // ── 内部逻辑 ──

    private fun accrue(intervalMs: Long) {
        val minutes = intervalMs.coerceAtLeast(0L) / 60_000L
        if (minutes <= 0L) return
        weekMinutes += minutes
        todayMinutes += minutes
        val day = todayKey(clock())
        if (lastReadDay != day) {
            weekDays += 1
            lastReadDay = day
        }
    }

    /** 跨日 / 跨周清算：周锚点变了清周桶，日期变了清今日桶；不抛异常。 */
    private fun rolloverIfNeeded() {
        val now = clock()
        val wk = weekKey(now)
        if (weekStart != wk) {
            weekStart = wk
            weekMinutes = 0L
            weekDays = 0
            lastReadDay = null
        }
        val tk = todayKey(now)
        if (todayKey != tk) {
            todayKey = tk
            todayMinutes = 0L
        }
    }

    private fun persist() {
        rolloverIfNeeded()
        prefs.putString(D20PrefKeys.TIMER_WEEK_START, weekStart ?: weekKey(clock()))
        prefs.putLong(D20PrefKeys.TIMER_WEEK_MINUTES, weekMinutes)
        prefs.putInt(D20PrefKeys.TIMER_WEEK_DAYS, weekDays)
        prefs.putLong(D20PrefKeys.TIMER_TODAY_MINUTES, todayMinutes)
        prefs.putString(D20PrefKeys.TIMER_LAST_READ_DAY, lastReadDay.orEmpty())
    }

    /** 自然周锚点：本周一 00:00 对应的日期串（yyyy-MM-dd）。 */
    internal fun weekKey(ts: Long): String {
        val cal = Calendar.getInstance()
        cal.timeInMillis = ts
        // Java Calendar：周日=1 … 周六=7；距周一的天数 = (dow + 5) % 7。
        val mondayOffset = (cal.get(Calendar.DAY_OF_WEEK) + 5) % 7
        cal.add(Calendar.DAY_OF_MONTH, -mondayOffset)
        return dateKey(cal)
    }

    /** 今日日期串（yyyy-MM-dd）。 */
    internal fun todayKey(ts: Long): String {
        val cal = Calendar.getInstance()
        cal.timeInMillis = ts
        return dateKey(cal)
    }

    private fun dateKey(cal: Calendar): String {
        val y = cal.get(Calendar.YEAR)
        val m = cal.get(Calendar.MONTH) + 1
        val d = cal.get(Calendar.DAY_OF_MONTH)
        return "%04d-%02d-%02d".format(y, m, d)
    }
}

/**
 * 偏好端口的 Android 默认实现：委托既有 Context 偏好扩展，不新增依赖。
 * 壳层在宿主 Context 上构造后灌入 [D20ReadingTimer]；本类不长期持有 Context。
 */
class D20PrefsStore(context: Context) : D20PrefsPort {
    private val appContext: Context = context.applicationContext

    override fun getInt(key: String, def: Int): Int = appContext.getPrefInt(key, def)
    override fun getLong(key: String, def: Long): Long = appContext.getPrefLong(key, def)
    override fun getString(key: String): String? = appContext.getPrefString(key)
    override fun putInt(key: String, value: Int) = appContext.putPrefInt(key, value)
    override fun putLong(key: String, value: Long) = appContext.putPrefLong(key, value)
    override fun putString(key: String, value: String) = appContext.putPrefString(key, value)
}
