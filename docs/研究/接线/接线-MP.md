# 接线 MP：探索/地图/星象域「绢帛军图」与「3D 地形隆起」核查 + 补短板 + A 组快照帧

## 概览

- 交付引用：`refs/heads/integ/MP`；开工先 `git rev-parse main` 实测锚定。任务线索基线
  `63683644b16f2bb476201864fd5053d9ab14b24f`；开工期间 main 由并行接线推进，提交实测
  父提交 `23212925cf483951e26dd6cde4436211681c9f7c`，`commit-tree -p 23212925c`，
  **唯一父**（不挂第二父）。
- 文件域（只碰探索/地图/星象域，收口精确路径）：
  - 新增 `app/src/main/java/io/legado/app/ui/map/MapSilkWeave.kt`
  - 改 `app/src/main/java/io/legado/app/ui/map/crossing/shell/CrossingShell.kt`
  - 改 `app/src/main/java/io/legado/app/ui/map/globe/host/EarthGlobePass.kt`
  - 改 `app/src/main/java/io/legado/app/ui/map/sandbox/SandboxScreen.kt`
  - 新增 `screenshot/src/test/java/io/legado/app/ci/screenshot/MapSandboxSnapshotPartA.kt`
  - 本回执 `docs/研究/接线/接线-MP.md`
- 判定口径（任务给定）：绢帛军图不是「地图叠滤镜」，要有绢的经纬纹理、墨线勾勒山川、
  朱砂标注路径、暖金营寨点；3D 隆起是山脉真隆起，不是平面贴图假阴影。

## 一、核查表（真实现 / 近似 / 占位 + 证据）

### A. 地形 3D 隆起

#### A1. `ui/main/TerrainGlobeView.kt` —— **真实现**（高度场径向隆起 + 三角网格 + 晕渲/法线光照；投影为正交，非透视）

- 证据 1（高度场真位移，非贴图）：`TerrainGlobeView.kt:297-305`
  ```kotlin
  val projected = mesh.vertices.map { v ->
      ...
      // 径向隆起：z 归一化隆起 × 垂直夸张系数，再换算到球半径相对量；高度与方位均来自真实 DEM。
      val lift = v.z * VERTICAL_EXAGGERATION / GlobeSpheroid.R_EARTH_KM
      transform.project(dir * (1.0 + lift))
  }
  drawTerrainMesh(mesh, projected)
  ```
  DEM 高程 `v.z` 经垂直夸张系数换算成径向 lift，方向向量先放大 `(1+lift)` 再投影——是垂直位移，
  不是平面贴图。
- 证据 2（逐三角上色 + 背面剔除 + 晕渲/法线 Lambert）：`TerrainGlobeView.kt:369-392`
  每三角取三投影点组成 `Path`，背面剔除后按 `reliefColor(combined)` 填色，晕渲系数与法线
  光照相乘；`VERTICAL_EXAGGERATION = 60.0`（`:855`）。
- 证据 3（投影是正交，不是透视）：`core/src/main/java/io/legado/app/core/globe/GlobeProjection.kt:247-255`
  ```kotlin
  fun project(dir: GlobeVec3): GlobeProjectedPoint {
      val v = transform(dir)
      val cx = viewportWidth / 2f
      val cy = viewportHeight / 2f
      val x = cx + (v.x * radiusPx).toFloat()
      val y = cy - (v.y * radiusPx).toFloat()
      val visible = v.z > -GlobeProjection.DEPTH_EPS
      return GlobeProjectedPoint(x, y, v.z.toFloat(), visible)
  }
  ```
  屏幕坐标只乘 `radiusPx`，**没有按深度 Z 做透视除法**；`v.z` 仅用于背面可见判定。
  结论：隆起几何为真，观察投影为正交；透视感来自晕渲明暗，不是近大远小的透视收缩。

#### A2. `ui/map/sandbox/SandboxScreen.kt` —— **占位**（高程采样链通，上屏渲染缺）

- 证据：主版 `SandboxScreen.kt:73-79` 首帧 Canvas 只画一块平 rect：
  ```kotlin
  Canvas(modifier = Modifier.fillMaxSize()) {
      val shimmer = 0.98f + 0.02f * ((tick and 1).toFloat())
      drawRect(Color(SandboxTokens.textPrimary).copy(alpha = shimmer))
      drawSandboxRivers(scene, rig.focus)
  }
  ```
- 高程链：`TerrainElevation` / `CompositeTerrainElevation` / `SyntheticTerrainElevation` /
  `DemTerrainElevation` 提供 `heightAt`，`PowerSector.sampleSurface` 采样进 `SandboxScene`，
  但本壳没有把高程变成屏幕网格的 pass；`CameraRig` 的 `yawDeg/tiltDeg/distanceKm` 只存状态，
  无投影消费方。即：数据通了，画面仍是平面 + 一条河流样条。

#### A3. `ui/map/globe/render/` 软光栅管线 —— **占位**（未接线死代码）

- 证据：`SoftwareRasterizer.kt`、`RenderPipeline.kt`、`IcosphereMesh.kt`、`Framebuffer.kt`、
  `BackFaceCuller.kt`、`RenderLod.kt`、`LodSelector.kt` 全仓检索，除 `render/` 包内互引外，
  无 host / pass / 壳层引用（`app/src/main` 下排除 `render/` 目录后命中数 0）。几何与光栅能力
  存在，但没接到任何上屏路径。

#### A4. `crossing/water/WaterLayerRenderer.kt` —— **真实现**

- 证据：`:50-53` 海岸线 / 河 / 湖中线 / 古河道四类水系逐条投影；`:63` 起
  `transform.project(GlobeProjection.direction(p.lat, p.lng))`；`:88-94` 按未解析标记压透明、
  按选中 id 高亮描边。是真实投影水系层，不是占位色块。

### B. 绢帛军图质感

#### B1. `crossing/shell/CrossingShell.kt`（战役军图主视图）—— **近似**

- 绢帛底：主版 `:621-622` 只有 `drawRect(Color(CrossingTokens.bgPage))` 一块纸白纯色，
  无经纬织物线、无噪点、无色差层次。
- 墨线山脉：主版 `:624-635` 地形格按 `TerrainKind` 落 `terrainShade` 纯色块，山/丘格只有
  深浅铜色填充，无墨笔等高线描边。
- 朱砂路径：主版 `routeColor`（`:1092-1097`）己方 = `brandGold` 暖金、敌方 = 石青、
  盟友 = 古铜、中立 = 灰褐；全图路线没有朱砂一档。朱砂 `textAccent` 此前只出现在降级文案
  （`:322`、`:1097` 附近的「演示降级 / 降级·绕行」文字）。
- 暖金营寨：棋子圆 + 实心子 + 辉光环（主版 MapCanvas 棋子段），渡口金柱暖金——营寨暖金
  一档**已在正确图层**，本批不动。

#### B2. `globe/host/EarthGlobePass.kt`（地球仪地表 pass）—— **近似**

- 证据：主版 `:38-39` 暗底 `drawRect(Color(GlobeTokens.textPrimary))` 纯色墨底；
  `:76-90` 势力多边形贴球壳半透明填充；无绢帛经纬/噪点，山脉无墨线勾勒。
- 旁证：`GlobeScreenHost.kt:87-88` 壳层注释自述「真实 GLES 渲染后端留后续切片，当前为
  Compose Canvas 正交投影的程序化舆图」。

### C. 星象域

#### C1. `globe/host/CosmoLayerMount.kt` + `globe/astro/layer/CosmoLayer.kt` —— **真实现**

- 证据：`:83` 回归线逐条画线；`:87` 物候前沿线；`:92-98` 直射点金点 + 双层辉光；
  `:109-116` 五方锚点；`:128` 锚点连线。降级档位 `CosmoDegrade.Level` 控隐锚点 / 隐物候线 /
  光晕单层（`:49-52`、`:69`），降在像素上可见。
- X165 赤纬双轨留档：`CosmoLayer.kt` 注释区分历算倾角 23.44° 与视觉模型矩阵 23.5°，
  回归线几何与星盘视觉矩阵各走各轨，本批不改动。

## 二、补齐说明（只补「近似 / 占位」，真实现不动）

### 1. 程序化绢帛纹理（新件 `MapSilkWeave.kt`）

- 规格锚点：R-M-114「2px noise overlay（绢帛织物）」；R-M-283 六要素之「绢帛军图」；
  用户原话「绢帛经纬纹理」。
- 实现（`app/src/main/java/io/legado/app/ui/map/MapSilkWeave.kt`，`internal object`）：
  - `drawLightSilkBase()`：纸白底 → 一层 0.30 透明绢面色差 → 7px 等距经纬细线 → 定点噪点。
  - `drawDarkSilkBase()`：墨色底 → 纸白经纬（alpha 0.035）→ 暖金细点；禁纯黑。
  - 噪点用固定种子 LCG（`1664525 / 1013904223`），不分配 `java.util.Random`；点数按屏面积
    封顶 160，跨帧位置稳定不闪。颜色全部取 `ComponentPalette` token，不内联裸 hex。
- 接入点：
  - `CrossingShell.kt` MapCanvas 底 → `MapSilkWeave.drawLightSilkBase()`。
  - `EarthGlobePass.kt` 暗底 → `MapSilkWeave.drawDarkSilkBase()`。
  - `SandboxScreen.kt` 暗底 → `MapSilkWeave.drawDarkSilkBase()`（河流贴地 pass 原样保留）。

### 2. 墨线山脉（等高线风格描边，非纯色块）

- 规格锚点：R-M-175 六色之墨灰；用户原话「墨线勾勒的山川」。
- 实现：`MapSilkWeave.drawInkRidge(topLeft, step, heavy)` 在单格内画 V 形墨笔山脊——
  左下 → 顶中 → 右下；山地 alpha 0.18、丘陵 0.10，1px 墨线。
- 接入：`CrossingShell.kt` 地形栅格循环内，`MOUNTAIN` / `HILL` 格填色之后叠山脊线；
  其余地形格不加线，避免平原糊成纸团。

### 3. 朱砂路径 + 暖金营寨

- 规格锚点：R-M-175 画板六色之首 `#C23B2E` 朱砂；用户原话「朱砂标注的路径」。
- 改动：`CrossingShell.routeColor` 己方 `OWN` 由暖金改 `textAccent` 朱砂；敌方石青、
  盟友古铜、中立灰褐不动。棋子营寨 `pieceColor` 保持暖金——路线走朱砂、营寨留暖金，
  靠色相分层，不挤在同一色里。
- 对比度：绢帛纸白底上朱砂 4.72:1（R-V-014 朱砂纸白档达标）；深底禁用朱砂条款不触发。

### 4. 3D 隆起：本批不改几何管线，取舍见第三节

## 三、3D 地形隆起方案取舍理由

### 现状结论

`TerrainGlobeView` 已是真高度场隆起（A1）；缺的是**透视投影**，不是缺隆起几何。
`SandboxScreenHost`（A2）与软光栅管线（A3）仍是占位，但本批不把它们抬成真 3D，理由如下。

### 为什么现在不在 Compose Canvas 里上真透视

1. **共用投影契约不能单边改（二阶影响最大）**：`GlobeProjectionTransform.project` 被地形网格、
   大圆路线、城池光针、地名标签、水系线、点选反投影 `unproject` 共用。透视除法 `x = f·X/Z`
   一旦只改正投影侧，点选命中反投影必须同步逆推，否则点棋子 / 点水系会错位；这是牵一发动
   全身的契约变更，需要单独切片先补反投影单测。
2. **软光栅后端未接线，不是一帧改动**：`render/` 包内 `SoftwareRasterizer` / `RenderPipeline` /
   `IcosphereMesh` / `BackFaceCuller` / LOD 选择器齐备但无宿主引用；接真 3D 后端是独立切片，
   本批范围内强行接入等于新开工一条管线。
3. **帧率账**：Compose Canvas 逐帧 CPU 三角栅格在当前 LOD 网格上已吃主线程；透视投影还要按
   深度排序三角面，荣耀 WIN 档位掉帧风险高。规格 R-M-283 要的是「3D 地形隆起」观感，隆起
   几何已在，近景透视收缩是锦上添花，不值得先付排序成本。

### 近期替代（当前已具备，不新写代码）

- **分层视差**：星空壳 → 球壳 → 地形网格 → 标注 / 光针四层各自投影与透明度，远近层次靠层间
  位移与压暗模拟。
- **明暗模拟**：`TerrainGlobeView` 逐三角晕渲系数 × 法线 Lambert 光照，坡面明暗已经承担
  立体观感；当前正交 + 明暗的组合在静态帧上识别度足够。

### 真透视最小实现留档（后续切片开工口径）

- 高程场与三角网格装配（`TerrainMeshTiling` / 晕渲表）不动；
- `project` 改透视：`x = cx + f·X/Z`、`y = cy - f·Y/Z`，`unproject` 同步逆解；
- 三角面按 `Z` 降序排序后再栅格；背面剔除沿用现有法线口径；
- 路线 / 标签 / 水系 / 点选全部走同一新投影，禁止两套投影并存。

## 四、帧说明

新件 `screenshot/src/test/java/io/legado/app/ci/screenshot/MapSandboxSnapshotPartA.kt`，
Paparazzi `NEXUS_5`，口径与 `ScreensSnapshotPartA` 一致：只灌真实控制器 / 空回调，不起
数据库订阅、不跳转页面、不触平台服务。

1. `地图主视图 绢帛底与水系`：`CrossingCampaignShell(controller = CampaignController.demo())`
   ——明绢程序化底纹、地形栅格、石青水系同框。
2. `战役路径图层 朱砂主线金营寨`：`demo()` 控制器预推 2 回合后入帧——朱砂行军主线、暖金
   营寨棋子、渡口金柱同框。
3. `3D 地形视图 底盘与回落态`：`TerrainGlobeView(TerrainTarget(34.27, 108.95, 5, "长安", worldBranch = true), onUnavailable = {})`。
   地形网格由后台 DEM 采样异步装配，静态 Paparazzi 帧不保证拍到三角面；隆起真实渲染以真机 /
   云端 CI 渲染为准，本帧锁定底盘墨绢底与视图装配契约，回落态不白屏。

## 五、二阶影响评估

- **首帧性能（绢帛程序化会不会拖慢首帧）**：不叠大图、不解码位图、不加模糊滤镜；首帧只多
  两层等距 1px 细线 + 封顶 160 个 0.9px 圆点，每帧不新建集合，LCG 定点噪点跨帧不闪。
  经纬步长 7px，在高 DPI 屏偏细，属观感档位问题，不影响帧预算；要加粗只调 `MapSilkWeave`
  内 `step` 常量。
- **路线色改朱砂的连带面**：`pieceColor` 未动，营寨仍暖金；既有单测检索无路线颜色断言
  （`CrossingShellStateTest` / `CrossingV1BaselineTest` 不钉 routeColor）；朱砂只压在纸白绢底，
  不进深墨底。
- **墨线山脊覆盖面**：仅山 / 丘格各 2 条 1px 线，平原 / 水域 / 雪地不加；格数受栅格 N 上限
  约束，不随缩放翻倍。
- **与既有纸纹件的边界**：`components/material/PaperGrain.kt` 是卡片 Modifier 颗粒平铺块
  （组合期生成位图 tile 缓存）；本件是地图域 DrawScope 经纬 + 噪点，两者作用面与生成方式
  不同，不合并、不互相调用。后续若要统一纸面颗粒口径，再单切片收口。
- **未接线软光栅代码**：本批未删 A3 那批 `render/` 类——它们是后续真 3D 后端的候选资产，
  留档不清理；删除需随后端切片一并评估。

## 六、纪律自证

- 未跑 `gradle` / `gradlew` / `javac` / `kotlinc`，编译只走云端 CI。
- 未 `checkout` / `worktree` / `merge` / `reset`；未 `rm` 跟踪文件；临时索引文件按接线
  单树口径重建（`GIT_INDEX_FILE=docs/研究/接线/工作区/idx-MP`）。
- 未动 `refs/heads/main`，未 `push`；提交只挂 main 一个父。
- 未碰 `dialog` / `list` / `bookshelf` / `search` 文件；未改 `verify.yml` / `build.gradle`。
- 未删测试、未加 `@Ignore`；新增帧只在 `screenshot/` 测试源集。
- 工作区存在并行接线的未提交改动；本提交只收录本件清单内 6 条路径，改性文件由 main 基线
  + 本批手术式补丁重建，未裹挟他人 WIP。
