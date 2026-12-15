# wip/MAPDAY 交付报告 · 3D 地球仪昼夜上屏与三层开关接线

- 基线：`43ebc9abd`（wip/MAPDAY）
- 分支：`wip/MAPDAY`
- 代码提交 sha：`a91102c5f9e9f3d9e17ae918a972926798a550f2`（本次代码 + 测试提交；分支最终 HEAD 为报告 docs 提交，与该 sha 线性叠放，push 后 `git rev-parse HEAD` 即最终值）
- 规格原文（未改规格文档）：
  - `docs/落文-规格切片/切片-17-地表覆盖层.md`
  - `docs/落文-规格切片/切片-18-3D地球仪战役回放.md`
  - `docs/落文-规格切片/切片-19-3D地球仪细节.md`

## 一、昼夜上屏：规格条款 → 代码位置 → 验证方式

### 1.1 夜半球降到 0.15 亮度 + 偏蓝（切片-19 行 40）

- 规格原文要点：「暗半球 | 降到 0.15 亮度 + 偏蓝」。
- 常量单源：`GlobeConfig.NIGHT_BRIGHTNESS = 0.15f`，`app/src/main/java/io/legado/app/ui/map/globe/GlobeConfig.kt:69`。
- 内核取值：`Sun.nightBrightness(dayFactor)` = `NIGHT_BRIGHTNESS + (1 − NIGHT_BRIGHTNESS) × dayFactor`，`app/src/main/java/io/legado/app/ui/map/globe/astro/Sun.kt:79-80`。
- 消费点：`EarthGlobePass.shadeTerminator` 先把底色 RGB 乘夜侧亮度，再叠夜偏蓝（压幅 `NIGHT_BLUE_MIX=0.22`，夜蓝基准 B=0x9E；昼侧 day≈1 压幅≈0），`app/src/main/java/io/legado/app/ui/map/globe/host/EarthGlobePass.kt:297-304`；常量 `NIGHT_BLUE_MIX` / `NIGHT_BLUE_B` 见 `EarthGlobePass.kt:380-381`。
- 上屏验证：背阳半球栅格色亮度 = 底色 × 0.15 且蓝分量抬高；向阳半球亮度 ≈ 底色 ×1；夜蓝压幅随 day 系数回落，昼侧不偏蓝。参数取值由 `NightShadingParamsTest` 钉死（见第四节）。

### 1.2 晨昏线 5° 宽渐变带，日出暖橙 / 日落蓝紫（切片-19 行 41、43）

- 规格原文要点：「晨昏线（日照和暗的交界）| 不是硬切——一个 5° 宽的渐变带。橙色微光在日出侧、蓝紫色在日落侧」；「日落侧是蓝紫渐变、日出侧是暖橙渐变……东侧橙西侧蓝紫」。
- 常量单源：`GlobeConfig.TERMINATOR_BAND_DEG = 5.0`，`GlobeConfig.kt:72`。
- 内核取值：`Sun.dayFactor(normal, sunDir)` 在 ±5° 带宽内做 smoothstep 线性过渡，带外硬切 0/1，`Sun.kt:70-76`；`Sun.terminatorSide(normal, sunDir)` 返回 `+1` 日出侧 / `-1` 日落侧 / `0` 不在带内，`Sun.kt:86-95`。
- 消费点：`drawDayNightShell` 逐格反投影采样三内核（`EarthGlobePass.kt:271-273`）；`shadeTerminator` 在晨昏带内按侧别叠 `WARM_ORANGE=(0xE8,0x9A,0x55)` 或 `BLUE_VIOLET=(0x6B,0x5C,0xA8)`，混合上限 `TERMINATOR_TINT_ALPHA=0.35`，带心最强、向昼夜两侧淡出，`EarthGlobePass.kt:306-313`；侧色常量见 `EarthGlobePass.kt:384-390`。
- 上屏验证：晨昏交界不是硬边，5° 宽内系数 0→1；东侧（日出侧）叠暖橙微光、西侧（日落侧）叠蓝紫微光；带外 day≈0/1 时侧色 mix≈0，不污染昼夜底色。

### 1.3 地轴倾斜与太阳方位随 UTC / 自转（切片-19 行 49、52）

- 规格原文要点：「地球模型按 23.5° 倾斜……光照计算基于倾斜后的球面法线方向」；「太阳位置根据真实 UTC 时间自动算」。
- 常量单源：`GlobeConfig.AXIAL_TILT_DEG = 23.5`，`GlobeConfig.kt:24`。
- 内核：`Sun.direction(utcMillis)` 按 UTC 毫秒算太阳方向，`Sun.kt:41`；点积前内核内部先施加地轴倾斜把模型法线转到世界空间，`Sun.kt:21`、`Sun.kt:63-64`。
- 消费点：帧太阳方向来自快照 `snapshot.sunDir`（`FrameSnapshot.from` 装配，`render/FrameSnapshot.kt:90`），`drawDayNightShell` 用它驱动整帧昼夜，`EarthGlobePass.kt:264`；随地球自转由 `GlobeProjection` 的 yaw/pitch 参与逐格反投影，`EarthGlobePass.kt:270`、`EarthGlobePass.kt:239-248`。
- 上屏验证：改 UTC 时刻太阳方向与昼夜分界随之移动；拨地球自转，昼夜边界相对球面跟着转；倾斜后的法线参与光照，春秋分 / 夏至口径由内核保证。

### 1.4 昼夜球壳栅格实现（不是叠半透明黑圆）

- 实现位置：`EarthGlobePass.drawDayNightShell`，`EarthGlobePass.kt:257-282`；栅格 `DAY_NIGHT_GRID=18`（圆盘内单元 ≈ π/4 × 18² ≈ 254），`EarthGlobePass.kt:377`。
- 刻意规避的错误做法：不在底色上叠半透明黑圆（等价画透明，压不住昼夜分界、关掉也残留）；逐格反投影法线 + 内核着色才是真上屏，注释见 `EarthGlobePass.kt:250-256`。
- 卫星底图层关闭时底色取 `GlobeSpecSurface.OCEAN_DEEP`（深海蓝兜底）；打开时改取程序化覆盖色 `fallbackTerrain.coverRgb(normal)`，`EarthGlobePass.kt:274`、`EarthGlobePass.kt:285-288`。
- 逐帧分配口径：格心坐标 / 法线都是局部标量，`Color` 为值类不堆 Heap；地形兜底源 `fallbackTerrain` 是文件级单例，每帧不重建，`EarthGlobePass.kt:371-372`；本 pass 不新建列表或位图。

## 二、三层开关归零：layerMask 位映射 → 绘制入口

### 2.1 快照位掩码字段

- `FrameSnapshot.layerMask: Int = ALL_LAYERS_ON`，第 i 位对应 `MapLayer.entries[i].ordinal`（1=开，0=关），`render/FrameSnapshot.kt:53-58`；全开初值 `ALL_LAYERS_ON = -1`（全 1 位），`FrameSnapshot.kt:77-78`。
- 兜底数据插口字段：`rivers: List<GlobeRiver> = emptyList()`、`contours: List<GlobeContour> = emptyList()`，`FrameSnapshot.kt:59-69`。
- 快照不可变：开关在 `MapLayerToggles.apply` 收口做一次不可变改写，不回写入参，`host/MapLayerToggles.kt:66-86`。

### 2.2 开关折掩码与位判定

- 枚举序：`POWER / CITY / RIVER / ROUTE / CONTOUR / SATELLITE`，`MapLayerToggles.kt:97-104`；位 `bit = 1 shl ordinal`，禁另造偏移表，`MapLayerToggles.kt:106-107`。
- 折掩码：`MapLayerToggles.mask()`，`MapLayerToggles.kt:63-64`；`apply` 先 `copy(layerMask = mask())`，路线 / 城池 / 疆域三层继续直接清数据，`MapLayerToggles.kt:71-85`。
- 位判定扩展：`FrameSnapshot.layerOn(layer)`，`MapLayerToggles.kt:89-91`。
- 帧链收口：`GlobeHostController.frame()` 调 `layerToggles.apply(controller.nextFrame(...))`，`host/GlobeHostController.kt:43-45`。

### 2.3 各层绘制入口（关闭即整段跳过，零 draw call）

- 疆域 POWER：`EarthGlobePass.kt:91-107`。
- 行军路线 ROUTE：`EarthGlobePass.kt:110-148`。
- 河流 RIVER：`EarthGlobePass.kt:150-154`；关闭位整段不进入，不画透明填充。
- 等高线 CONTOUR：`EarthGlobePass.kt:156-159`。
- 城池 CITY（光针 + 地名标签）：`EarthGlobePass.kt:162-182`、`EarthGlobePass.kt:191-205`。
- 卫星底图 SATELLITE：位判定传入球壳底色选择，`EarthGlobePass.kt:88`。
- 壳层 chips：`LayerChipRow` 读 `toggles.isOn(layer)`，点击 `toggle(layer)`，`host/GlobeScreenHost.kt:657-702`；接线口径注释见 `GlobeScreenHost.kt:653-655`。
- 归零验证：关闭 RIVER / CONTOUR / SATELLITE 后 `layerOn(...)=false`，pass 入口整段跳过；三层兜底数据为空列表，关闭位 + 空列表 = 该层零绘制（不画透明线 / 透明底凑画面）。位映射与归零由 `MapLayerMaskTest` 钉死（见第四节）。

### 2.4 河流 / 等高线折线绘制通道

- 通用球面折线：`drawGeoPolyline`，背面段断开不连线，点不足两段直接返回零绘制，`EarthGlobePass.kt:321-345`。
- 河流：`drawRiver`，水域蓝 + `RIVER_ALPHA=0.85`，采样 `RIVER_SAMPLES_PER_SEG=10`，`EarthGlobePass.kt:347-357`。
- 等高线：`drawContour`，低饱和细线 `CONTOUR_ALPHA=0.5`，`EarthGlobePass.kt:359-369`；`GlobeContour` 数据类 `terrain/GlobeContour.kt:19-30`。

## 三、兜底源与真实源插口（不伪造数据源）

- 河流：兜底源为空列表（Natural Earth 河流矢量未就位前不画河流 pass，`SEED_VECTOR_NONE` 口径）。真实源插口：Natural Earth 河流水系矢量就位后由场景层注入 `FrameSnapshot.rivers`，pass 与开关位不返工。注释：`FrameSnapshot.kt:59-63`。
- 等高线：兜底源为空列表；无 SRTM 高程 PNG 时本可由 `TerrainSource` 程序化 fbm 高程派生，当前装配层先置空，等高线 pass 见空即跳过。真实源插口：SRTM30 高程 PNG（`TextureKind.ELEVATION`）就位后跑 marching squares 产出 `GlobeContour` 折线注入 `FrameSnapshot.contours`。注释：`FrameSnapshot.kt:65-69`、`terrain/GlobeContour.kt:6-18`。
- 地表覆盖色：兜底为 `TerrainSource.coverType(lat,lng).hex` 程序化 fbm 波段色，`terrain/TerrainSource.kt:50-59`；真实源插口：ESA WorldCover 2021 / Natural Earth landcover 矢量转 PNG（切片-17 行 38-41）就位后替换 `coverRgb` 取值来源，`EarthGlobePass.kt:284-288`。
- 夜景灯光（未接项，非本单阻塞）：切片-19 行 42 的 NASA Black Marble 夜景仅在暗半球叠加；当前夜侧只做亮度压暗 + 偏蓝，夜景点灯图层待 Black Marble 贴图就位后挂在夜侧层。
- 未伪造真实 landcover / 高程 PNG：本单不编种子地形数据；兜底列表为空即零图元，不拿程序化噪点冒充真实覆盖层。

## 四、单测清单

### 新增 `app/src/test/java/io/legado/app/ui/map/globe/host/MapLayerMaskTest.kt`

- `六个层位互不相同且按 ordinal 映射 bit` — 六位互异；`layer.bit == 1 shl layer.ordinal`。
- `默认快照六层全开掩码与位判定一致` — 全开掩码下 `layerOn` 全真；`rivers` / `contours` 兜底为空列表。
- `默认开关四层开两层关掩码落位` — POWER/CITY/RIVER/ROUTE 开，CONTOUR/SATELLITE 关。
- `关掉河流等高线卫星三层后位归零且无数据图元` — 三层 `layerOn=false`，兜底列表为空。
- `apply 不改入参快照且其余层兜底数据完好` — 入参掩码不被回写；未关闭层路线 / 光针 / 标签 / 势力数据完好。
- `翻转开关掩码同步翻位` — toggle 后掩码位同步翻转。
- `路线城池疆域关闭后对应数据归零` — ROUTE→route=null，CITY→markers/visibleLabels 清空，POWER→powerLayer.powers 清空。

### 新增 `app/src/test/java/io/legado/app/ui/map/globe/astro/NightShadingParamsTest.kt`

- `夜侧亮度零点一五昼侧为一中点插值零点五七五` — `nightBrightness(0)=0.15`、`nightBrightness(1)=1`、`nightBrightness(0.5)=0.575`。
- `晨昏带外硬切带内五度线性过渡` — ±band 之外恒 0/1，带内中点系数 0.5。
- `过渡系数随点积单调不减` — dayFactor 沿点积区间单调不减。
- `晨昏带宽口径为五度` — `TERMINATOR_BAND_DEG == 5.0`，band 余弦 > 0.99。
- `夜侧偏蓝分量压幅随昼系数回落` — 夜侧压幅落在 0..0.25，昼侧压幅为 0。

### 同步更新 `app/src/test/java/io/legado/app/ui/perf/PerfBudgetContractTest.kt`

- `地球仪一帧图元数远超 pass 预算`：`drawCalls=1426`、`CIRCLE=969`（含 254 昼夜栅格 FILL），`PerfBudgetContractTest.kt:101-108`。
- `cosmo 为 null 时道相图元归零`：on-off 差 103 不变，`PerfBudgetContractTest.kt:111-116`。
- `星场数量下降时图元数同步下降`：星数差 450 不变，`PerfBudgetContractTest.kt:119-123`。
- 账本侧：`FrameBudgetLedger.globeCosmo(..., dayNightCells=254)`，昼夜栅格 FILL 账项与三层默认关零绘制备注，`app/src/main/java/io/legado/app/ui/perf/FrameBudgetLedger.kt:189-207`。

## 五、边界与口径

- 本地编译禁令：未跑 `gradlew/gradle/javac/kotlinc`；编译与单测门由云端 CI 验收，本报告不写「本地已编译通过」。
- 未改规格文档；未删已有功能（星空 / 辉光 / 势力 / 路线 / 城池光针 / 标签 / 云层 / 日盘 / 分野脉冲 / 道相 overlay 通道原样保留）。
- 快照新增字段全部带默认值，既有 `FrameSnapshot.from(scene)` 装配与既有测试不破坏。
- 未接真实源不影响开关生效：RIVER/CONTOUR/SATELLITE 位接线已通，插口就位后图元自动出现，开关位与 pass 入口不返工。
