# core / host/fontfallback 类清单（机检）

类 9 个，跨文件 3 个，其中简单类名在他处另有同名 2 个。

- `FontFallbackHost` class，`core/host/fontfallback/FontFallbackHost.kt:26`，文件 165 行 —— 字体缺字回退状态机迁移器（纯 JVM，可单测）。 迁移要点（对应派单判据）： - 裁决按 主字体 → fallbacks 顺序下探，第一个覆
- `FontChain` data class，`core/host/fontfallback/FontFallbackModel.kt:25`，文件 140 行 —— 一条字体回退链。 @property primary 主字体家族名。 @property fallbacks 按优先级排列的回退家族名；注册
- `Coverage` data class，`core/host/fontfallback/FontFallbackModel.kt:35`，文件 140 行 ⚠同名2处 —— 码位覆盖表：一组升序、已合并的闭区间。 @property ranges 升序区间列表，相邻  重叠项在注册时已合并。
- `ResolveState` data class，`core/host/fontfallback/FontFallbackModel.kt:84`，文件 140 行 —— 字体库快照（不可变，外部只读）。 @property chains 家族名 -> 回退链。 @property coverage 家族名 -
- `FontEvent` sealed interface，`core/host/fontfallback/FontFallbackModel.kt:96`，文件 140 行 —— 字体裁决事件封闭集合：迁移规则收口在 [FontFallbackHost]。 *
- `ResolveResult` data class，`core/host/fontfallback/FontFallbackModel.kt:112`，文件 140 行 ⚠同名3处 —— 单次裁决回执：命中字体；未命中时 family=null、tofu=true。 *
- `FontStage` enum class，`core/host/fontfallback/FontFallbackModel.kt:121`，文件 140 行 —— 宿主显式状态。 [Ready] 常规；[Degraded] 注册过程发生过截断或循环引用；[Empty] 未注册；[Failed] 输入非法
- `FontMark` enum class，`core/host/fontfallback/FontFallbackModel.kt:129`，文件 140 行 —— 最近一次事件的处置标记，供观测打点与单测断言。 *
- `FontFallbackStats` data class，`core/host/fontfallback/FontFallbackStats.kt:14`，文件 36 行 —— 字体回退统计只读快照（累计计数，不参与状态判定）。 口径（对齐三包统计契约，按本包取子集）： - 事件总数 = Host 收到的每一条事件；
