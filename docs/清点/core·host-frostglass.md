# core / host/frostglass 类清单（机检）

类 8 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `FrostGlassHost` class，`core/host/frostglass/FrostGlassHost.kt:25`，文件 287 行 —— 磨砂毛玻璃状态机迁移器（纯 JVM，可单测）。 迁移要点（对应派单判据）： - ① 四档内置规格：NONE 全零、LIGHT 60.101.
- `GlassMode` enum class，`core/host/frostglass/FrostGlassModel.kt:13`，文件 97 行 —— 玻璃磨砂档位：NONE 通透不磨  LIGHT 轻磨  MEDIUM 中磨  HEAVY 重磨。 *
- `GlassSpec` data class，`core/host/frostglass/FrostGlassModel.kt:28`，文件 97 行 —— 玻璃外观规格（不可变，外部只读）。 @property blurRadiusDp 模糊半径（dp），合法域 [0, 32]。 @proper
- `GlassState` data class，`core/host/frostglass/FrostGlassModel.kt:42`，文件 97 行 —— 玻璃视图快照（不可变）。 @property mode 当前磨砂档位。 @property spec 生效外观规格。 @property s
- `FrostGlassEvent` sealed interface，`core/host/frostglass/FrostGlassModel.kt:49`，文件 97 行 —— 事件封闭集合：壳层发动作，迁移规则收口在 [FrostGlassHost]。 *
- `FrostGlassMark` enum class，`core/host/frostglass/FrostGlassModel.kt:64`，文件 97 行 —— 本包内收口标记：常规接受  被拒  非法输入  覆盖内置  能力回落  越界钳制  自动降档  命中缓存。 *
- `FrostGlassStage` enum class，`core/host/frostglass/FrostGlassModel.kt:91`，文件 97 行 —— 宿主四态：Ready  Degraded（有 fallback  autoDown） Empty（未设模式） Failed（携带 reaso
- `FrostGlassStats` data class，`core/host/frostglass/FrostGlassStats.kt:14`，文件 44 行 —— 磨砂毛玻璃统计只读快照（累计计数，不参与状态判定）。 口径（对齐三包统计契约，按本包取子集）： 事件总数 = Host 收到的每一条事件；拒
