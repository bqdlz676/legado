# core / globe/horizon2 类清单（机检）

类 4 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `Alt` object，`core/globe/horizon2/Alt.kt:15`，文件 42 行 —— 地平坐标高度角（仰角，度）：sin h = sin φ·sin δ + cos φ·cos δ·cos H。 口径与兜底理由： - 输入均为
- `Azim` object，`core/globe/horizon2/Azim.kt:17`，文件 44 行 —— 地平坐标方位角（度，从正北顺时针归一到 [0,360)）。 口径与兜底理由： - 公式：东分量 E = −sin H·cos δ；北分量 N
- `HorizonStats` data class，`core/globe/horizon2/HorizonStats.kt:10`，文件 53 行 —— 地平坐标链路画像只读快照。 @param altitudeCount 上报的高度角计算次数 @param extremeCount 贴近天顶
- `HorizonStatsRecorder` class，`core/globe/horizon2/HorizonStats.kt:27`，文件 53 行 —— 地平计数累加器：逐次高度角上报极值标记与仰角。 为什么计数与求解器分件：求解器保持纯函数口径，统计由上层链路按需挂载， 不回引 horizo
