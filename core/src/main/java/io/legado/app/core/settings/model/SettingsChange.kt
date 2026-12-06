package io.legado.app.core.settings.model

/**
 * 单次偏好变更记录（不可变纯数据）。
 *
 * @param key 发生变更的偏好键。
 * @param oldValue 变更前原值；键首次出现时为空串。
 * @param newValue 变更后新值。
 * @param atMs 变更时刻毫秒戳；本层不读系统时钟，时间由调用方注入，便于单测复放与回放。
 */
data class SettingsChange(
    val key: String,
    val oldValue: String,
    val newValue: String,
    val atMs: Long,
)
