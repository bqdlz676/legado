package io.legado.app.ui.book.read.ink

/**
 * 落文 · 自动翻页节奏口径（纯 JVM，可离线单测）。
 *
 * 对齐旧 AutoPager / AutoReadDialog（基线 a9cae579d）：
 *  - 间隔单位秒，滑杆 1..120s（dialog_auto_read.xml seek_auto_read min=1 max=120）；
 *  - 下限钳到 1s（AutoReadDialog.kt:78-80,86-92：<1 按 1）；
 *  - 翻页延时 = 间隔秒 × 1000ms（AutoPager.kt:35,71,163）；
 *  - 连续滚动形态按“屏高 / 间隔时长”匀速累积像素偏移（AutoPager.kt:137）。
 *
 * 不变式：本件不持有 Handler / Choreographer / View；节流调度与上屏由宿主保留件通道承担。
 */
object InkAutoRead {

    /** 间隔下限（秒）。 */
    const val MIN_SECONDS = 1

    /** 间隔上限（秒，对齐滑杆 max=120）。 */
    const val MAX_SECONDS = 120

    /** 钳制自动翻页间隔（秒）；非正数回落 1。 */
    fun intervalSeconds(raw: Int): Int = raw.coerceIn(MIN_SECONDS, MAX_SECONDS)

    /** 翻页延时毫秒。 */
    fun delayMillis(seconds: Int): Long = intervalSeconds(seconds) * 1000L

    /**
     * 一段流逝时间内连续滚动应推进的像素数（向下滚动为正）。
     * 对齐 AutoPager.computeOffset：`height / readTime * elapsed`，余数累积由宿主保留。
     *
     * @param heightPx 屏高 px
     * @param seconds 间隔秒（先经 [intervalSeconds] 钳制）
     * @param elapsedMillis 本帧流逝毫秒
     */
    fun scrollOffsetPx(heightPx: Float, seconds: Int, elapsedMillis: Long): Int {
        val safeHeight = heightPx.coerceAtLeast(0f)
        val readTimeMs = intervalSeconds(seconds) * 1000.0
        if (readTimeMs <= 0.0) return 0
        return (safeHeight / readTimeMs * elapsedMillis.coerceAtLeast(0L)).toInt()
    }

    /**
     * 进度条 / 滚动累积是否已满一屏（对齐 AutoPager.kt:145 `progress >= height`）。
     */
    fun filledOneScreen(progressPx: Float, heightPx: Float): Boolean =
        heightPx > 0f && progressPx >= heightPx
}
