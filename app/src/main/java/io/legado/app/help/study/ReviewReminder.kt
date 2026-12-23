package io.legado.app.help.study

import io.legado.app.data.appDb
import io.legado.app.utils.getPrefBoolean
import io.legado.app.utils.putPrefBoolean
import splitties.init.appCtx

/**
 * 复习提醒 · 计数与开关口径（纯 JVM；DB 读取只在调用方指定的后台线程跑，本对象不持线程）。
 *
 * 〔为什么放 help/study〕复习候选判定基于真实阅读记录（readRecord 表的阅读时长 readTime、
 * 最近阅读时间 lastRead），不新建第二张复习表；设置开关与书架微标都从这里读同一口径。
 *
 * 〔缺数据确定性表现〕
 *  - 无任何阅读记录 / 表打不开 / 查询异常 → 计数 0，不崩、不出空白；
 *  - 开关关闭时 [isEnabled] = false，书架微标整条隐藏，不再读数；
 *  - 判定只认「读过（readTime > 0）且距今超过 [REVIEW_GAP_MS] 未再读」的书卷，当天刚读的不算待复习。
 */
object ReviewReminder {

    /** 设置偏好键：复习提醒总开关；不落 PreferKey 常量表，避免动既有公开签名。 */
    const val PREF_ENABLED = "reviewReminderEnabled"

    /** 复习间隔：超过 3 天未再读即视为待复习；短于该时长视为近期读过，不打扰。 */
    private const val REVIEW_GAP_MS: Long = 3L * 24 * 60 * 60 * 1000

    /** 开关默认开：首启即按记录提示；用户可在设置页关闭。 */
    // 截图 / headless 环境无 Application 宿主，appCtx 未初始化；读取包兜底回落默认开，不让偏好缺件把整帧带崩。
    fun isEnabled(): Boolean = runCatching { appCtx.getPrefBoolean(PREF_ENABLED, true) }.getOrDefault(true)

    /** 开关回写；设置页落盘由渲染层调用，这里只提供同一口径的写入口。 */
    fun setEnabled(enabled: Boolean) {
        appCtx.putPrefBoolean(PREF_ENABLED, enabled)
    }

    /**
     * 今日待复习书卷数。
     *
     * 口径：按 (书名, 作者) 去重；readTime > 0 且 lastRead 早于 (now - 间隔)。
     * 任何异常 / 空表返 0 —— 无记录时显示 0，不崩、不空白。本方法不读开关，开关过滤由画面层做。
     */
    fun dueCount(now: Long = System.currentTimeMillis()): Int = runCatching {
        val records = appDb.readRecordDao.all
        val dueBefore = now - REVIEW_GAP_MS
        val identities = HashSet<Pair<String, String>>()
        records.forEach { record ->
            if (record.readTime <= 0L) return@forEach
            if (record.lastRead > dueBefore) return@forEach
            identities.add(Pair(record.bookName, record.author))
        }
        identities.size
    }.getOrDefault(0)
}
