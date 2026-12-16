package io.legado.app.help.config

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * R14 关 3D 渲染实时态（纯 JVM，零 Android / Compose 依赖，可直接单测）。
 *
 * 背景：偏好键 [io.legado.app.constant.PreferKey.no3D] 在设置页落盘后，已组合的地球仪 /
 * 沙盘若只在组合期单次读 SharedPreferences，不会跟随刷新。本持有物把「关 3D」归拢成一条
 * 可观察状态流：落盘口（[AppConfig.no3D] setter / B3 设置桥写入口）写流，渲染侧 collect
 * 后当场降级或恢复，不依赖重组合。
 *
 * 初始值回落 false（默认出 3D）；进程冷启动时持久化值由 [AppConfig] 读取作为 collect
 * 初值回填，避免旧档持久化 true 而流默认 false 的首帧错位。
 */
object No3DRuntimeState {

    private val _no3D = MutableStateFlow(false)

    /** 关 3D 当前实时态；渲染侧订阅此流，不再组合期单次读偏好。 */
    val no3DState: StateFlow<Boolean> = _no3D.asStateFlow()

    /** 当前快照（非组合期直读取值用）。 */
    val current: Boolean get() = _no3D.value

    /**
     * 落盘口回写：同步刷新流值。StateFlow 对同值去重，重复写 true 不会产生多余变更回调。
     */
    fun setNo3D(disabled: Boolean) {
        _no3D.value = disabled
    }
}
