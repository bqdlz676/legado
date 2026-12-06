# core / globe/sun2 类清单（机检）

类 5 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `Decl` object，`core/globe/sun2/Decl.kt:15`，文件 40 行 —— 太阳赤纬近似（度）：Cooper 公式 δ ≈ 23.45°·sin[360°365·(N−81)]。 口径与兜底理由： - 年积日 N 超
- `RiseSet` data class，`core/globe/sun2/Hour.kt:15`，文件 65 行 —— 日出日落可行性判定结果。 @param cosH 日出日落时角余弦：cosH = −tan φ · tan δ @param rising 
- `Hour` object，`core/globe/sun2/Hour.kt:32`，文件 65 行 —— 太阳时角与日出日落时角。 口径与兜底理由： - 时角 H = 15°·(地方时 − 12)，0 时角对应正南中天；本件把 H 折到 [-18
- `SunStats` data class，`core/globe/sun2/SunStats.kt:11`，文件 56 行 —— 太阳链路画像只读快照。 @param calcCount 上报的太阳位置计算次数 @param noRiseCount 极夜（全天不升）次数
- `SunStatsRecorder` class，`core/globe/sun2/SunStats.kt:29`，文件 56 行 —— 太阳计数累加器：逐次计算上报极昼极夜标记与当日赤纬。 为什么计数与求解器分件：求解器保持纯函数口径，统计由上层链路按需挂载， 不回引 sun
