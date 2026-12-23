package io.legado.app.audio.net

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import io.legado.app.utils.NetworkUtils

/**
 * 音频调度网络运行快照（PERF-SCHED-01 音频侧取参面）。
 *
 * 〔职责〕把系统连接能力读数归并成调度桥 [AudioNetScheduleBridge.resolve] 入参：
 * 在线布尔、粗传输类型、是否 WiFi、蜂窝代际粗类。调度器 / 音频请求面只读本快照，
 * 不在各自链路里另写一份 WiFi / 蜂窝分档判断。
 *
 * 〔边界〕蜂窝代际（2G/3G/4G）系统能力口径不直接暴露，本快照按 [CellularClass.UNKNOWN]
 * 交内核回落最保守档位；离线 / 读数异常同样落保守参数，不抛异常。
 */
data class AudioNetRuntimeSnapshot(
    val online: Boolean,
    val transport: Int,
    val isWifi: Boolean,
    val cellular: CellularClass,
) {

    companion object {

        /** 从系统连接能力构造快照；任一读数失败回落离线保守口径。 */
        fun from(context: Context): AudioNetRuntimeSnapshot {
            val connectivity = runCatching {
                context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            }.getOrNull()
            val caps = runCatching {
                connectivity?.activeNetwork?.let { connectivity.getNetworkCapabilities(it) }
            }.getOrNull()
            val online = NetworkUtils.isAvailable()
            val isWifi = caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
            val isCellular = caps?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) == true
            val transport = if (isWifi) AudioNetPolicy.TRANSPORT_WIFI else AudioNetPolicy.TRANSPORT_CELLULAR
            // 代际不可读：UNKNOWN 交 [AudioNetPolicy] 落 2G 保守参数，不猜 4G 放宽档位。
            val cellular = if (isCellular) CellularClass.UNKNOWN else CellularClass.UNKNOWN
            return AudioNetRuntimeSnapshot(online, transport, isWifi, cellular)
        }
    }
}
