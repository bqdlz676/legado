# 相对论卫星数据层 R1 · 来源与许可说明

> 口径：物理常数与 WGS84 参数为公版；轨道根数为标称圆轨道离线推算；学术结论引用公开文献，
> 文献数值仅用于核对，本包所有卫星数值由 `build-relativity.py` 按公式重算，不抄文献反推。
> 取用日期：2026-12-02。

## 一、登记来源

- S1：N. Ashby, *Relativity in the Global Positioning System*, Living Reviews in Relativity, 2003.
  用途：狭义动钟变慢、广义引力频移、净钟差与偏心率周期项的公式与量级对照（GPS 净差约 +38.5 μs/日）。
- S2：NIST, *GPS Receivers and Relativity*（NIST 1229 公开 PDF）。用途：钟速预偏与 1PPS 比对口径对照。
- S3：NASA 公开 ISS 轨道参数（标称高度约 400 km、倾角约 51.6°）。用途：ISS 轨道标称值。
- S4：中国北斗卫星导航系统官方公开星座口径（GEO/IGSO 标称高度约 35786 km）。
- S5：ESA 公开 Galileo 星座口径（MEO 标称高度约 23222 km、倾角约 56°）。
- S6：中国载人航天工程公开口径（天宫空间站标称高度约 390 km、倾角约 41.58°）。
- S7：WGS84 公开椭球参数；IAU GMST（格林尼治恒星时）公式；NIST 时间服务公开说明。

## 二、置信度口径

- `high`：轨道标称值与公开航天机构口径一致，钟差由本脚本标准公式推算。
- `medium`：轨道高度/倾角取公开星座标称量级，未绑定具体某星实时 TLE。
- 离线根数时效：7 天内可用，30 天后 confidence 降 `low`（见 stalenessPolicy）。

## 三、未取用 / 排除项

- 未接入实时 TLE 更新；未使用任何涉密轨道数据。
- 手机晶振漂移（ppm 级）与相对论效应分开标注，不混入相对论数值。
- 算不出的量给 `null`，不以估算值凑数；圆轨道偏心率周期项写 0 并注明假设。

## 四、az/el 口径与唯一真源

本专题仓内现存三套几何实现，用途与口径各不相同，接线前先对号入座，禁止混用成第二套数值。

- 实现一 · 构建期两套 az/el（`data_scripts/build-relativity.py`）：
  `enu_az_el` 为本地 ENU 矢量法，站点 ECEF 矢量转到本地 ENU，az 由 atan2(E, N) 出（正北 0° 顺时针），
  el 由 atan2(U, hypot(E, N)) 出；`ground_track.json` 各站 `windows` 的 `maxElDeg` 由这套几何离线算出。
  同文件 `spherical_az_el` 为球面三角独立公式，只用于与 ENU 法互证（互差 <0.1°），
  不向数据包产数值，不供 R4 调用。
- 实现二 · 通用球面大圆几何（`core/src/main/java/io/legado/app/core/observer/ObserverProjection.kt`）：
  `GeoMath.bearingDeg`（大圆初始方位角）与 `GeoMath.destinationPoint`（方位角加大圆距离反推经纬）。
  这是服务地球仪与地形投影的通用工具，内核不内置卫星星历；不得拿它反推卫星轨道方位。
- 实现三 · 天球高差仰角（同文件 `SkyProjection.horizon` 的 `elDeg`）：
  按 atan2(目标海拔 − 观测者海拔, 斜距) 算两点高差直线仰角，不含卫星轨道高度与斜距几何仰角，
  也不叠加大气折射；其 az 走 `bearingDeg`。该 el 只描述地面/目标高差，与卫星轨道仰角不同义。

唯一真源规定：

- 星下点经纬度只认 `ground_track.json` 的 `subsats`；可见性圈只认 `footprintRadiusKm` 与
  `footprintCentralAngleRad`；过境窗口与最大仰角只认 `windows`（`startSec` / `endSec` / `maxElDeg`）。
- 物理常数只认 `observer_runtime.json` 的 `constants`（GM、R⊕、光速、地球自转角速度、扁率）。
- R4 地面模式与第一人称天球接线，只许消费 `ground_track.json` 的 `windows` 与 `subsats`，
  不许在端上自行重算卫星 az/el；也不许用 `bearingDeg` / `destinationPoint` 或
  `SkyProjection.horizon` 的高差仰角反推卫星轨道仰角。

违反如何发现：

- 数据侧门禁：`data_scripts/verify-relativity.py` 第 5 条从 `satellites.json` 轨道根数独立重算，
  逐点对拍 `subsats` 经纬度（阈值 0.01°）与圈半径（相对误差上限 0.005）。R4 若另起一套轨道几何、
  与数据包分叉，先在这两段对拍中暴露超差点（卫星、点序、两侧数值）与超差圈半径。
- 仰角分叉：R4 自算 el 与 `windows.maxElDeg` 口径不一致，数据侧脚本不代判；端到端验收须按
  `windows` 取值对照，三视角同一时刻回经纬度误差 <0.01° 出运行期证据。
- 上述 `.kt` 几何为只读接口；混用三套口径即立项第四节第 5 条所禁的第二套数值。
