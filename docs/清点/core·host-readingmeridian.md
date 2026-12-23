# core / host/readingmeridian 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ReadingmeridianHost` class，`core/host/readingmeridian/ReadingmeridianHost.kt:22`，文件 187 行 —— 阅读子午状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，小时归一与 节律档位折算收口在本类，接线侧只能发事件不能就地改状态；
- `MeridianSpec` data class，`core/host/readingmeridian/ReadingmeridianModel.kt:13`，文件 65 行 —— 子午规格（不可变，外部只读）。 @property hour 一天中的小时；越界先取模回绕到 [0, 24)，计 wrapped（判据①）。
- `MeridianState` data class，`core/host/readingmeridian/ReadingmeridianModel.kt:24`，文件 65 行 —— 子午状态快照（不可变，外部只读）。 @property spec 当前规格。 @property band 节律档位：晨  昼  夕  夜；
- `ReadingmeridianEvent` sealed interface，`core/host/readingmeridian/ReadingmeridianModel.kt:31`，文件 65 行 —— 事件封闭集合：阅读侧发动作，小时归一与档位折算规则收口在 [ReadingmeridianHost]。 *
- `ReadingmeridianMark` enum class，`core/host/readingmeridian/ReadingmeridianModel.kt:41`，文件 65 行 —— 本包内收口标记：常规接受  跨日回绕  档位回落  重复幂等  被拒。 *
- `ReadingmeridianStage` enum class，`core/host/readingmeridian/ReadingmeridianModel.kt:59`，文件 65 行 —— 宿主四态：Ready  Degraded（有 wrapped  invalid） Empty（未设小时） Failed。 *
- `ReadingmeridianStats` data class，`core/host/readingmeridian/ReadingmeridianStats.kt:12`，文件 36 行 —— 阅读子午统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapsho
