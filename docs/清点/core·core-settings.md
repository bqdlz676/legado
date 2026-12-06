# core / core/settings 类清单（机检）

类 16 个，跨文件 14 个，其中简单类名在他处另有同名 0 个。

- `SettingDependencyResolver` object，`core/settings/SettingDependencyResolver.kt:22`，文件 396 行 —— 设置项依赖联动裁决器（纯 JVM，零平台依赖）。 为什么存在：设置页里「某档位开了才允许开某项」「同组只能选一项」这类联动规则， 属于不依赖
- `SettingsMigrationArbiter` object，`core/settings/SettingsMigrationArbiter.kt:22`，文件 407 行 —— 设置「版本迁移与默认值回填裁决」纯 JVM 内核件（零平台依赖）。 为什么存在：旧版设置快照升级到目标版本后，老键名怎么映射到新键、弃用键怎
- `SettingsSearchIndex` object，`core/settings/SettingsSearchIndex.kt:25`，文件 450 行 —— 设置项搜索与结果排序索引（纯 JVM 内核，零平台依赖）。 为什么存在：设置页需要在一批设置项里按关键词「查得到、排得准、空查询有兜底」。 
- `AppSettings` data class，`core/settings/model/AppSettings.kt:20`，文件 78 行 —— 应用偏好的不可变纯数据快照（纯 JVM，零平台依赖：不碰 android  协程  IO  时钟  日志  随机  JSON）。 为什么允许
- `SettingsChange` data class，`core/settings/model/SettingsChange.kt:11`，文件 17 行 —— 单次偏好变更记录（不可变纯数据）。 @param key 发生变更的偏好键。 @param oldValue 变更前原值；键首次出现时为空串
- `SettingsScope` enum class，`core/settings/model/SettingsScope.kt:6`，文件 20 行 —— 偏好作用域：Local 本机私有  Global 跨设备同步  Device 绑定本机硬件身份。
- `InMemorySettingsStore` class，`core/settings/store/InMemorySettingsStore.kt:9`，文件 20 行 —— 内存实现的 [SettingsStore]：不承诺线程安全（纯 JVM 单线程接线用）。 read 返回不可变副本，外部拿到的 Map 改动
- `SettingsCodec` object，`core/settings/store/SettingsCodec.kt:13`，文件 84 行 —— 偏好 ↔ 字符串键值对编解码（纯 JVM，不依赖 JSON 库）。 为什么坏值取默认而不是抛异常：解码侧面对的是旧版备份、手工改配置、对端同
- `SettingsVersion` data class，`core/settings/store/SettingsMigrator.kt:6`，文件 56 行 —— 配置格式版本号：major 不兼容升级走迁移链，minor 兼容增补不动键名。
- `SettingsMigrator` object，`core/settings/store/SettingsMigrator.kt:24`，文件 56 行 —— 旧版偏好迁移器（纯 JVM 纯函数，不读盘不联网）。 〔旧键 → 新键 改名映射〕 | 旧键 | 新键 | 说明 | |----------
- `SettingsStore` interface，`core/settings/store/SettingsStore.kt:9`，文件 17 行 —— 偏好持久化抽象：只负责字符串键值对的读与写，不含序列化、不含同步、不含业务校验。 为什么值类型统一用 String：落库与跨设备传输的最稳形
- `ConflictStrategy` enum class，`core/settings/sync/ConflictResolver.kt:6`，文件 70 行 —— 冲突策略：时间较新者胜  本机必胜  逐键合并。
- `ConflictResolver` object，`core/settings/sync/ConflictResolver.kt:18`，文件 70 行 —— 本地信封与远端信封的冲突裁决器（纯 JVM 纯函数）。 为什么时间戳与版本号都要参与比较：不同设备时钟可能回拨、漂移或被手工改过，单凭 up
- `SyncEnvelope` data class，`core/settings/sync/SyncEnvelope.kt:11`，文件 17 行 —— 一次同步载荷的不可变信封：哪台设备、第几版、键值快照、最近修改时刻。 @param deviceId 设备身份标识；本层不生成、不校验身份，
- `SyncPlanner` object，`core/settings/sync/SyncPlanner.kt:9`，文件 17 行 —— 同步计划生成器：算出本机相对远端需要推送（上传）的键。 只看「本机有、且与远端不一致」的键：远端缺值算不一致；两边值相同不出现在计划里，避免
- `SyncStats` data class，`core/settings/sync/SyncStats.kt:12`，文件 42 行 —— 同步计数 monoid：pulled 拉取条数  pushed 推送条数  conflicts 冲突条数。 〔结合律〕[merge] 满足结
