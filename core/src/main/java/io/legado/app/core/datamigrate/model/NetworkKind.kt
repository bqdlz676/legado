package io.legado.app.core.datamigrate.model

/**
 * 迁移链路所在网络类型（纯枚举，不绑 Android ConnectivityManager）。
 *
 * 为什么枚举化：网络类型参与「是否允许自动迁移」判定，用枚举而非裸字符串，别名拼错在
 * 编译期就能暴露；UNKNOWN 留给网络状态取不到的回落口径，严禁把未知当 WiFi 放行。
 */
enum class NetworkKind {

    /** 已接入 WiFi：局域网内直传，不经过移动基站，不耗移动流量。 */
    WIFI,

    /** 热点直连：两台设备经同一热点本地链路备份，本地直传不耗移动流量。 */
    HOTSPOT,

    /** 移动网络：自动迁移会消耗移动流量，按策略拦截。 */
    CELLULAR,

    /** 网络状态未知 / 取不到：按保守口径处理，不放行自动迁移。 */
    UNKNOWN,
}
