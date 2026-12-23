# core / host/silktexture 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `SilkTextureHost` class，`core/host/silktexture/SilkTextureHost.kt:24`，文件 226 行 —— 绢帛纹理状态机迁移器（纯 JVM，可单测）。 迁移要点（对应派单判据）： - ① grainScale 钳到 [0.5, 4.0]、opac
- `SilkSpec` data class，`core/host/silktexture/SilkTextureModel.kt:18`，文件 75 行 —— 绢帛规格（不可变，外部只读）。 @property grainScale 颗粒尺度，钳到 [0.5, 4.0]（判据①）。 @propert
- `SilkState` data class，`core/host/silktexture/SilkTextureModel.kt:32`，文件 75 行 —— 绢帛状态快照（不可变，外部只读）。 @property spec 归一化之后的规格。 @property dpiBucket DPI 分档：
- `SilkTextureEvent` sealed interface，`core/host/silktexture/SilkTextureModel.kt:39`，文件 75 行 —— 事件封闭集合：纹理侧发动作，归一与分档规则收口在 [SilkTextureHost]。 *
- `SilkMark` enum class，`core/host/silktexture/SilkTextureModel.kt:51`，文件 75 行 —— 本包内收口标记：常规接受  越界钳制  角度归一  非法 DPI  空态拒入。 *
- `SilkStage` enum class，`core/host/silktexture/SilkTextureModel.kt:69`，文件 75 行 —— 宿主四态：Ready  Degraded（有 clamped  normalized  invalid） Empty（未设规格） Faile
- `SilkTextureStats` data class，`core/host/silktexture/SilkTextureStats.kt:12`，文件 40 行 —— 绢帛纹理统计只读快照（累计计数，不参与状态判定）。 口径（对齐三包统计契约，按本包取子集）： 事件总数 = Host 收到的每一条事件；拒数
