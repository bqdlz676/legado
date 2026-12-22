package io.legado.app.audio.net

/**
 * 弱网参数调度桥（AUDIO-NET-01 并入单一调度器的音频侧落点）。
 *
 * 〔职责〕调度器 / 音频请求面统一从本桥取档：在线时按传输类型 + 蜂窝代际裁决
 * [NetTier] 并取对应参数；离线或能力读不到时回落最保守参数，不崩、不抛异常。
 *
 * 〔归并口径〕参数表内核 [AudioNetPolicy] 不探测系统连接；网络类型由调用面（调度器 /
 * 运行时快照）传入，本桥只做归并裁决，避免音频链路各写一份分档判断。性能调度器侧
 * 接入本桥即完成「单一调度器取参」收口；本类不持 Context、不读偏好，可离线单测。
 */
object AudioNetScheduleBridge {

    /**
     * 裁决本次听书 / 下载应使用的调度参数。
     *
     * @param online 当前链路是否在线；false 直接回落保守参数。
     * @param transport 粗传输类型，取 [AudioNetPolicy.TRANSPORT_WIFI] / [TRANSPORT_CELLULAR]。
     * @param isWifi 当前链路是否 WiFi；与 transport 双保险，WiFi 优先归 [NetTier.WIFI]。
     * @param cellular 蜂窝代际；WiFi 时忽略。
     */
    fun resolve(
        online: Boolean,
        transport: Int,
        isWifi: Boolean,
        cellular: CellularClass,
    ): NetTierParams {
        if (!online) return AudioNetPolicy.offlineParams()
        val tier = AudioNetPolicy.tierOfTransport(transport, isWifi).let { base ->
            if (base == NetTier.UNKNOWN) AudioNetPolicy.tierOf(isWifi = false, cellular = cellular) else base
        }
        return AudioNetPolicy.paramsOf(tier)
    }

    /** 裁决档位（供调度器记录 / 展示档位标签）；离线落 [NetTier.UNKNOWN]。 */
    fun tier(online: Boolean, transport: Int, isWifi: Boolean, cellular: CellularClass): NetTier {
        if (!online) return NetTier.UNKNOWN
        val base = AudioNetPolicy.tierOfTransport(transport, isWifi)
        return if (base == NetTier.UNKNOWN) AudioNetPolicy.tierOf(false, cellular) else base
    }
}
