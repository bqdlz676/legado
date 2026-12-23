# core / settings/model 类清单（机检）

类 3 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `AppSettings` data class，`core/settings/model/AppSettings.kt:20`，文件 78 行 —— 应用偏好的不可变纯数据快照（纯 JVM，零平台依赖：不碰 android  协程  IO  时钟  日志  随机  JSON）。 为什么允许
- `SettingsChange` data class，`core/settings/model/SettingsChange.kt:11`，文件 17 行 —— 单次偏好变更记录（不可变纯数据）。 @param key 发生变更的偏好键。 @param oldValue 变更前原值；键首次出现时为空串
- `SettingsScope` enum class，`core/settings/model/SettingsScope.kt:6`，文件 20 行 —— 偏好作用域：Local 本机私有  Global 跨设备同步  Device 绑定本机硬件身份。
