package io.legado.app.core.pack

/**
 * 网络时机快照：在线与否 + 是否 WiFi；由平台侧注入，内核不直读系统网络 API。
 *
 * 为什么单独成缝：调度策略要在纯 JVM 单测里被钉住（地铁断网 / 蜂窝 / WiFi 三态），
 * 直读 ConnectivityManager 会把平台依赖带进 core，纯度闸即破。
 */
data class NetworkState(
    /** 是否有可用网络；false 时所有档位一律推迟。 */
    val online: Boolean,
    /** 是否连 WiFi；蜂窝 / 以太网为 false。 */
    val wifi: Boolean,
)

/**
 * 电量时机快照：是否充电 + 电量百分比。
 *
 * 百分比越界由档位判定侧夹取，端口自身不校验，避免测试缝被迫复刻平台钳制逻辑。
 */
data class PowerState(
    /** 是否接充电（含无线充电）。 */
    val charging: Boolean,
    /** 电量百分比 [0,100]；越界值按边界夹取。 */
    val batteryPercent: Int,
)

/**
 * 数据包四档分层，与契约《数据包分层 60MiB》第三节 P0–P3 一一对应。
 *
 * 档位策略只回答「当前时机能不能下」，不回答「该不该下」（该不该下归 Planner 依赖 / 预算闸）：
 * - [P0] 随 APK 内置，不走下载链路，编排器不得自动入队；
 * - [P1] 首启后台静默下，不挑网络，仅防空血（电量下限兜底）；
 * - [P2] 闲时增量，仅 WiFi，且充电或电量达标；
 * - [P3] 点击 / 按需，编排器不自动入队，由用户点哪片触发哪片。
 */
enum class PackTier(
    /** 仅 WiFi 时机可下。 */
    val needsWifi: Boolean,
    /** 要求充电，不充电时须达到 [minBattery] 电量。 */
    val needsChargingOrBattery: Boolean,
    /** 不充电时的电量下限（百分比）。 */
    val minBattery: Int,
    /** 是否可被编排器自动入队；P0/P3 必须由外部显式触发。 */
    val autoEligible: Boolean,
) {
    P0(needsWifi = false, needsChargingOrBattery = false, minBattery = 0, autoEligible = false),
    P1(needsWifi = false, needsChargingOrBattery = false, minBattery = 10, autoEligible = true),
    P2(needsWifi = true, needsChargingOrBattery = true, minBattery = 50, autoEligible = true),
    P3(needsWifi = false, needsChargingOrBattery = false, minBattery = 0, autoEligible = false);

    /**
     * 当前时机是否满足本档下载条件。
     *
     * 判定次序封闭：档位不可自动入队 → 否；不在线 → 否；需 WiFi 而未连 → 否；
     * 需充电 / 高电量时，充电即放行，否则电量须 ≥ 下限。任一条不满足都落到 [eligibilityReason]。
     */
    fun eligible(network: NetworkState, power: PowerState): Boolean =
        eligibilityReason(network, power) == null

    /**
     * 不满足时给出推迟原因；满足时返回 null。
     *
     * 为什么原因文案归本件：档位策略与原因一一对应，散到 Planner 里会出现「策略改了文案漏改」
     * 的双轨；集中在此，Planner 只搬运 reason 字符串。
     */
    fun eligibilityReason(network: NetworkState, power: PowerState): String? {
        if (!autoEligible) return "档位 $name 不可自动入队，需显式触发"
        if (!network.online) return "无可用网络，推迟到联网时机"
        if (needsWifi && !network.wifi) return "仅 WiFi 时机可下，当前为蜂窝网络"
        if (needsChargingOrBattery && !power.charging) {
            val clamped = power.batteryPercent.coerceIn(0, 100)
            if (clamped < minBattery) return "电量不足：需充电或电量 ≥$minBattery%，当前 $clamped%"
        }
        return null
    }

    companion object {
        /** 清单 wire 名解析；大小写不敏感，认不出返回 null（由清单侧记畸形回落）。 */
        fun fromWire(raw: String?): PackTier? =
            entries.firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) }
    }
}
