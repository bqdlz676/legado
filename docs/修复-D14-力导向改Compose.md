# 修复-D14 人物关系力导向图改 Compose Canvas

- 改动文件数：7（生产 3：`app/src/main/java/io/legado/app/ui/main/RelationActivity.kt` 改写、`app/src/main/java/io/legado/app/ui/main/RelationForceModel.kt` 新增、`app/src/main/java/io/legado/app/ui/main/RelationGraphCanvas.kt` 新增；测试 2：`app/src/test/java/io/legado/app/ui/main/RelationForceModelTest.kt`、`screenshot/src/test/java/io/legado/app/ci/screenshot/RelationGraphSnapshotTest.kt`；文档 2：本报告 + `docs/锚点/D14-力导向Compose.md`）
- 判据：路线 `docs/路线-D14-力导向Compose.md` §三 五条——力模型纯 Kotlin 可测；Verlet + 阻尼 0.85；60 人上限按共现权重截断；三条交互接上；布局协程算、主线程绘。
- 门禁结论：`kotlin-syntax-lint.py` PASS（5 个 kt）；`check-test-corpus-honesty.py --changed` PASS；`check-anchor-normalize.py` PASS；`check-problem-finding.py` 本单报告 PASS（判红的 2 份为在飞他人文档，见 §六）。
- 未验证项：未编译（沙箱禁 `./gradlew` / kotlinc）、JVM 单测与 Paparazzi 帧未在沙箱实跑、未上真机；均待云端 CI `testAppDebugUnitTest` 与 `:screenshot` record 复验。
- 锚点卡：`docs/锚点/D14-力导向Compose.md`

守则回执：
- 指纹：docs/机制-总控必读.md=4321d8bda542；docs/机制-子代理必读.md=ab354b280391；docs/机制-验收代理必读.md=51472ea750a4；docs/机制-文档子代理必读.md=6dd8114a6a74
- 逐字引用 1：「不许 add/commit/push/revert/checkout——提交由总控统一做。」（`docs/机制-子代理必读.md:11`）
- 逐字引用 2：「不许跑 gradle / kotlinc / assemble。编译只在云端 CI 发生。」（`docs/机制-子代理必读.md:12`）
- 逐字引用 3：「没贴 grep 的改动视为未改。」（`docs/机制-子代理必读.md:18`）
- 适用条款：R57 一条缺陷一单（只做 D14，B30-R1/R2、B29-R1 文件未碰）；禁 git 写操作（未 add/commit/push）；禁本地编译；文件域独占；§1 证据链 grep 回证；§7.1 Kotlin 语法预检必跑；§7.4 测试断言可证伪；§7.5 新公开入口自证接线。

## 一、任务与范围

- 来源：`docs/路线-D14-力导向Compose.md`（总控派单输入附件，路线不由本单改）；`docs/问题清单.md:143` D14 行「⚠️现役违规格临时候选」。
- 缺陷：改前 `app/src/main/java/io/legado/app/ui/main/RelationActivity.kt` 持有 WebView，`loadUrl("https://appassets.androidplatform.net/assets/relation/index.html")` 加载 cytoscape 力导向，与 D14「Compose Canvas 自绘、不用 cytoscape」规格对冲。
- 范围：入口切到自研 Compose Canvas；力模型 / 切片 / 状态迁移纯 Kotlin 可测；三条交互接上；不删 `app/src/main/assets/relation/*`，留 TODO 待验收后单独提交删除（路线 §四「先接好再删旧」）。
- 不在本单：全图 / 社区发现 / 时间轴演化；人物数据层（`PersonProfile`/`PersonDirectory`/共现抽取）；D11/D13 渲染与缓存；路由 name 透传补齐（见 §六交接）。

## 二、改动清单（文件:行 + before/after）

### 2.1 `app/src/main/java/io/legado/app/ui/main/RelationForceModel.kt`（新增，287 行）

纯平台无关模型层，不引 Android / Compose 类型，JVM 可直调：

- `ForceNode`（`app/src/main/java/io/legado/app/ui/main/RelationForceModel.kt:24`）：档案字段 + 位置 / 前位置（Verlet）；`radius` 随 count 归一，dp 口径。
- `ForceLink`（`app/src/main/java/io/legado/app/ui/main/RelationForceModel.kt:43`）：共现边展示口径。
- `RelationView`（`app/src/main/java/io/legado/app/ui/main/RelationForceModel.kt:51`）：中心 + 一层节点 / 边 + 截断人数。
- `ForcePhysics`（`app/src/main/java/io/legado/app/ui/main/RelationForceModel.kt:61`）：
  - `DAMPING=0.85`（`app/src/main/java/io/legado/app/ui/main/RelationForceModel.kt:64`）、`CONVERGENCE_FRAMES=30`（`app/src/main/java/io/legado/app/ui/main/RelationForceModel.kt:67`）、`CONVERGENCE_MAX_DISPLACE_PX=0.5`（`app/src/main/java/io/legado/app/ui/main/RelationForceModel.kt:68`）、`MAX_STEPS=300`（`app/src/main/java/io/legado/app/ui/main/RelationForceModel.kt:71`）；
  - `step`（`app/src/main/java/io/legado/app/ui/main/RelationForceModel.kt:97`）：两两库仑斥力（k=2600/n 归一）+ 相连弹簧（自然长度 110px，权重高略短）+ 向心拉力；Verlet `x' = x + (x-prevX)·阻尼 + a·dt²`，位置夹出界；返回本帧最大位移；
  - `settle`（`app/src/main/java/io/legado/app/ui/main/RelationForceModel.kt:169`）：迭代到连续 30 帧小位移判收敛，撞 300 步兜底返回未收敛。
- `RelationLayerSelect`（`app/src/main/java/io/legado/app/ui/main/RelationForceModel.kt:190`）：`MAX_NODES=60`（`app/src/main/java/io/legado/app/ui/main/RelationForceModel.kt:193`）；`select`（`app/src/main/java/io/legado/app/ui/main/RelationForceModel.kt:201`）切中心 + 直连一层，中心必留、邻居按与中心连边 weight 降序截断；`switchCenter`（`app/src/main/java/io/legado/app/ui/main/RelationForceModel.kt:239`）换中心重切。
- `RelationView.initialLayout`（`app/src/main/java/io/legado/app/ui/main/RelationForceModel.kt:264`）：中心落正中、邻居绕圈均匀分布，确定性角度无随机态泄漏。

### 2.2 `app/src/main/java/io/legado/app/ui/main/RelationGraphCanvas.kt`（新增，299 行）

- `RelationGraphCanvas`（`app/src/main/java/io/legado/app/ui/main/RelationGraphCanvas.kt:53`）：吃 `RelationView`；`LaunchedEffect` 在 `Dispatchers.Default` 跑初始落环 + 收敛，位置快照回主线程重绘（路线 §三.5）；`detectTapGestures` 接单击换中心 / 双击弹卡。
- 绘制：纸白底 `InkTokens.BG_PAGE`；28 颗确定性噪点；边 `BRAND_COPPER` 细线、粗细随 weight；节点辉光 `COLOR_GLOW` + 绢帛填充 `BG_SURFACE`，中心 `BRAND_GOLD` 加粗描边、普通 `TEXT_PRIMARY` 细描边；名字标注 `nativeCanvas.drawText`，画笔跨帧复用。
- `RelationGraphSkeleton`（`app/src/main/java/io/legado/app/ui/main/RelationGraphCanvas.kt:226`，internal）：抽取等待骨架，纸白底 + 弱提示，不空屏。
- `hitNode`（`app/src/main/java/io/legado/app/ui/main/RelationGraphCanvas.kt:241`）：触点折算到逻辑坐标系后按半径 + 10dp 容错取最近命中。
- 截断角标（`app/src/main/java/io/legado/app/ui/main/RelationGraphCanvas.kt:188-191`）：`truncatedCount > 0` 时右上角标「按共现权重截断 N 人」。
- 双击气泡：复用 `PersonPopCard`（名字 / 身份·阵营 / 关系标签 / 称谓或生卒引文），「进人物详情 →」回调交宿主。

### 2.3 `app/src/main/java/io/legado/app/ui/main/RelationActivity.kt`（改写，359 行）

- before（HEAD `4493d43`）：`WebView` 字段 + `WebViewAssetLoader` + `addJavascriptInterface(PersonBridge())` + `webView.loadUrl(...)` + `evaluateJavascript` 桥。
- after：
  - `setContentView(ComposeView(this).apply { setContent { ... } })`（`app/src/main/java/io/legado/app/ui/main/RelationActivity.kt:69-82`）；空态挂 `RelationGraphSkeleton`，有数据挂 `RelationGraphCanvas`；
  - 抽取 / 缓存 / 富化链路原样保留（`buildGraph` `app/src/main/java/io/legado/app/ui/main/RelationActivity.kt:87`、`enrichGraph`、`enrichNode`、`toJson`/`graphFromJson` 缓存往返、锚点年代透传）；
  - `switchCenter`（`app/src/main/java/io/legado/app/ui/main/RelationActivity.kt:144`）：单击换中心，`RelationLayerSelect.switchCenter(lastGraph, node.id)` 重切一层；
  - `openPerson`（`app/src/main/java/io/legado/app/ui/main/RelationActivity.kt:150`）：双击进详情，沿用现役 `PersonDetailActivity` 路由口径（appearances JSONArray + personId + anchorYear/anchorLabel）；
  - 类头 TODO（`app/src/main/java/io/legado/app/ui/main/RelationActivity.kt:34-36`）：旧 WebView 资产 `assets/relation/*` 与壳代码待本链路验收通过后单独提交删除。
- 删除：WebView / WebSettings / WebChromeClient / WebResourceRequest / WebResourceResponse / WebViewAssetLoader / JavascriptInterface 全部 import 与字段；`PersonBridge` 内部类；`render(view, json)` JS 注入方法。

### 2.4 测试

- `app/src/test/java/io/legado/app/ui/main/RelationForceModelTest.kt`（新增，148 行，JVM 纯逻辑）：
  - `收敛后节点留在画布内且末步位移趋小`：6 节点环 settle 收敛，节点不出界，再步位移 < 0.5px；
  - `超上限按共现权重截断且中心保留`：中心 + 65 邻居，保留 60、截断 6，中心必留，高权重邻居保留、低权重截掉；
  - `点击换中心后旧一层收回并展开新直连一层`：A→B 换中心后 C 收回、D 展开；
  - `空图谱返回空视图不崩`。
- `screenshot/src/test/java/io/legado/app/ci/screenshot/RelationGraphSnapshotTest.kt`（新增，57 行，Paparazzi）：中心 + 六邻居一层展开态 1 帧，空回调，不起抽取 / DB / 网络。

## 三、grep 证据（回源）

入口切换证明——`RelationActivity` 无 `loadUrl` / WebView / JS 桥残留：

```
$ grep -n "loadUrl\|WebView\|evaluateJavascript\|WebViewAssetLoader\|JavascriptInterface" app/src/main/java/io/legado/app/ui/main/RelationActivity.kt
34: * TODO(D14 收口 · 先接好再删旧，路线 §四)：旧 WebView 资产 `app/src/main/assets/relation/*`
35: * （cytoscape.min.js / index.html）与 WebView 壳代码，待本 Compose 链路验收通过后，
```

代码层 `cytoscape` 引用（注释文字除外，零代码命中）：

```
$ grep -rn "cytoscape" app/src/main --include=*.kt
app/src/main/java/io/legado/app/ui/main/RelationActivity.kt:35: * （cytoscape.min.js / index.html）与 WebView 壳代码，待本 Compose 链路验收通过后，
```

资产保留（红线：本单不删 `assets/relation/*`）：

```
$ ls app/src/main/assets/relation/
cytoscape.min.js
index.html
```

新符号接线（调用方在仓内可查）：

```
$ grep -n "RelationGraphCanvas\|RelationLayerSelect" app/src/main/java/io/legado/app/ui/main/RelationActivity.kt
75:                    RelationGraphCanvas(
136:                viewState = RelationLayerSelect.select(graph, centerName)
146:        viewState = RelationLayerSelect.switchCenter(graph, node.id)
```

禁碰文件复核：B30-R1（`ui/book/toc/HighlightFragment.kt`、`TocActivity.kt`）、B30-R2/B29-R1（`ui/components/HandleFileSheet.kt`、`ui/config/sections/BackupSection.kt`、`ui/config/settings/SheetExitController.kt`）本单零改动。

## 三·补、帧预算说明（路线 §三.5）

- **布局线程**：初始落环 + 力导向收敛在 `Dispatchers.Default` 协程内迭代（`app/src/main/java/io/legado/app/ui/main/RelationGraphCanvas.kt:66-73`），不占主线程；收敛位置作为一次快照回主线程驱动重绘。
- **单帧绘制**：主线程每帧 O(n+e)，n≤60 节点圆 + ≤59 条边 + 60 条名字标注，Canvas 直绘、画笔跨帧复用、热路径不 new 对象；按复杂度推算落在 P90 ≤16ms（Debug ≤24ms）预算内，未真机采样实测。
- **收敛步数**：兜底上限 300 步（`app/src/main/java/io/legado/app/ui/main/RelationForceModel.kt:71`），达连续 30 帧位移 <0.5px 即停算；首帧到可交互的收敛段在协程完成，抽取耗时沿用现役 IO 口径；首帧 ≤300ms 为目标线，待 CI bench / 真机采样闭环。
- **静置开销**：收敛后无动画循环、无持续粒子帧，主线程不做周期性重绘。

## 四、二阶三阶影响推演

### 4.1 对 PersonSheet / 人物气泡复用

- 直接效果：双击气泡复用既有 `PersonPopCard` 组件，未新造卡片；卡片入参（身份·阵营 / 关系 / 引文）由图谱节点档案字段拼装，缺口径处兜底「同现」。
- 连带：`PersonPopCard` 目前仓内仅定义无调用方，本单是首个接线点；后续阅读页人物气泡若统一到该卡，可直接复用，不需第二套气泡。
- 三阶：D18 概念地图 / D19 人物关系全景（P-20 复用 D14 Canvas 组件）换数据不改渲染；本组件当前在 `ui.main` 包，后续入 `core:ui` 共享层属独立迁移单，本单不提前下沉。

### 4.2 对共现边数据层

- 直接效果：未动 `help.person.graph` 抽取器、`PersonProfile`/`PersonDirectory`；模型层只消费既有 `Graph`/`Node`/`Edge`。
- 连带：缓存 JSON 格式不变（`toJson`/`graphFromJson` 保留为持久层），旧落盘缓存可继续读；富化口径沿用现役 D2 覆盖规则。
- 三阶：现代文 D15 共用一套共现统计时，数据层无需为本单让步；关系标签（同现 / 敌对）本期只透传 `label`，未按阵营分色（路线 §四不动数据层）。

### 4.3 对包体预算

- 直接效果：未新增 JS 库 / 字体 / 图片资源；自研 Canvas 无第三方图库依赖进 APK。
- 连带：`cytoscape.min.js` 资产保留在包内待删（本单红线），删除单落地后包体净减该文件体积；WebView 为系统组件，不随包体计入。
- 三阶：60 人上限 + 纯浮点力学，无 native 库、无纹理 atlas，内存增量仅节点 / 边展示对象。

### 4.4 对后续 D11 渲染口径

- 直接效果：本单纯新增画布，未改阅读页 D11 既有渲染 / 缓存；Canvas 绘制口径（token 取色、画笔复用、噪点散点）与 `SkyStarSpritePainter` / `GoldParticleField` 先例同档。
- 三阶：若后续 D11 接入同款力导向组件，位置状态模型（`RelationView` + 纯函数切片）可直接搬，渲染层不绑定 Activity。

## 五、反例与边界（最强反对者视角）

1. **空图谱 / 抽不到人名**：`select` 空图返回空视图（`RelationLayerSelect.select` 空态分支）；Activity 沿用现役 Toast「没抽到稳定人名」兜底，画布骨架不空屏。
2. **书源未落盘正文**：沿用现役「先缓存几章或导入本地 TXT」长 Toast；协程 `onError` 走 `printOnDebug`，不静默崩。
3. **同名消歧失败 / 查无档案**：节点档案字段缺省留空，气泡身份行不拼假信息；详情跳转仍按姓名 + personId 主键口径，查无 personId 不塞假主键。
4. **超 60 人**：中心必留，邻居按共现权重降序截断，角标明示截断人数；不把低权重节点硬挤上屏。
5. **帧率掉线 / 低端机**：n≤60，斥力 O(n²) 两两对 ≤ 60×59/2 = 1770 对 / 步；收敛在 `Dispatchers.Default` 一次性跑完，主线程只收一次快照重绘；未做逐帧动画循环，静置后无持续 GPU 占用。低端机降级策略（粒子减半类）本期无粒子重负载，未挂。
6. **边界条件**：单节点图无斥力对，向心拉到中心；两节点弹簧 + 斥力对开；初始位置环坐标越界由 `step` 夹取兜底。

## 五·补、接手认知成本评估（规则 8）

1. **分层与职责**：`app/src/main/java/io/legado/app/ui/main/RelationForceModel.kt` 为平台无关纯 Kotlin（节点 / 边 / 视图模型、力学步进、一层切片截断、换中心迁移、初始落环），不引 Android / Compose；`app/src/main/java/io/legado/app/ui/main/RelationGraphCanvas.kt` 只做 Compose 绘制、命中检测、气泡挂载；`app/src/main/java/io/legado/app/ui/main/RelationActivity.kt` 只做抽取 / 缓存 / 富化 / 路由接线。三层单向依赖：Activity → 画布 → 模型，模型不反向引用画布。
2. **命名口径**：`ForceNode` / `ForceLink` / `RelationView` / `ForcePhysics` / `RelationLayerSelect` 五个符号即模型层全部入口；`RelationGraphCanvas` 对外只暴露一个 Composable。新接手者先读模型文件头注释与 `RelationLayerSelect` 两个纯函数即可理解状态迁移，不必先看绘制代码。
3. **现存认知成本与简化方向**：① Activity 内仍保留现役缓存 JSON 往返与富化工具函数（`app/src/main/java/io/legado/app/ui/main/RelationActivity.kt` 的 `writeGraphCache` / `readGraphCache` / `toJson` / `enrichGraph` 一带），与新模型层同文件混排；后续可把缓存序列化下沉到独立 helper，让 Activity 只剩装配。② 力常数集中在 `ForcePhysics` 对象内，调参无需散找。③ 旧 WebView 壳代码已从 Activity 清除，`app/src/main/assets/relation/*` 物理保留待验收后单独删除（本单红线），接手者勿据残留静态资源推断现役绘制路径。
4. **未引入的过度抽象**：未抽布局策略接口、未做动画状态机框架；一期一层视图直接持有 `RelationView` 不可变快照，换中心整体替换。后续若上多层展开，再在模型层补增量迁移，不在本期预埋。

## 六、交接（发现但未改的跨模块问题）

1. **路由 name 未透传（待后续单）**：`app/src/main/java/io/legado/app/ui/book/read/ink/InkActionDispatcher.kt:175-180` 的 `InkRoute.Relation` 分支装配 Intent 时未 `putExtra("name", route.name)`（路由模型 `app/src/main/java/io/legado/app/ui/book/read/ink/InkActionDispatcher.kt:173` 带 `name` 字段 <!-- 锚点校正：InkRoute.Relation 现行落在 173 行（旧 210 随重构越界） -->）。本单 Activity 已读 `intent.getStringExtra("name")` 兜底，补齐透传后人名气泡进图即立为中心；归属阅读页路由单，本单不越界改。
2. **整本 / 本章切换控件未挂（待后续单）**：现役 WebView 桥有 `toggleScope` 范围按钮；新画布 HUD 未挂对应 Compose 控件，`scopeAll` 字段保留默认整本。归属画布控件补齐单。
3. **敌对关系分色未做（规格后置）**：问题清单 D14 行提「朱砂虚线（敌对）」，路线 §三.4 只要求暖金细线；本期边色统一铜色，敌对标签透传不分红，待数据层关系类型稳定后补。
4. **Paparazzi 离线资源依赖未实证**：`PersonPopCard` 内部 `CardBase` 若直挂 `R` 资源，`:screenshot` 离线渲染可能抛 `Resources$NotFoundException`；本单未编译未出帧，待 CI record 复验，红则按 `MainShellSnapshotTest` 替身口径处理。

## 七、新发现问题

- 现役 `RelationActivity` 旧缓存 JSON 不含阵营 / 身份覆盖后的回写校验：富化后重序列化落盘，旧缓存读回仍会再富化一遍（现役口径沿用），未见数据错位；已入队观察，归属 D2 缓存收口单复核。处置状态：已入队。
- 力模型收敛常数（斥力 / 弹簧 / 向心刚度）为本单按量级标定，未真机采样调参；300 步内是否必达 30 帧小位移判据，待 CI 单测与 bench 证据闭环。处置状态：待裁（归验收 / 性能单按 CI 实测定常数）。
- 穷举面（已闭环）：已扫 WebView 残留、cytoscape 代码引用、禁碰文件改动、新符号调用方、未使用 import、Composable 作用域误用（画笔未进 DrawScope）、坐标换算方向、空态 / 单节点 / 两节点边界；未发现其余本域内未闭环项。

## 八、未验证项声明

- 未跑 `./gradlew` / kotlinc / assemble（沙箱禁编译，E8）；单测编译与执行、Paparazzi 出帧均待云端 CI。
- 收敛性 / 帧预算 P90 ≤16ms、首帧 ≤300ms 未真机采样；报告内预算为复杂度推算，非实测。
- 观感（节点排布、文字避让、气泡落点）未人眼复核，待 golden 帧入档后观感验收。
