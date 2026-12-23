# core / settings/sync 类清单（机检）

类 5 个，跨文件 4 个，其中简单类名在他处另有同名 0 个。

- `ConflictStrategy` enum class，`core/settings/sync/ConflictResolver.kt:6`，文件 70 行 —— 冲突策略：时间较新者胜  本机必胜  逐键合并。
- `ConflictResolver` object，`core/settings/sync/ConflictResolver.kt:18`，文件 70 行 —— 本地信封与远端信封的冲突裁决器（纯 JVM 纯函数）。 为什么时间戳与版本号都要参与比较：不同设备时钟可能回拨、漂移或被手工改过，单凭 up
- `SyncEnvelope` data class，`core/settings/sync/SyncEnvelope.kt:11`，文件 17 行 —— 一次同步载荷的不可变信封：哪台设备、第几版、键值快照、最近修改时刻。 @param deviceId 设备身份标识；本层不生成、不校验身份，
- `SyncPlanner` object，`core/settings/sync/SyncPlanner.kt:9`，文件 17 行 —— 同步计划生成器：算出本机相对远端需要推送（上传）的键。 只看「本机有、且与远端不一致」的键：远端缺值算不一致；两边值相同不出现在计划里，避免
- `SyncStats` data class，`core/settings/sync/SyncStats.kt:12`，文件 42 行 —— 同步计数 monoid：pulled 拉取条数  pushed 推送条数  conflicts 冲突条数。 〔结合律〕[merge] 满足结
