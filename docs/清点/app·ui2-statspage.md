# app / ui2/statspage 类清单（机检）

类 5 个，跨文件 4 个，其中简单类名在他处另有同名 0 个。

- `StatsMotion` object，`ui2/statspage/skeleton/StatsMotion.kt:16`，文件 42 行 —— 统计页动效预算：卡片错峰入场 + 柱子  折线生长曲线。 本对象是纯动效工厂，不读 CompositionLocal；皮肤 [io.lega
- `DayPoint` data class，`ui2/statspage/state/StatsPageData.kt:9`，文件 49 行 —— 单日阅读点。纯 Kotlin 数据类，零 Compose 依赖，可在纯 JVM 单测里计算。 @property dayIndex 相对锚点
- `StatsPageData` data class，`ui2/statspage/state/StatsPageData.kt:23`，文件 49 行 —— 统计页就绪态数据。渲染层只读本件，不回写；序列缺日由上层补齐，本件只做兜底计算。 @property totalMinutes 累计阅读分钟
- `StatsRange` enum class，`ui2/statspage/state/StatsRange.kt:6`，文件 41 行 —— 统计区间：近一周  近一月  近一年。区间边界按日序日界，左闭右开 `[0, days)`。
- `StatsUiState` sealed interface，`ui2/statspage/state/StatsUiState.kt:7`，文件 43 行 —— 阅读统计页四态契约。纯 Kotlin sealed interface，渲染层按穷尽 `when` 分派， 不允许出现第五个隐式分支；每态都
