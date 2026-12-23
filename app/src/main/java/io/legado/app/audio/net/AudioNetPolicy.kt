package io.legado.app.audio.net

/**
 * 弱网自适应分档（AUDIO-NET-01，纯 JVM 参数表 + 调度裁决）。
 *
 * 〔规格口径〕听书 / 下载按网络档自适应：2G / 3G / 4G / WiFi 缓冲、延迟、码率、重试各档
 * 不同且可测；断网不崩溃；网络档未知按最保守参数。归单一调度器取参，本内核不持网络句柄。
 *
 * 〔分档〕[NetTier] 五档：WiFi / 4G / 3G / 2G / 未知；未知档复用 2G 最保守参数。
 * 档位由调用面传入网络类型（WiFi 布尔 + 蜂窝代际），内核不探测系统连接。
 */
enum class NetTier { WIFI, FOUR_G, THREE_G, TWO_G, UNKNOWN }

/** 蜂窝代际粗分类。 */
enum class CellularClass { FOUR_G, THREE_G, TWO_G, UNKNOWN }

/** 单档调度参数。 */
data class NetTierParams(
    val bufferMs: Int,
    val latencyMs: Int,
    val maxBitrateKbps: Int,
    val retries: Int,
    val label: String,
)

object AudioNetPolicy {

    /** 网络传输类型常量（与 android.net.NetworkInfo / Transport 同族口径）。 */
    const val TRANSPORT_WIFI: Int = 1
    const val TRANSPORT_CELLULAR: Int = 0

    /**
     * 按 WiFi 布尔 + 蜂窝代际裁决档位。
     * @param isWifi 当前链路是否 WiFi。
     * @param cellular 蜂窝代际；WiFi 时忽略。
     */
    fun tierOf(isWifi: Boolean, cellular: CellularClass): NetTier = when {
        isWifi -> NetTier.WIFI
        cellular == CellularClass.FOUR_G -> NetTier.FOUR_G
        cellular == CellularClass.THREE_G -> NetTier.THREE_G
        cellular == CellularClass.TWO_G -> NetTier.TWO_G
        else -> NetTier.UNKNOWN
    }

    /** 按粗传输类型裁决：WiFi 传输直接归 WiFi；蜂窝未知代际落 [NetTier.UNKNOWN]。 */
    fun tierOfTransport(transport: Int, isWifi: Boolean): NetTier = when {
        isWifi || transport == TRANSPORT_WIFI -> NetTier.WIFI
        else -> NetTier.UNKNOWN
    }

    /** 取档位参数；未知档复用 2G 最保守参数。 */
    fun paramsOf(tier: NetTier): NetTierParams = when (tier) {
        NetTier.WIFI -> NetTierParams(
            bufferMs = 800,
            latencyMs = 100,
            maxBitrateKbps = 192,
            retries = 2,
            label = "WiFi",
        )

        NetTier.FOUR_G -> NetTierParams(
            bufferMs = 1_200,
            latencyMs = 200,
            maxBitrateKbps = 128,
            retries = 2,
            label = "4G",
        )

        NetTier.THREE_G -> NetTierParams(
            bufferMs = 2_000,
            latencyMs = 400,
            maxBitrateKbps = 64,
            retries = 3,
            label = "3G",
        )

        NetTier.TWO_G -> NetTierParams(
            bufferMs = 3_000,
            latencyMs = 800,
            maxBitrateKbps = 32,
            retries = 4,
            label = "2G",
        )

        NetTier.UNKNOWN -> NetTierParams(
            bufferMs = 3_000,
            latencyMs = 800,
            maxBitrateKbps = 32,
            retries = 4,
            label = "未知（最保守）",
        )
    }

    /** 断网兜底：不崩，回落最保守参数。 */
    fun offlineParams(): NetTierParams = paramsOf(NetTier.UNKNOWN)
}
