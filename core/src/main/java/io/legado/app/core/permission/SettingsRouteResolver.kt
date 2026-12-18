package io.legado.app.core.permission

/**
 * 厂商归类（PRIV-PERM-01）：系统设置跳转尝试 + 失败时逐厂商手动路径。
 * 纯数据：不构造 Android Intent，跳转能力由应用层按 [SettingsRoute.available] 决定。
 */
enum class DeviceVendor {
    HUAWEI,
    XIAOMI,
    OPPO,
    VIVO,
    HONOR,
    /** 未知厂商：回落通用手动路径。 */
    OTHER,
}

/**
 * 一条系统设置引导路径。
 *
 * @param available 系统设置入口是否可尝试跳转；false 即跳转失败/设置页缺失，只给手动路径。
 * @param settingsHint 可跳转时的入口提示（纯文案）；不可跳转时为空。
 * @param manualPath 逐厂商手动路径，任何情况下都非空（kill switch：跳转失败给手动路径）。
 * @param dualSpaceReminder 应用分身/双开提醒：分身与本体两边都要授权。
 */
data class SettingsRoute(
    val vendor: DeviceVendor,
    val available: Boolean,
    val settingsHint: String,
    val manualPath: String,
    val dualSpaceReminder: String,
)

/**
 * 系统设置路径解析器（纯 JVM）：按厂商出跳转提示与手动路径；跳转失败不崩，回落手动路径。
 */
object SettingsRouteResolver {

    /** 应用分身/双开统一提醒文案。 */
    const val DUAL_SPACE_REMINDER: String =
        "若使用应用分身/双开：分身与本体两边都要分别授权，只开一边不生效。"

    /**
     * 从原始厂商串归类；空串、无法识别串回落 [DeviceVendor.OTHER]，不抛异常。
     * 兼容中文品牌名与英文标识（含子品牌 redmi/realme/oneplus/iqoo 等）。
     */
    fun fromRaw(raw: String): DeviceVendor {
        val s = raw.trim().lowercase()
        if (s.isEmpty()) return DeviceVendor.OTHER
        return when {
            s.contains("huawei") || s.contains("华为") -> DeviceVendor.HUAWEI
            s.contains("honor") || s.contains("荣耀") -> DeviceVendor.HONOR
            s.contains("xiaomi") || s.contains("redmi") || s.contains("小米") ||
                s == "mi" || s.startsWith("mi ") -> DeviceVendor.XIAOMI
            s.contains("oppo") || s.contains("oneplus") || s.contains("realme") ||
                s.contains("一加") || s.contains("真我") -> DeviceVendor.OPPO
            s.contains("vivo") || s.contains("iqoo") -> DeviceVendor.VIVO
            else -> DeviceVendor.OTHER
        }
    }

    /** 逐厂商手动路径文案；未知厂商给通用路径。 */
    fun manualPath(vendor: DeviceVendor): String = when (vendor) {
        DeviceVendor.HUAWEI -> "设置 → 应用和服务 → 应用管理 → 找到本应用 → 权限"
        DeviceVendor.HONOR -> "设置 → 应用和服务 → 应用管理 → 找到本应用 → 权限"
        DeviceVendor.XIAOMI -> "设置 → 应用设置 → 授权管理 → 应用权限管理 → 找到本应用"
        DeviceVendor.OPPO -> "设置 → 应用 → 应用管理 → 找到本应用 → 权限管理"
        DeviceVendor.VIVO -> "设置 → 应用与权限 → 权限管理 → 找到本应用"
        DeviceVendor.OTHER -> "设置 → 应用（或应用管理）→ 找到本应用 → 权限"
    }

    /**
     * 解析一条设置引导路径。
     *
     * @param vendor 归类厂商
     * @param settingsLaunchable 系统设置入口当前是否可跳转；false 表示跳转失败/设置页缺失
     * @return 路由数据；[available]=false 时 [settingsHint] 为空，[manualPath] 仍非空（kill switch）
     */
    fun resolve(vendor: DeviceVendor, settingsLaunchable: Boolean): SettingsRoute = SettingsRoute(
        vendor = vendor,
        available = settingsLaunchable,
        settingsHint = if (settingsLaunchable) "系统设置 → 应用 → 本应用 → 权限" else "",
        manualPath = manualPath(vendor),
        dualSpaceReminder = DUAL_SPACE_REMINDER,
    )

    /** 按原始厂商串解析；先归类再出路由，未知串回落通用手动路径。 */
    fun resolve(rawVendor: String, settingsLaunchable: Boolean): SettingsRoute =
        resolve(fromRaw(rawVendor), settingsLaunchable)
}
