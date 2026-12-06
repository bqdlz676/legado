# core / settings/store 类清单（机检）

类 5 个，跨文件 4 个，其中简单类名在他处另有同名 0 个。

- `InMemorySettingsStore` class，`core/settings/store/InMemorySettingsStore.kt:9`，文件 20 行 —— 内存实现的 [SettingsStore]：不承诺线程安全（纯 JVM 单线程接线用）。 read 返回不可变副本，外部拿到的 Map 改动
- `SettingsCodec` object，`core/settings/store/SettingsCodec.kt:13`，文件 84 行 —— 偏好 ↔ 字符串键值对编解码（纯 JVM，不依赖 JSON 库）。 为什么坏值取默认而不是抛异常：解码侧面对的是旧版备份、手工改配置、对端同
- `SettingsVersion` data class，`core/settings/store/SettingsMigrator.kt:6`，文件 56 行 —— 配置格式版本号：major 不兼容升级走迁移链，minor 兼容增补不动键名。
- `SettingsMigrator` object，`core/settings/store/SettingsMigrator.kt:24`，文件 56 行 —— 旧版偏好迁移器（纯 JVM 纯函数，不读盘不联网）。 〔旧键 → 新键 改名映射〕 | 旧键 | 新键 | 说明 | |----------
- `SettingsStore` interface，`core/settings/store/SettingsStore.kt:9`，文件 17 行 —— 偏好持久化抽象：只负责字符串键值对的读与写，不含序列化、不含同步、不含业务校验。 为什么值类型统一用 String：落库与跨设备传输的最稳形
