# app / ui2/settingspage 类清单（机检）

类 6 个，跨文件 4 个，其中简单类名在他处另有同名 1 个。

- `SettingsMotion` object，`ui2/settingspage/skeleton/SettingsMotion.kt:15`，文件 29 行 —— 设置页动效预算：行进入场与保存按钮回弹弹簧。 纯对象不持 Composable 上下文；系统  用户降级（SkinMotion.reduce
- `SettingGroup` data class，`ui2/settingspage/state/SettingGroup.kt:7`，文件 50 行 ⚠同名2处 —— 设置分组：标题下挂一组条目，[id] 用于列表 key 与草稿定位，不参与展示。 纯 Kotlin 数据类，零 Compose 依赖，便于单
- `SettingItem` data class，`ui2/settingspage/state/SettingGroup.kt:17`，文件 50 行 —— 单条设置：[title] 主文案、[subtitle] 副文案（可为空串），[kind] 决定行内控件形态。 [id] 全局唯一，草稿改动、
- `SettingKind` sealed interface，`ui2/settingspage/state/SettingGroup.kt:28`，文件 50 行 —— 设置条目形态四分派：开关  滑杆  选项  只读文本。 sealed 保证渲染层 `when` 穷尽，不允许出现第五个隐式分支。
- `SettingsDraft` class，`ui2/settingspage/state/SettingsDraft.kt:14`，文件 103 行 —— 设置草稿：在只读 [origin] 之上维护一份可撤销的本地改动副本。 语义边界： - 所有变更先落草稿，不回写原始分组；保存动作由上层显式
- `SettingsUiState` sealed interface，`ui2/settingspage/state/SettingsUiState.kt:7`，文件 37 行 —— 设置页四态契约。纯 Kotlin sealed interface，渲染层按穷尽 `when` 分派， 不允许出现第五个隐式分支；每态都有人
