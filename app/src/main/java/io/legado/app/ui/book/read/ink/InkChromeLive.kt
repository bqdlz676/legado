package io.legado.app.ui.book.read.ink

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.delay

/**
 * 页眉页脚「活值」源：电量 + 分钟时钟（Compose 作用域，随 Composition 挂载 / 释放）。
 *
 * 旧壳 `PageView` 用 `EventBus.BATTERY_CHANGED` + `upTime()` 定时器把 `readerInfoValues`
 * 灌满；ink 壳此前没有对应来源，`{电量}` / `{时间}` 两个占位符只能落空。本件把这两个
 * 系统值收在两个最小 Composable 里，交给 `InkChromeValues.of(nowMs, batteryPercent)`，
 * 不往控制器 / 配置对象里塞新状态（R5）。
 *
 * 本波加固口径：
 *  - 电量取不到（intent 缺值 / level < 0 / scale <= 0）返回 [BATTERY_UNAVAILABLE]（-1，
 *    不可用），不再回落假 100%；是否落空由装配层 `InkChromeValues` 决定；
 *  - 时钟首帧对齐整分钟：先等到下一个整分钟，之后每 [MINUTE_PERIOD_MS] 推一次，
 *    跨分钟误差 < 1s；
 *  - Android 13（API 33）及以上注册广播显式带 `RECEIVER_NOT_EXPORTED` 标志，
 *    低版本走旧签名；按版本分支表达，不用异常捕获兜底。
 */

/** 电量不可用哨兵：-1 表示读不到电量，装配层按落空处理。 */
internal const val BATTERY_UNAVAILABLE = -1

/** 分钟时钟周期：整分钟对齐后每 60_000ms 推一次。 */
private const val MINUTE_PERIOD_MS = 60_000L

/**
 * level / scale → 0..100 百分比（纯函数，可离线单测）。
 *
 * @return 0..100；`scale <= 0` 或 `level < 0` 时返回 [BATTERY_UNAVAILABLE]（-1，不可用）。
 */
fun batteryPercentOf(level: Int, scale: Int): Int {
    if (scale <= 0 || level < 0) return BATTERY_UNAVAILABLE
    return (level * 100 / scale).coerceIn(0, 100)
}

/**
 * 距离下一个整分钟的毫秒数（纯函数，可离线单测）。
 *
 * @return 1..60_000；`nowMs < 0` 兜底 [MINUTE_PERIOD_MS]。整分边界（余数为 0）返回 60_000。
 */
fun msUntilNextMinute(nowMs: Long): Long {
    if (nowMs < 0) return MINUTE_PERIOD_MS
    val remainder = nowMs % MINUTE_PERIOD_MS
    return if (remainder == 0L) MINUTE_PERIOD_MS else MINUTE_PERIOD_MS - remainder
}

/**
 * 监听系统电量广播并返回 0..100 百分比；不可用返回 -1。
 *
 * `ACTION_BATTERY_CHANGED` 是 sticky 广播：注册瞬间即回调一次，无需额外首读。
 * Android 13（API 33）起显式声明 `RECEIVER_NOT_EXPORTED`；低版本沿用旧签名。
 */
@Suppress("DEPRECATION")
@Composable
fun rememberBatteryPercent(): Int {
    val context = LocalContext.current
    var percent by remember { mutableStateOf(BATTERY_UNAVAILABLE) }
    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(receiverContext: Context?, intent: Intent?) {
                percent = batteryPercentOf(intent)
            }
        }
        val filter = IntentFilter(Intent.ACTION_BATTERY_CHANGED)
        if (Build.VERSION.SDK_INT >= 33) {
            context.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            context.registerReceiver(receiver, filter)
        }
        onDispose { context.unregisterReceiver(receiver) }
    }
    return percent
}

/** 对齐整分钟推进的当前时间戳（毫秒）；Composition 释放即停。 */
@Composable
fun rememberMinuteTickMs(): Long {
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(msUntilNextMinute(now))
            now = System.currentTimeMillis()
        }
    }
    return now
}

/** 电量广播 → 百分比；intent 缺值 / 字段不可用回落 [BATTERY_UNAVAILABLE]。 */
private fun batteryPercentOf(intent: Intent?): Int {
    if (intent == null) return BATTERY_UNAVAILABLE
    val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
    val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
    return batteryPercentOf(level, scale)
}
