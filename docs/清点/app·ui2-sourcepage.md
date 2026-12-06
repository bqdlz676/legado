# app / ui2/sourcepage 类清单（机检）

类 7 个，跨文件 7 个，其中简单类名在他处另有同名 0 个。

- `SourceEmptyReason` enum class，`ui2/sourcepage/skeleton/SourceEmpty.kt:22`，文件 112 行 —— 空态成因三类：还没导入  全部停用  搜索无结果。 *
- `SourceErrorKind` enum class，`ui2/sourcepage/skeleton/SourceError.kt:22`，文件 117 行 —— 失败成因三类：规则解析失败  网络超时  权限不足。 *
- `SourceMotion` object，`ui2/sourcepage/skeleton/SourceMotion.kt:22`，文件 54 行 —— 书源页动效档：详情抽屉升起  回落 + 状态点闪动 + 开关回弹弹簧。 纯动效工厂，不读 CompositionLocal；皮肤 [io.l
- `SourceFilterMode` enum class，`ui2/sourcepage/state/SourceFilterUi.kt:7`，文件 47 行 —— 书源启用态筛选三档：仅启用  仅停用  全部。 纯枚举 + 纯函数，零 Compose 依赖；筛选与分组全程稳定排序，不改写原列表。
- `SourceHealthUi` data class，`ui2/sourcepage/state/SourceHealthUi.kt:7`，文件 31 行 —— 书源健康度快照：正常  异常  未测三计数。纯数值契约，零 Compose 依赖。 全零（尚未做过任何检查）时百分比归 0，不出 NaN、不
- `SourceItemUi` data class，`ui2/sourcepage/state/SourceItemUi.kt:14`，文件 45 行 —— 单条书源条目：标识、名称、规则地址、分组、启用态与最近检查时间戳。 纯 Kotlin 数据契约，零 Compose 依赖；相对时间文案由 [
- `SourceUiState` sealed interface，`ui2/sourcepage/state/SourceUiState.kt:8`，文件 54 行 —— 书源管理页四态契约：载入中  就绪  空  失败。 纯 Kotlin sealed interface，零 Compose 依赖，可在 JV
