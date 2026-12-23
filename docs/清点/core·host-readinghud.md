# core / host/readinghud 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ReadingHudHost` class，`core/host/readinghud/ReadingHudHost.kt:21`，文件 203 行 —— 阅读页 HUD 状态机迁移器（纯 JVM，可单测）。 迁移要点（对应派单 §2 判据）： - 页码钳到 [1, totalPages]；to
- `HudInfo` data class，`core/host/readinghud/ReadingHudModel.kt:17`，文件 85 行 —— HUD 读数快照（不可变）。 @property page 当前页（钳到 [1, totalPages] 后的有效页）。 @property
- `HudState` data class，`core/host/readinghud/ReadingHudModel.kt:32`，文件 85 行 —— HUD 显示快照（不可变，外部只读）。 @property info 当前读数。 @property visible HUD 是否显隐；LO
- `HudEvent` sealed interface，`core/host/readinghud/ReadingHudModel.kt:39`，文件 85 行 —— HUD 链封闭事件集合：视觉侧发动作，收口规则落在 [ReadingHudHost]。 *
- `HudMark` enum class，`core/host/readinghud/ReadingHudModel.kt:69`，文件 85 行 —— 本包内收口标记。 [PLAIN] 常规更新； [CLAMPED] 页码  电量越界被钳制； [AUTO_LOW] 低电量自动切到 LOW_B
- `HudStage` enum class，`core/host/readinghud/ReadingHudModel.kt:79`，文件 85 行 —— 宿主三态：[Ready] 就绪；[Degraded] 出现过 clampedautoLowinvalid；[Empty] 无有效目录；[Fa
- `ReadingHudStats` data class，`core/host/readinghud/ReadingHudStats.kt:10`，文件 34 行 —— 阅读 HUD 统计快照（只读累计，不参与状态判定）。 口径：事件总数 = Host 收到的每一条事件；拒数 = 被规则拦下不改快照的事件（L
