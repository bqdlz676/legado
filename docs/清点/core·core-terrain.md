# core / core/terrain 类清单（机检）

类 14 个，跨文件 4 个，其中简单类名在他处另有同名 1 个。

- `HorizonSource` enum class，`core/terrain/FirstPersonHorizon.kt:8`，文件 204 行 —— 观测者来源：定位  手工录入  姿态传感器；与 observer 包四投影口径对齐。 *
- `HorizonObservation` data class，`core/terrain/FirstPersonHorizon.kt:28`，文件 204 行 —— 第一人称观测者快照（不可变）。 @param lat 纬度（度，北正南负） @param lng 经度（度，东经正西经负） @param a
- `HorizonSample` data class，`core/terrain/FirstPersonHorizon.kt:45`，文件 204 行 —— 视线方向单点地平线采样结果（不可变）。 @param rangeKm 距观测者大圆距离（km） @param azDeg 视线方位角（度，正
- `HorizonResult` data class，`core/terrain/FirstPersonHorizon.kt:59`，文件 204 行 —— 地平线扫描结果（不可变）。 @param samples 沿视线按距离步进取样的序列；空序列只在步长  量程配置非法时出现 @param d
- `FirstPersonHorizon` class，`core/terrain/FirstPersonHorizon.kt:75`，文件 204 行 —— 第一人称地平线内核：给定观测者位置与朝向，沿视线按距离步进取样地形高程， 输出逐点视线仰角与遮蔽判定。纯 JVM 纯函数，不读传感器、不读时
- `TerrainLod` object，`core/terrain/TerrainLod.kt:15`，文件 91 行 ⚠同名2处 —— 地形瓦片 LOD 分级内核：按观测距离选层级、相邻层级过渡权重、断级插值补齐。 归属理由：距离 → 层级档位、跨级混合权重、相邻层级枚举，全
- `TerrainLodSampler` class，`core/terrain/TerrainLod.kt:69`，文件 91 行 —— LOD 接线采样器：距离 → 层级 → 高程，内部直调 [TerrainSampler]。 接线自证（事故七口径）：LOD 层不另建读数通路
- `TerrainLatLng` data class，`core/terrain/TerrainSampler.kt:8`，文件 200 行 —— 经纬单点（不可变；纬度北正南负，经度东经正西经负）。 *
- `TerrainSampler` class，`core/terrain/TerrainSampler.kt:26`，文件 200 行 —— 高程采样内核：同一份高程服务三条消费路径——2D 晕渲  等高线、3D 沙盘隆起、3D 球面位移。 归属理由：经纬度 → 瓦片格点、双线性内
- `TerrariumLayer` enum class，`core/terrain/TerrariumTile.kt:11`，文件 341 行 —— 高程瓦片层级：world 全球金字塔  battle 战役局部。 为什么分两层：全球片与战役片目录命名不同（战役片多一层 campaign 
- `TerrariumTileRef` data class，`core/terrain/TerrariumTile.kt:25`，文件 341 行 —— 瓦片坐标引用（不可变快照）。 @param layer 层级（world  battle） @param z 缩放层级；x 列东向递增；y 
- `TileBounds` data class，`core/terrain/TerrariumTile.kt:34`，文件 341 行 —— 瓦片地理边界（度；northsouth 纬向上下边，westeast 经向左右边）。 *
- `TerrariumTiles` object，`core/terrain/TerrariumTile.kt:54`，文件 341 行 —— Terrarium 高程瓦片：路径解析 + 纯 JVM PNG 解码 + RGB 三通道 → 米制高程。 归属理由：瓦片编号 → 资产相对路
- `TerrariumTile` data class，`core/terrain/TerrariumTile.kt:309`，文件 341 行 —— 解码后的不可变高程瓦片快照。 不可变口径：backing 数组私有，对外只走 [at]  [valueAt]（零拷贝标量）；自有副本走 [t
