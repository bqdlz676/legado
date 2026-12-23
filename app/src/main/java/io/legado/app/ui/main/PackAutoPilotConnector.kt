package io.legado.app.ui.main

import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import io.legado.app.constant.AppLog
import io.legado.app.constant.EventBus
import io.legado.app.help.data.DataStoreRequest
import io.legado.app.help.source.PackageBootstrap
import io.legado.app.utils.observeEvent
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 数据包巡检启动接入件（主壳侧）。
 *
 * 接线口径：
 * - 时机：主壳 [MainActivity] 首帧之后再拉起后台编排（延迟 [START_DELAY_MILLIS]），
 *   不进 onCreate 主体、不阻塞首屏；与既有书源 / 目录刷新的延迟后台口径一致。
 * - 并发去重：[io.legado.app.help.data.PackAutoPilot] 进程内 `running` 闸口 + 每日节流落盘；
 *   本接入件不另造并发锁，重复进调用由编排器内部收口。
 * - 失败重试 / 落盘缓存：失败口径归编排器——当天不再自动跑，上次运行时间戳落盘，
 *   次日同一时机再试；选择集与运行时间持久化在默认 SharedPreferences（见 PackRuntime /
 *   PackAutoPilot 各自 PREF 键）。
 * - 事件闭环：订阅 [EventBus.OPEN_DATA_STORE]，收到 [DataStoreRequest] 后拉起数据馆页；
 *   观察者随 Activity 生命周期自动注销（[observeEvent] 绑 `this` LifecycleOwner）。
 */
object PackAutoPilotConnector {

    /** 首帧之后再拉起巡检，避开冷启首屏红线；毫秒。 */
    private const val START_DELAY_MILLIS = 1500L

    /**
     * 主壳挂载：后台编排拉起 + 数据馆跳转事件订阅。
     *
     * @param activity 主壳宿主；事件观察者绑其生命周期，销毁即摘牌。
     */
    fun attach(activity: AppCompatActivity) {
        activity.lifecycleScope.launch {
            delay(START_DELAY_MILLIS)
            runCatching { PackageBootstrap.scheduleBackgroundPacks() }
                .onFailure { AppLog.put("数据包后台编排异常", it) }
        }
        activity.observeEvent<DataStoreRequest>(EventBus.OPEN_DATA_STORE) { request ->
            DataStoreActivity.start(activity, request.packId, request.reason)
        }
    }
}
