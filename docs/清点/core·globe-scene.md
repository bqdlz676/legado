# core / globe/scene 类清单（机检）

类 13 个，跨文件 6 个，其中简单类名在他处另有同名 1 个。

- `GlobeEntry` object，`core/globe/scene/GlobeEntry.kt:20`，文件 52 行 —— 地球仪场景内核入口（接线自证件）。 ## 定位 `GlobeScene.assemble` 经本入口被内核调用，堵住「写完没人调＝死链路」事
- `GlobeScene` class，`core/globe/scene/GlobeScene.kt:30`，文件 227 行 ⚠同名2处 —— 地球仪一体装配内核（纯 JVM，不画图、不读盘、不联网）。 ## 定位 一个球把三样东西摆正：地形径向位移网格摘要、六颗卫星球外锚点、第一人
- `TerrainScene` data class，`core/globe/scene/GlobeScene.kt:187`，文件 227 行 —— 地形位移网格摘要产物；[points] 为 null 时整项缺数据，[reason] 给可读原因。 *
- `SatelliteSceneEntry` data class，`core/globe/scene/GlobeScene.kt:196`，文件 227 行 —— 单条卫星锚点产物；[point]  [radiusRatio] 为 null 时该条目缺数据，[reason] 给原因。 *
- `SatelliteScene` data class，`core/globe/scene/GlobeScene.kt:204`，文件 227 行 —— 卫星锚点整项产物；[entries] 逐条可缺，[reason] 非 null 表示整表未注入。 *
- `HorizonScene` data class，`core/globe/scene/GlobeScene.kt:210`，文件 227 行 —— 地平弧产物；[points] 为 null 时整项缺数据，[reason] 给可读原因。 *
- `Scene` data class，`core/globe/scene/GlobeScene.kt:221`，文件 227 行 —— 一次装配的完整场景快照（不可变）。三项各自独立可缺，互不牵连； [assembledAtUtcMillis] 记录装配时刻，供上层核对时刻口
- `SpheroidLatLngAlt` data class，`core/globe/scene/GlobeSpheroid.kt:9`，文件 76 行 —— 经纬度 + 海拔（米）快照（不可变）；纬度北正南负，经度东经正西经负。
- `GlobeSpheroid` object，`core/globe/scene/GlobeSpheroid.kt:36`，文件 76 行 —— 地球球面坐标换算内核（纯 JVM，不画图、不读盘、不联网）。 ## 定位 把三条消费路径——地形径向位移、卫星球外摆高、地平线弧——统一到同
- `HorizonOnGlobe` class，`core/globe/scene/HorizonOnGlobe.kt:33`，文件 173 行 —— 第一人称地平线 → 球面弧投影内核（纯 JVM，不画图、不读传感器）。 ## 定位 把 [FirstPersonHorizon] 扫出的视线
- `HorizonArc` data class，`core/globe/scene/HorizonOnGlobe.kt:166`，文件 173 行 —— 地平弧产物（不可变）。 @param points 球面点列（地心笛卡尔 km）；空序列只在视线配置非法  姿态全缺时出现 @param e
- `SatelliteAnchors` class，`core/globe/scene/SatelliteAnchors.kt:29`，文件 137 行 —— 卫星球面锚点内核（纯 JVM，不读盘、不解析 JSON、不联网）。 ## 定位 把六颗星按真实高度比摆到球外：地心距 = 半径比 × R⊕。
- `TerrainDisplacement` class，`core/globe/scene/TerrainDisplacement.kt:26`，文件 69 行 —— 球面地形位移内核（纯 JVM，不画图、不读盘）。 ## 定位 把高程采样结果抬到地球球面径向方向上，供 3D 沙盘  球面隆起消费。高程同源
