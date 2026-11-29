# 锚点卡 · D14 人物关系力导向图改 Compose Canvas

> 用途：D14 写码单开工依据。规格路线由总控出（`docs/路线-D14-力导向Compose.md`），本卡只回源摘录参数与可测判据，不改路线。

## 一、事实锚点

- 现役违规格实现：`app/src/main/java/io/legado/app/ui/main/RelationActivity.kt`（WebView 壳）+ `app/src/main/assets/relation/index.html` + `app/src/main/assets/relation/cytoscape.min.js`；路线 §一 决策：自研 Compose Canvas 力导向，不引第三方图库，不复用 WebView；一期只做「当前人物 + 直连一层」。
- 数据源不动：共现边抽取 / 人物目录仍走 `io.legado.app.help.person.graph`（`Graph`/`Node`/`Edge`/`PersonGraphExtractor`）与 D2 `PersonProfile`；本层只切展示子集。
- 视觉只取既有 token：`io.legado.app.ui.book.read.ink.InkTokens`（12 色冻结名）；禁新造色值。
- 既有气泡口径：`io.legado.app.ui.card.PersonPopCard`（名字 / 国别封号 / 关系 / 引文 / 进人物详情入口）。
- 截图基建：`:screenshot` 模块 Paparazzi，包 `io.legado.app.ci.screenshot`，帧名 `包_类_方法.png`。

## 二、参数表（路线 §三 逐字口径）

- 力模型：斥力（库仑，k 按节点数归一）+ 弹簧（自然长度按共现权重收缩：weight 高的边自然长度略短）+ 向心（防飞散）；O(n²)，n<60。〔R4 口径回写：原写「随度归一」，最终按 weight 收缩，理由见 `docs/修复-D14-验收缺陷修复-2026-11-29.md` §R4。〕
- 积分：Verlet + 阻尼 0.85；连续 30 帧位移 < 0.5px 判收敛，停计算只重绘。
- 节点上限 60；超限按共现权重（边 weight 降序）截断，角标说明截断人数。
- 帧预算：P90 ≤ 16ms（Debug ≤ 24ms）；首帧到可交互 ≤ 300ms；布局在主线程外协程，绘制在主线程。
- 交互三条：① 点节点 → 成新中心、旧节点收回、新展开一层；② 双击节点 → 弹人物半屏（复用 PersonPopCard 口径）；③ 截断角标说明。

## 三、可测判据

- P1 力模型收敛：纯函数步进至收敛；收敛后节点不出界、再步位移 < 0.5px（JVM 单测）。
- P2 截断规则：候选 > 60 时保留中心 + 权重最高 59 邻居；截断数 = 候选 − 保留；中心必留（JVM 单测）。
- P3 状态迁移：单击非中心节点 → 新中心 = 该节点；旧一层中不属新直连的节点收回；新直连节点展开（JVM 单测）。
- P4 golden 截图 1 张：一层展开态，落 `:screenshot` 快照包。
- P5 入口切换：`RelationActivity` 不再 `loadUrl` / 不持有 WebView；代码层 `cytoscape` 引用归零（assets 物理文件本单不删）。

## 四、边界（路线 §四）

- 不做全图、不做社区发现、不做时间轴演化；不动人物数据层；不清 WebView 资产（验收通过后单独提交删）；不顺手改 D11/D13 渲染与缓存。
- 空图谱 / 无正文 / 抽不到人名：沿用现役 Toast 兜底，不留空白态崩溃。

## 五、验收

独立验收代理逐条对照 P1–P5 与本卡回源锚点；编译 / 单测真跑在云端 CI，沙箱不编译。
