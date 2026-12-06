# core / core/sky 类清单（机检）

类 33 个，跨文件 20 个，其中简单类名在他处另有同名 1 个。

- `CelestialCoordinateSolver` object，`core/sky/CelestialCoordinateSolver.kt:42`，文件 352 行 —— 星空天象层 · J2000 赤道坐标 → 观测点地平坐标换算与可见性判定内核（纯 JVM 纯函数， 零平台依赖，不联网、不读系统时钟、不引日
- `ConstellationLinePlanner` object，`core/sky/ConstellationLinePlanner.kt:17`，文件 453 行 —— 星空天象层 · 星官  星座连线规划与按缩放抽稀内核（纯 JVM 纯函数，零平台依赖，不联网、不读时钟、不取随机）。 给定星点（赤经、赤纬、
- `FieldAllocationContract` interface，`core/sky/FieldAllocation.kt:23`，文件 450 行 —— 星空天象层 · 二十八宿 ↔ 州域分野双向映射与高亮闭环裁决内核（纯 JVM 纯函数： 不读时钟、不联网、不读文件、不取随机、不内置中文展示
- `FieldAllocationAdvisor` object，`core/sky/FieldAllocation.kt:414`，文件 450 行 —— 分野双向映射纯函数门面（归功能侧）：规则收口在 [FieldAllocationContract.Contract]， 本对象只做门面转发。
- `MeteorShowerPlanner` object，`core/sky/MeteorShowerPlanner.kt:18`，文件 450 行 —— 星空天象层 · 流星事件生成与帧内调度内核（纯 JVM、纯函数、确定性，零平台依赖）。 归属：给定种子、累计时钟毫秒、上一帧残留流星、帧间隔
- `MonthLingContract2` interface，`core/sky/MonthLingCompute2.kt:37`，文件 301 行 —— FU-237 月令纯函数内核（纯 JVM 纯函数；不联网、不读时钟、不读历书文件、不引平台包）。 ## 干什么  为什么 给定一个公历年月日
- `MonthLingCompute2` object，`core/sky/MonthLingCompute2.kt:291`，文件 301 行 —— FU-237 月令纯函数门面（归功能侧）：规则收口在 [MonthLingContract2.Contract]， 本对象只做门面转发，全限
- `PlanetEphemeris` object，`core/sky/PlanetEphemeris.kt:23`，文件 455 行 —— 日月与五星「位置历表 + 留逆判定 + 相互角距」内核（纯 JVM 纯函数，零平台依赖）。 给定 UTC 毫秒戳与天体集合，出地心黄经  黄
- `SkyAtmosphereCoupler` object，`core/sky/SkyAtmosphereCoupler.kt:29`，文件 537 行 —— 地球引擎 · 星空 × 昼夜 × 大气耦合裁决器（纯 JVM 纯函数内核，零平台依赖）。 归属：星空跟着书内时间与地理视点真实演化。既有九件
- `SkyEntry` object，`core/sky/SkyEntry.kt:21`，文件 46 行 —— 星空层内核入口（装配收口）：观测台 [SkyView] 与实验台 [SkyLab] 的统一调用面。 ## 为什么需要它（事故七收口） 星空层
- `SkyLab` class，`core/sky/SkyLab.kt:25`，文件 145 行 —— 星空实验台 · 年代  纬度可调的天球对照内核（纯 JVM、确定性、零平台依赖）。 ## 职责 - [atEpoch]：固定观测点（赤道  
- `SkyView` class，`core/sky/SkyView.kt:28`，文件 203 行 —— 星空观测台 · 观测者天球视图内核（纯 JVM、确定性、零平台依赖）。 ## 职责 给定观测者（经纬度  时刻，走 [Observer] 快
- `SkyKernel` internal object，`core/sky/SkyView.kt:120`，文件 203 行 —— 渲染内核：观测台 [SkyView] 与实验台 [SkyLab] 共用同一套换算与分组路径， 保证同一实体两路读数逐位一致；internal
- `SolarDialGeometryContract2` interface，`core/sky/SolarDialGeometry2.kt:27`，文件 162 行 —— FU-238 节气盘  卦条几何纯计算（纯 JVM 纯函数；不联网、不读时钟、不渲染、不引平台包）。 ## 干什么  为什么 只产出两套几何
- `SolarDialGeometry2` object，`core/sky/SolarDialGeometry2.kt:144`，文件 162 行 —— FU-238 几何纯函数门面（归功能侧）：规则收口在 [SolarDialGeometryContract2.Contract]， 本对象只
- `SolarTermDial` object，`core/sky/SolarTermDial.kt:13`，文件 81 行 —— FU-238 节气盘与卦条几何纯计算（纯 JVM，零平台依赖；无 IO、无随机、无可变全局）。 〔口径冻结〕 - 盘面 24 节点：冬至锚定
- `DialNode` data class，`core/sky/SolarTermDial.kt:72`，文件 81 行 —— 盘面上的单个节气节点（不可变纯数据）。 @param term 节气名。 @param angleDeg 盘面角（度，逆时针自冬至 0° 起
- `HexagramArc` data class，`core/sky/SolarTermDial.kt:80`，文件 81 行 —— 单条消息卦弧段（不可变纯数据）。 @param hexagram 卦名。 @param startDeg 弧起点角（度，∈ [0, 360)
- `StarCardPlannerContract` interface，`core/sky/StarCardPlanner.kt:23`，文件 435 行 —— 星空天象层 · 星卡「三名字段 + 距离行 + 正文行」内容裁决契约（纯 JVM 内核；不联网、 不读文件、不读时钟、不取随机、不持有 UI
- `StarCardPlanner` object，`core/sky/StarCardPlanner.kt:429`，文件 435 行 —— 星卡内容裁决纯函数门面：规则收口在 [StarCardPlannerContract.Contract]， 本对象只做门面转发。〔写法口径〕
- `StarCatalogIndex` object，`core/sky/StarCatalogIndex.kt:21`，文件 419 行 —— 星空天象层 · 星表内存索引（赤纬带 × 赤经扇区分桶）与金字塔层选择内核 （纯 JVM 纯函数，零平台依赖，不联网、不读时钟、不取随机、不
- `CatalogIndex` class，`core/sky/StarCatalogIndex.kt:244`，文件 419 行 —— 建成的只读索引；构造器内部，调用方只能经 [StarCatalogIndex.build] 取得。 内部桶集合为不可变 List，不向外部暴
- `StarFieldLodPlanner` object，`core/sky/StarFieldLodPlanner.kt:23`，文件 447 行 —— 星空天象层 · 星等分档与按层级抽稀内核（纯 JVM 纯函数，零平台依赖，不联网、不读时钟、不取随机）。 归属：给定星点集合（赤经、赤纬、星
- `TwentyEightMansionsContract` interface，`core/sky/TwentyEightMansions.kt:36`，文件 348 行 —— 二十八宿环带定位内核（纯 JVM 纯函数：不读时钟、不联网、不引日期库、不做历法换算）。 ## 要解决的问题 给定黄经（度），定位它落在二十
- `TwentyEightMansionsAdvisor` object，`core/sky/TwentyEightMansions.kt:322`，文件 348 行 —— 二十八宿环带定位纯函数门面（归功能侧）：规则收口在 [TwentyEightMansionsContract.Contract]， 本对象只
- `YueLing` object，`core/sky/YueLing.kt:26`，文件 203 行 —— FU-237 月令纯函数内核（纯 JVM，零平台依赖；不读系统时钟，年份一律由入参注入）。 〔口径冻结〕 - 月令按**节气段**划分，而非
- `YueLingOf` data class，`core/sky/YueLing.kt:195`，文件 203 行 —— 月令段结果（不可变纯数据）。 @param monthOrder 月令序 1..12，立春段为 1（寅月），小寒段为 12（丑月）。 @pa
- `AsterismCatalogSky` class，`core/sky/catalog/AsterismCatalogSky.kt:30`，文件 154 行 —— 星空天象层 · 星官目录与成员归属天球视图（纯 JVM、确定性、零平台依赖）。 ## 职责 在既有 `coredataparseAsteri
- `Precession` object，`core/sky/catalog/Precession.kt:29`，文件 126 行 —— 黄道岁差简化换算（纯 JVM、确定性、零平台依赖；不引日期库、不取时钟）。 ## 公式（IAU 2000 简化口径，黄道坐标系过渡） 1. 
- `AstroTextSource` interface，`core/sky/catalog/StarCatalog.kt:28`，文件 337 行 —— 星空天象层 · 星表与专名内存目录（纯 JVM、确定性、零平台依赖；不读盘、不联网、不取时钟随机）。 ## 职责 读取 `astrostar
- `StarEntry` data class，`core/sky/catalog/StarCatalog.kt:34`，文件 337 行 —— 星点条目：坐标  星等  光谱  专名快照；字段只读，不携带平台类型。 *
- `StarName` data class，`core/sky/catalog/StarCatalog.kt:64`，文件 337 行 —— 专名快照：名  语种标记  是否主名；不重复查名字典。 *
- `StarCatalog` class，`core/sky/catalog/StarCatalog.kt:78`，文件 337 行 ⚠同名2处 —— 星表内存目录：索引在构造期一次建成，之后只读；不就地修改入参文本。 @param source 文本供给接缝；路径常量见伴生对象。
