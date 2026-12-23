package io.legado.app.core.settings.model

/**
 * 偏好作用域：Local 本机私有 / Global 跨设备同步 / Device 绑定本机硬件身份。
 */
enum class SettingsScope { Local, Global, Device }

/**
 * 按键名裁决作用域；未知键归 [SettingsScope.Local]，绝不抛异常。
 *
 * 裁决顺序：`device.` 前缀归 Device；白名单内的已知键归 Global；其余一律 Local。
 * 为什么未知键不猜成 Global：本机私有偏好（滚动位置、临时开关）若被误判跨设备同步，
 * 会污染其他设备的使用状态；宁可保守留在本机，等白名单显式收录后再上同步。
 */
fun scopeOf(key: String): SettingsScope = when {
    key.startsWith("device.") -> SettingsScope.Device
    SettingsKey.isKnown(key) -> SettingsScope.Global
    else -> SettingsScope.Local
}
