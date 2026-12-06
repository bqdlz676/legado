# core / host/gazettebanner 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `GazetteBannerHost` class，`core/host/gazettebanner/GazetteBannerHost.kt:23`，文件 173 行 —— 邸报横标状态机迁移器（纯 JVM，可单测）。 迁移要点（对应派单判据）： - ① number < 1 回落 1 计 invalid。 - 
- `GazetteIssue` data class，`core/host/gazettebanner/GazetteBannerModel.kt:17`，文件 63 行 —— 一期邸报（不可变，外部只读）。 @property number 期号；<1 回落 1（判据①）。 @property seal 印鉴落款；
- `GazetteState` data class，`core/host/gazettebanner/GazetteBannerModel.kt:29`，文件 63 行 —— 横标状态快照（不可变，外部只读）。 @property issue 当前期号；未载入为 null（判据⑤）。 @property marqu
- `GazetteBannerEvent` sealed interface，`core/host/gazettebanner/GazetteBannerModel.kt:35`，文件 63 行 —— 事件封闭集合：横幅侧发动作，归一与回绕规则收口在 [GazetteBannerHost]。 *
- `GazetteBannerMark` enum class，`core/host/gazettebanner/GazetteBannerModel.kt:47`，文件 63 行 —— 本包内收口标记：常规接受  期号非法  标题截断  印鉴兜底  非有限拒入  无期号空转。 *
- `GazetteBannerStage` enum class，`core/host/gazettebanner/GazetteBannerModel.kt:57`，文件 63 行 —— 宿主四态：Ready  Degraded（有 invalid  truncated  filled） Empty（无期号） Failed。 
- `GazetteBannerStats` data class，`core/host/gazettebanner/GazetteBannerStats.kt:11`，文件 37 行 —— 邸报横标统计只读快照（累计计数，不参与状态判定）。 口径（对齐三包统计契约，按本包取子集）： 事件总数 = Host 收到的每一条事件；拒数
