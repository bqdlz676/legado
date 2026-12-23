# 写码 W667 · 人物图谱三包：kinship / cluster / labelrank
- 单号 W667（亲属称谓有向边／阵营聚团／标签避让引线）｜落地 2026-12-07｜仓库根 `/home/user/Doubao/chats/38454122521460994/legado`
- 缺口：`docs/清点-功能面总账-20261207复算.md`「人物」行 71/1292、「力导向图」行 64/1828（本轮补强缺口）
- 范围：仅 `core/.../core/peoplegraph/{kinship,cluster,labelrank}/`；全新建，既有件零改动；纯 JVM，禁 android/androidx/java.io/java.time/协程/日志/随机/系统钟，时刻走 `nowMs: Long` 入参。

## §1 件头结论

- 新建 15 件：main 12（三包各 4）+ test 3；既有件零改动、零判废、对照组 0。
- 断言 87 处：KinshipTest 31、ClusterTest 24、LabelrankTest 32，每包 ≥11；无 `@Ignore`、无裸 `assertNotNull` 占位。
- 三包互相 import 命中 0；无平台/androidx/ui 反向依赖；纯函数 + 不可变 data class + sealed 结论态。
- 二阶/三阶：只读快照、出参只读回执；阈值/上限/步长集中入参常量；空表、空白、NaN、非正宽高、负权重显式兜底；避让推不开只降级引线留痕，不补抖。

## §2 查重记录

- 目录/类名/符号层：`peoplegraph/{kinship,cluster,labelrank}` 新建；与 `people/dossier`、`graph/settle`、`timeline/compress`、`map3ddeepen/label`、`timeline/label` 逐包比对，无重名实现；DUP 隔离见 §DUP。
- 查重仅在新建目录与 core 指定子包内执行；未全仓扫描、未跑 git 写操作、未本地编译。

## §3 三包契约

- kinship：`KinEdge`（称谓有向边）；`KinTermRule`（异体→标准称谓归一＋亲等角色 长辈/平辈/晚辈/配偶/不详）；`KinCycleRecord`+`KinCycleDetector`（三色 DFS 环检，只记不抛，深度闸=顶点数+1）；`KinRelation`+`KinVerdict`（视图与三态结论，随 `KinProcessor` 同件：Reduced/Empty/Unacceptable）；`KinProcessor`（校验→归一→去重→互指合并→环检留痕）。
- cluster：`ClusterMember`（成员＋阵营＋坐标＋权重）；`ClusterRule`（阵营键／权重钳制／默认三轮）；`ClusterCore`+`ClusterCentroid`（种子按阵营分组，固定轮次就近分配＋重算簇心，空簇剔除）；`ClusterResult`+`ClusterVerdict`（Clustered/Empty/Unacceptable）；`ClusterProcessor`（校验→聚团→迭代→剔空簇）。
- labelrank：`LabelEntry`（标签矩形＋优先级）；`LabelRule`（AABB 重叠容差 1e-3f／优先级降序＋标识兜底／四向确定性槽位）；`LeaderTrace`（降级留痕）；`LabelPlacement`+`LabelVerdict`（Placed/Empty/Unacceptable）；`LabelProcessor`（优先级排序→原位＋四向试位→重叠必降级引线）。

## §4 测试清单

- KinshipTest（31）：空态原因码；空白称谓／负权重／空白标识拒绝；异体归一；亲等四分支；未收录回落不详；互指合并双向；双向环 depth2 留痕；自环 depth1；去重权重累加篇目并集；确定性排序；占位符；两次一致。
- ClusterTest（24）：空态原因码；空白阵营／负权重／NaN 拒绝；同阵营簇心平均；两阵营排序；迭代轮次登记；负轮次回落默认；零权不剔；加权平均验算；成员保序；空簇剔除记零；两次一致。
- LabelrankTest（32）：空态原因码；空文案／非正宽高／NaN 拒绝；原位不降级；高优保留低优避让上方；五向全堵降级引线；优先级与字典序排序；AABB 夹逼；时刻回写；标识排序出参；非降级锚点；两次一致；留痕一一对应。

## §DUP 同名符号 FQN 隔离

- DUP-1：旧 `people.dossier.relation.RelationEdge/RelationRule/RelationReducer/RelationVerdict`；新件 `…peoplegraph.kinship.*`（KinEdge/KinTermRule/KinProcessor/KinVerdict）包名＋类名两层隔离，互不 import。
- DUP-2：旧 `timeline.compress.ClusterBudget/ClusterResult/Clusterizer`、`novelty.curio.alias.AliasCluster`；新件 `…peoplegraph.cluster.*`（ClusterMember/ClusterRule/ClusterCore/ClusterProcessor/ClusterResult）隔离；ClusterResult 简单名与 timeline.compress 重复，FQN 隔离。
- DUP-3：旧 `map3ddeepen.label.LabelAvoider/LabelSlot/MapLabelCandidate/MapLabelOutcome`、`timeline.label.LabelPlacer/LabelResult/LabelSpec/LabelMetrics`、`globe.MapLabelLayout/MapLabelPlacement`、`text.layout.annotate.MarginLeader`；新件 `…peoplegraph.labelrank.*` 隔离，互不引用。
- DUP-4：旧 `graph.settle.{force,collide,stop}.Trace` 三包同名留痕；新件留痕更名 `LeaderTrace`，不沿用 Trace 简单名。

---
RECEIPT: W667 | 新建 15 | 测试 87 断言 | 判废 0 | 对照组 0
CI: 未跑（禁本地编译/gradlew/gradle/javac/kotlinc，单测未 JVM 实跑，待云端 green-next）
OUT: 无 APK（本单纯计算件，不出包）
