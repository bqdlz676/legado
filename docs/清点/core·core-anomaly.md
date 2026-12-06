# core / core/anomaly 类清单（机检）

类 7 个，跨文件 5 个，其中简单类名在他处另有同名 0 个。

- `AnomalyDirector` object，`core/anomaly/AnomalyDirector.kt:29`，文件 436 行 —— 天文学异象「演出编排（时间轴关键帧）与结束复位」纯 JVM 内核件（W253）。 归属理由：本件只做「异象类型 + 历表天体坐标 + 天空窗
- `AnomalyLexiconContract` interface，`core/anomaly/AnomalyLexicon.kt:24`，文件 451 行 —— 古代文学天象异象「词表 + 事件裁决」内核（纯 JVM、纯函数、确定性，零平台依赖）。 ## 职责边界（与既有  在飞内核的分工） 本件只做
- `AnomalyPlanetWireArbiterContract` interface，`core/anomaly/AnomalyPlanetWireArbiter.kt:37`，文件 539 行 —— 地球引擎柱收口件 · 天象异象「接线星球」裁决内核（纯 JVM 纯函数，零平台依赖）。 ## 职责边界（只做接线裁决，不重做判定、不画像素）
- `AnomalyPlanetWireArbiter` object，`core/anomaly/AnomalyPlanetWireArbiter.kt:534`，文件 539 行 —— 接线裁决门面（归功能侧）：规则收口在 [AnomalyPlanetWireArbiterContract.Contract]，本对象只做转发
- `AnomalySourceIndex` object，`core/anomaly/AnomalySourceIndex.kt:31`，文件 359 行 —— 天象异象「史源索引与双向检索」内核（纯 JVM、纯函数、确定性，零平台依赖）。 ## 职责边界（与 W251 [AnomalyLexicon
- `AnomalyWitnessJudgeContract` interface，`core/anomaly/AnomalyWitnessJudge.kt:13`，文件 454 行 —— 天文学异象「成立判定与强度裁决」纯 JVM 内核（W255，天象异象演化链第三层）。 给定历表快照裁决异象是否成立、强到何种程度：seale
- `AnomalyWitnessJudge` object，`core/anomaly/AnomalyWitnessJudge.kt:449`，文件 454 行 —— 判定门面（归功能侧）：规则收口在 [Contract]，本对象只做转发，纯函数无附加状态。 *
