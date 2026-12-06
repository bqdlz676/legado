# core / topic/satellite 类清单（机检）

类 9 个，跨文件 5 个，其中简单类名在他处另有同名 0 个。

- `ClockLab` class，`core/topic/satellite/ClockLab.kt:24`，文件 135 行 —— 相对论实验台 · 高度—钟差曲线插值内核（纯 JVM，零平台依赖）。 ## 定位 消费 `slider_curve.json` 的 96 点
- `DualClock` data class，`core/topic/satellite/DualClock.kt:30`，文件 104 行 —— 双钟面板数据 · 地面钟  卫星钟日漂移（纯 JVM，零平台依赖）。 ## 两路严格隔离（R2 口径红线：晶振漂移禁止计入相对论数值） 面板
- `PassPredictor` class，`core/topic/satellite/PassPredictor.kt:26`，文件 172 行 —— 过境预报内核 · 时间窗内的卫星升起  过顶  落下（纯 JVM，零平台依赖）。 ## 定位 承接 [SatelliteSkyView] 的
- `SatelliteOrbitMath` object，`core/topic/satellite/SatelliteOrbit.kt:36`，文件 295 行 —— 卫星轨道六根数内核 · ECI 位置 + 观测者地平换算（纯 JVM，零平台依赖）。 ## 定位（D-14 相对论卫星专题 · 轨道几何段）
- `OrbitalElements` data class，`core/topic/satellite/SatelliteOrbit.kt:69`，文件 295 行 —— 轨道六根数快照（不可变）。字段逐一对齐 satellites.json `orbit` 块；历元时刻由接线层 把 ISO 字符串转成 UTC
- `EciPosition` data class，`core/topic/satellite/SatelliteOrbit.kt:112`，文件 295 行 —— 任一时刻的轨道位置产物。 @param xKm ECIX km；@param yKm ECIY km；@param zKm ECIZ km 
- `AzAlt` data class，`core/topic/satellite/SatelliteOrbit.kt:130`，文件 295 行 —— 观测者地平坐标产物。不可见（地平线以下  仰角不足阈值）也照常给方位、高度、斜距， 不返 null、不留空白态；可见性阈值判定归 `Sate
- `SatelliteOrbit` class，`core/topic/satellite/SatelliteOrbit.kt:143`，文件 295 行 —— 单星轨道解算器：持有一组六根数，纯函数式出位置与地平换算。 用法：`val orbit = SatelliteOrbit(elements)
- `SatelliteSkyView` class，`core/topic/satellite/SatelliteSkyView.kt:26`，文件 118 行 —— 手机第一人称天球 · 卫星投影内核（D-15 观测者接线 · 专题天球段）。 ## 定位 把一组卫星轨道解算器在给定时刻投影到「观测者第一人
