# app / ui2/backuppage 类清单（机检）

类 7 个，跨文件 6 个，其中简单类名在他处另有同名 1 个。

- `BackupMotion` object，`ui2/backuppage/skeleton/BackupMotion.kt:16`，文件 37 行 —— 备份页动效预算：进度条流动光带与完成对勾回弹。 纯对象不持 Composable 上下文；系统  用户降级（SkinMotion.reduc
- `BackupProgressModel` data class，`ui2/backuppage/state/BackupProgressModel.kt:10`，文件 28 行 —— 备份运行进度模型：阶段名、百分比、预计剩余秒数。 纯数值可单测；越界值一律夹到合法区间，不在视图层再判边界。 - [percent] 夹到 
- `BackupScopeUi` data class，`ui2/backuppage/state/BackupScopeUi.kt:10`，文件 51 行 —— 备份范围六开关：书籍条目、阅读进度、书签标注、阅读设置、书源规则、封面缓存。 纯数据类，零 Compose 依赖；开关取值由上层草稿层持有，
- `BackupUiState` sealed interface，`ui2/backuppage/state/BackupUiState.kt:10`，文件 50 行 —— 备份页四态契约。纯 Kotlin sealed interface，渲染层按穷尽 `when` 分派， 不允许出现第五个隐式分支；每态都有人
- `BackupReport` data class，`ui2/backuppage/state/BackupUiState.kt:45`，文件 50 行 ⚠同名2处 —— 备份完成摘要：件数与体积供历史列表、预览卡复用； 时间字符串由上层格式化（时区  相对时长）后填入，本件不读系统时钟。
- `RestorePreviewUi` data class，`ui2/backuppage/state/RestorePreviewUi.kt:10`，文件 29 行 —— 备份包预览信息：生成时间、条目数、体积、打包时的应用版本。 纯数据类，零 Compose 依赖；时间字符串由上层格式化后填入，本件不读时钟。
- `RowSpec` private data class，`ui2/backuppage/view/BackupScopeList.kt:60`，文件 113 行 —— 单行规格：稳定键、主副文案、当前开关态；不持 Compose 上下文。 *
