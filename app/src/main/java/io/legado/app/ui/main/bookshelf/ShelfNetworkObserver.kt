package io.legado.app.ui.main.bookshelf

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Handler
import android.os.Looper
import io.legado.app.constant.AppLog
import io.legado.app.utils.NetworkUtils

/**
 * 书架网络真源观察者（U4 离线态的唯一触发口）。
 *
 * 为什么需要它：旧实现只在数据库流每次发射时读一次 [NetworkUtils.isAvailable]，
 * 用户停在书架页断网 / 恢复，书架态不会重算——离线条永远不出现，恢复后也不回内容态。
 * 本类把网络变化变成一次回调，宿主据此用 [ShelfStateDeriver] 重算同一份状态。
 *
 * 三条口径（为什么这么写）：
 *  - 回调只做「通知变化」，在线与否一律回读 [NetworkUtils.isAvailable] 单源：
 *    `onAvailable` / `onLost` 在多网卡（WLAN + 蜂窝切换）下会连续触发，按事件参数判在线会误报断网；
 *  - 回调切主线程：宿主直接改 Compose 状态，非主线程写会崩；
 *  - 注册失败不致命：部分 ROM 对 `registerDefaultNetworkCallback` 有并发上限，
 *    失败时退回一次性判定并发一次通知，书架照常可用，不把异常抛给 UI。
 */
class ShelfNetworkObserver(
    context: Context,
    private val onChanged: (Boolean) -> Unit,
) {

    // 只持 applicationContext：观察者可能活到视图销毁之后，持 Activity 会漏。
    private val appContext: Context = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private var callback: ConnectivityManager.NetworkCallback? = null

    /** 开始观察；重复调用幂等（宿主 onFragmentCreated 可能重入）。 */
    fun start() {
        if (callback != null) return
        val manager = appContext.getSystemService(Context.CONNECTIVITY_SERVICE)
                as? ConnectivityManager ?: return
        val networkCallback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) = publish()

            override fun onLost(network: Network) = publish()

            override fun onCapabilitiesChanged(
                network: Network,
                networkCapabilities: NetworkCapabilities,
            ) = publish()
        }
        val registered = runCatching {
            manager.registerDefaultNetworkCallback(networkCallback)
        }.onFailure {
            AppLog.put("书架网络观察注册失败，退回一次性判定\n${it.localizedMessage}", it)
        }.isSuccess
        if (registered) {
            callback = networkCallback
        } else {
            publish()
        }
    }

    /** 停止观察；未注册过时为空操作，可重复调用（视图销毁 / Fragment 销毁双路径都会走到）。 */
    fun stop() {
        val registered = callback ?: return
        callback = null
        val manager = appContext.getSystemService(Context.CONNECTIVITY_SERVICE)
                as? ConnectivityManager ?: return
        runCatching { manager.unregisterNetworkCallback(registered) }
            .onFailure { AppLog.put("书架网络观察注销失败\n${it.localizedMessage}", it) }
    }

    /** 主线程回读单源在线状态并通知宿主。 */
    private fun publish() {
        mainHandler.post { onChanged(NetworkUtils.isAvailable()) }
    }
}
