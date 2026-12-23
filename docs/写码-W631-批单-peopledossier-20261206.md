# 写码 W631 · 人物纯计算件批单（档案 / 同名消歧 / 关系归约）

> 批号 W631；缺口出处 `docs/清点-功能面总账-20261207复算.md`「人物」行（旧 71 / 新 1292，本轮无新包）。
> 纯 JVM：禁 android/androidx/java.io/java.time/kotlinx/日志/随机/系统钟，时间走 `nowMs: Long`；测试只用 org.junit。

## 1 产出

新建 15 件（12 main + 3 test），main 落 `core/src/main/java/io/legado/app/core/people/dossier/`，test 落 `core/src/test/java/io/legado/app/core/people/dossier/`。

- profile 包：`ProfileRawRecord.kt`(26) 原始记录；`DossierProfile.kt`(47) 归一视图＋三态结论；`ProfileRule.kt`(84) 字段键／不详兜底／年份解析／字号拆分；`ProfileProcessor.kt`(76) 校验归一入口。
- disambig 包：`DisambigCandidate.kt`(22) 候选；`DisambigWeights.kt`(41) 权重门槛；`DisambigScorer.kt`(104) 朝代＋事迹＋来源打分排序；`DisambigProcessor.kt`(81) 三道闸裁决＋存疑留证。
- relation 包：`RelationEdge.kt`(22) 有向边；`RelationRule.kt`(31) 去重键／互指判定／聚合键；`RelationGraph.kt`(45) 归约视图＋三态结论；`RelationReducer.kt`(131) 去重→互指合并→跨书聚合。
- 测试：`ProfileTest.kt`(172，45 断言)、`DisambigTest.kt`(185，30 断言)、`RelationTest.kt`(201，33 断言)；合计 108 断言，每包 ≥11。

## 2 判据锚点

- 档案校验／不详兜底：入口 `ProfileProcessor.kt:18`；兜底标签 `ProfileRule.kt:30`；年份解析 `ProfileRule.kt:63`；字号拆分 `ProfileRule.kt:49`；越界拦 `ProfileProcessor.kt:37,42`；生卒互斥拦 `ProfileProcessor.kt:46`。
- 同名消歧：单项打分 `DisambigScorer.kt:43`；排序 `DisambigScorer.kt:98`；裁决入口 `DisambigProcessor.kt:41`；决胜线 `DisambigWeights.kt:34`；孤证门槛 `DisambigWeights.kt:40`；存疑留证 `DisambigProcessor.kt:15`。
- 关系归约：入口 `RelationReducer.kt:13`；有向去重 `RelationReducer.kt:24-44`；互指合并 `RelationReducer.kt:46-64`；跨书聚合 `RelationReducer.kt:74-84`；空态码 `RelationRule.kt:9`，空态结论 `RelationReducer.kt:15`。

## 3 DUP 同名符号隔离

- DUP-1：旧 `core.recommend.score.RecommendationScorer` 嵌套 `ScoreWeights`；新件更名 `DisambigWeights`，FQN `...people.dossier.disambig` 隔离，旧件未改。
- DUP-2：旧嵌套 `ScoredCandidate`；新件更名 `DisambigScored`，包名＋类名两层隔离。
- DUP-3：core 注释提及 app 侧 `PersonProfileMerge.kt`；新件输出模型更名 `DossierProfile`，core 内无同名符号。

## 4 未验证项与交接

- 编译与单测未执行（本地禁编译），待云端 CI；测试框架 org.junit 已核，导入仅断言静态方法。
- 未跑 orphan 闸／line-budget 闸（按提速约定）；12 main 件无任何 import，纯 Kotlin stdlib。
- 交接：接线层按 `nowMs: Long` 透传登记时间戳；跨书同名归并口径待人物面板接线时联调。

RECEIPT: W631 | 新建 15 | 测试 108 断言 | 判废 0 | 对照组 0
CI: 待云端（本地禁编译；纯净度 ✓ 12 件无平台／ui 反向依赖；语法闸 PASS 15 件）
OUT: docs/写码-W631-批单-peopledossier-20261206.md
