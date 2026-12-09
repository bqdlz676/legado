package io.legado.app.help.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import io.legado.app.constant.AppLog
import io.legado.app.constant.PreferKey
import io.legado.app.core.pack.PackTier
import io.legado.app.utils.getPrefBoolean
import io.legado.app.utils.getPrefLong
import io.legado.app.utils.putPrefLong
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import splitties.init.appCtx

/**
 * 数据包「按需安装」的首启后台编排器（AutoPilot）。
 *
 * 为什么单独成件：App 启动链里既有预热 / 导入逻辑都挤在 [io.legado.app.App] 的后台协程里；
 * 自动补装的「时机闸口」（开关 / 网络 / 档位 / 每日节流 / 并发去重）自成一套，收口在这里，
 * 启动入口只负责在后台协程里调一次 [schedule]，不把闸口判断散进启动链。
 *
 * 触发口径（全部满足才跑一批）：
 * 1. 设置里「自动补全数据包」开关为开（[PreferKey.autoDataPackInstall]，默认开）；
 * 2. 当前在线且连 WiFi——移动网络默认不下大包，P2/P3 本就不可自动入队，这里再把 P1 也压到 WiFi；
 * 3. 清单里存在「P1 且尚未安装」的片；P0 随包内置、P3 按需触发，都不由编排器自动入队；
 * 4. 当天还没自动跑过（每天最多一次，时间戳落盘，崩溃后重启也不打破节流）。
 *
 * 失败口径：任何网络 / 校验 / 权限 / 磁盘异常都不弹阻塞弹窗、不做即时重试；
 * 结论与原因落 [AppLog] 与 [PackRuntime.lastError]，当天不再自动跑，避免重试风暴。
 * 线程口径：[schedule] 跑在 IO 调度器，可被协程取消，不阻塞首屏主线程。
 */
object PackAutoPilot {

    /** 每日节流：距上次自动尝试不足 24 小时不再跑。 */
    private const val ONE_DAY_MILLIS: Long = 24L * 60 * 60 * 1000

    /** 上次自动尝试时间戳（epoch 毫秒）；与选择集 / 档位偏好分键，不共用。 */
    private const val PREF_LAST_RUN = "pack_auto_last_run"

    /** 进程内并发去重：一次自动批次未结束前，重复进调用直接返回；重启进程后复位是可接受边界。 */
    @Volatile
    private var running: Boolean = false

    /**
     * 启动入口调用：在后台协程里跑编排。外层即使未包 runCatching，内部也全量收口，
     * 异常不穿透到启动链；失败只落日志，不抛、不弹框。
     */
    suspend fun schedule() = withContext(Dispatchers.IO) {
        runCatching { runInternal() }.onFailure { AppLog.put("数据包自动编排异常", it) }
    }

    private suspend fun runInternal() {
        // 闸口 1：用户关掉自动补装后不再自动跑；缺省按开（与设置页默认一致），关掉即停。
        if (!appCtx.getPrefBoolean(PreferKey.autoDataPackInstall, true)) return
        // 闸口 2：进程内去重，避免启动链多次回调触发并发批次。
        if (running) return
        // 闸口 3：必须在线且连 WiFi；读不到网络能力时按离线保守口径，本轮不跑。
        if (!isOnlineOnWifi()) return

        // 闸口 4：只认 P1 未装片；清单缺失 / 畸形时 rows 为空，自然落空不开下载。
        val p1Missing = PackRuntime.rows().filter { it.tier == PackTier.P1 && !it.installed }
        if (p1Missing.isEmpty()) return

        // 闸口 5：每日节流。失败也写时间戳（见下），防止断网时反复启动反复重试。
        if (isThrottled()) return

        running = true
        try {
            // 选中未装的 P1：选择集持久化，用户事后可在数据馆撤选；已选的不重复写。
            p1Missing.filter { !it.chosen }.forEach { PackRuntime.setChosen(it.packId, true) }

            val conclusion = PackRuntime.runOnce()

            // 无论成败都记一次节流时间：成功则明天再看是否有新片，失败则当天不再自动重试。
            persistLastRun(System.currentTimeMillis())

            val error = PackRuntime.lastError
            if (error.isNullOrEmpty()) {
                AppLog.put("数据包自动补装：$conclusion")
            } else {
                AppLog.put("数据包自动补装完成但有失败：$conclusion；$error")
            }
        } catch (e: Throwable) {
            // 异常同样落节流时间，避免本次失败后当天反复进批次；原因留日志，不静默成成功。
            persistLastRun(System.currentTimeMillis())
            AppLog.put("数据包自动补装异常", e)
        } finally {
            running = false
        }
    }

    /** 距上次自动尝试是否不足一天；无记录（0）视为未节流。 */
    private fun isThrottled(): Boolean {
        val last = appCtx.getPrefLong(PREF_LAST_RUN, 0L)
        if (last <= 0L) return false
        return System.currentTimeMillis() - last < ONE_DAY_MILLIS
    }

    private fun persistLastRun(millis: Long) {
        runCatching { appCtx.putPrefLong(PREF_LAST_RUN, millis) }
    }

    /**
     * 当前是否在线且连 WiFi。
     * 读不到 ConnectivityManager / 能力信息时返 false（保守不开下载），不在蜂窝时机下放量。
     */
    private fun isOnlineOnWifi(): Boolean {
        val cm = appCtx.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val network = cm.activeNetwork ?: return false
            val caps = runCatching { cm.getNetworkCapabilities(network) }.getOrNull() ?: return false
            val online = caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
            online && caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
        } else {
            @Suppress("DEPRECATION")
            val info = cm.activeNetworkInfo
            @Suppress("DEPRECATION")
            info != null && info.isConnected && info.type == ConnectivityManager.TYPE_WIFI
        }
    }
}
