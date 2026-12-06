# core / core/observer 类清单（机检）

类 11 个，跨文件 1 个，其中简单类名在他处另有同名 0 个。

- `ObserverSource` enum class，`core/observer/ObserverProjection.kt:46`，文件 651 行 —— 观测者来源：GPS 定位  手工录入  传感器（罗盘陀螺仪）。 *
- `ObserverLatLng` data class，`core/observer/ObserverProjection.kt:58`，文件 651 行 —— 经纬度单点（不可变）；与 globe 包向量类型分工：本件只持二维经纬。 *
- `Observer` data class，`core/observer/ObserverProjection.kt:72`，文件 651 行 —— 唯一观测者模型（不可变快照）。 @param lat 地理纬度（度，[-90,90]，越界钳回） @param lng 地理经度（度，(-1
- `GeoMath` internal object，`core/observer/ObserverProjection.kt:131`，文件 651 行 —— 经纬共享纯数学小工具：角度归一、球面三角 destination 公式；不持有任何状态。 *
- `SphereProjection` object，`core/observer/ObserverProjection.kt:235`，文件 651 行 —— 球面投影：以观测者所在球面点为视心，把目标经纬度投影到视圆面（正交  透视两态）， 带背面半球剔除判定；反投影由视圆面坐标回到经纬度。 视心
- `PlaneCrs` enum class，`core/observer/ObserverProjection.kt:334`，文件 651 行 —— 平面投影法：墨卡托  等经纬（Plate Carrée）。 *
- `PlaneProjection` object，`core/observer/ObserverProjection.kt:340`，文件 651 行 —— 平面投影：经纬度 ↔ 二维平面坐标。经度先按观测者参考经度解绕，跨 180° 经线连续不断线； 反投影折回 (-180,180] 主支。
- `SkyProjection` object，`core/observer/ObserverProjection.kt:399`，文件 651 行 —— 天球投影：以观测者位置建立局部地平坐标系，目标点 → 方位角 az  高度角 el  距离 rangeKm；并按观测者 heading  p
- `TerrainProjection` object，`core/observer/ObserverProjection.kt:454`，文件 651 行 —— 第一人称地形几何：海拔决定的几何地平线俯角  视距、视野内地面采样点、曲率遮蔽判定。 只给几何量，不读高程场、不做晕渲与隆起位移（地形高度场
- `ObserverConsistency` object，`core/observer/ObserverProjection.kt:539`，文件 651 行 —— 四套投影闭回一致性校验：同一观测者、同一目标，逐套正向 → 反向，比对反算经纬误差； 可达性缺失（背面  圆盘外  退化距离）单独记 rea
- `ObserverFallback` object，`core/observer/ObserverProjection.kt:608`，文件 651 行 —— 无传感器兜底：heading  pitch 缺失（非有限值）时按 manual 落位——姿态归零、来源改 MANUAL，返回可用观测者；四套
