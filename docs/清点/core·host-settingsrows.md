# core / host/settingsrows 类清单（机检）

类 10 个，跨文件 3 个，其中简单类名在他处另有同名 1 个。

- `RowsHostState` sealed interface，`core/host/settingsrows/SettingsRowsHost.kt:16`，文件 250 行 —— 设置行卡宿主四态：Ready  Degraded（有重复合并或空组隐藏） Empty（过滤后零可见行） Failed。 为什么不用空集合猜态
- `RowsMark` enum class，`core/host/settingsrows/SettingsRowsHost.kt:42`，文件 250 行 —— 事件处置标记：PLAIN 常规；CONSUMED 被消费；REJECTED 规则拦截；INVALID 引用不存在。 *
- `RowsResult` data class，`core/host/settingsrows/SettingsRowsHost.kt:55`，文件 250 行 —— 状态机回执：下一态 + 标记 + 是否被消费 + 可读原因；被拒时状态保持原样。 @property consumed true = 事件被
- `SettingsRowsHost` class，`core/host/settingsrows/SettingsRowsHost.kt:72`，文件 250 行 —— 设置行卡状态机（纯 JVM，无渲染、无持久化）。 迁移口径（对应派单 §2 判据）： - 重复 id 只保留首条；空分组（仅 HEADER 
- `RowKind` enum class，`core/host/settingsrows/SettingsRowsModel.kt:12`，文件 95 行 —— 行类型六种分派：开关  三态  滑杆  选项  动作  分组标题。 *
- `SettingRow` data class，`core/host/settingsrows/SettingsRowsModel.kt:32`，文件 95 行 ⚠同名2处 —— 一条设置行（状态机输入记录）。 @property id 行唯一标识；重复 id 只保留首条。 @property groupId 归属分组
- `RowsState` data class，`core/host/settingsrows/SettingsRowsModel.kt:48`，文件 95 行 —— 行卡只读快照（不可变，外部只读）。 口径：[groups] 为当前可见分组 id（按数据序）；[rows] 为当前可见行（折叠组的行 不在其
- `RowsEvent` sealed interface，`core/host/settingsrows/SettingsRowsModel.kt:56`，文件 95 行 —— 事件封闭集合：上层把用户操作翻译成这些事件，迁移规则收口在 [SettingsRowsHost]。 *
- `SettingsRowsStats` data class，`core/host/settingsrows/SettingsRowsStats.kt:12`，文件 74 行 —— 设置行卡统计只读快照（累计计数，不参与状态判定）。 口径（对齐派单 §5 统计契约，按本包取子集）： 事件总数 = Host 收到的每一条事
- `SettingsRowsStatsRecorder` class，`core/host/settingsrows/SettingsRowsStats.kt:37`，文件 74 行 —— 可变累加器：判定点就地递增，[snapshot] 复制一份对外，外部改不动内部累计。 *
