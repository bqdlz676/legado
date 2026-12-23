# core / globe/coord2 类清单（机检）

类 5 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `CoordStats` data class，`core/globe/coord2/CoordStats.kt:11`，文件 56 行 —— 坐标链路画像只读快照。 @param normalizeCount 上报的归一化次数 @param invalidCount 判 inval
- `CoordStatsRecorder` class，`core/globe/coord2/CoordStats.kt:29`，文件 56 行 —— 坐标计数累加器：逐次归一化测距上报有效性、折算标记与距离。 为什么计数与求解器分件：求解器保持纯函数口径，统计由上层链路按需挂载， 不回引 
- `Dist` object，`core/globe/coord2/Dist.kt:17`，文件 56 行 —— 球面大圆弧距离（haversine）。 口径与兜底理由： - 两点同坐标返 0；距离非负，量纲与传入半径一致（默认地球平均半径 6371.0
- `CoordPoint` data class，`core/globe/coord2/Geo.kt:14`，文件 62 行 —— 归一化后的坐标点快照。 @param lat 归一化纬度（度，[-90,90]）；非法输入时保留原值并 [valid]=false @par
- `CoordNorm` object，`core/globe/coord2/Geo.kt:32`，文件 62 行 —— 经纬度归一化：纬度钳制到 [-90,90]，经度跨 ±180 折算到 (-180,180]。 口径与兜底理由： - 纬度只钳不折：南北极是硬
