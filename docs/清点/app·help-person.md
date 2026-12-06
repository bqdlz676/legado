# app / help/person 类清单（机检）

类 16 个，跨文件 12 个，其中简单类名在他处另有同名 3 个。

- `AppearanceRecord` data class，`help/person/AppearanceRecord.kt:14`，文件 58 行 —— 整本出场记录（设计规格 §2.3 person_chapter_event 逐章出场表）。 一条记录 = 某人物在某书某章的一次出场：章节序
- `AppearanceTable` internal object，`help/person/AppearanceTable.kt:27`，文件 480 行 —— 人物出场表（整本出场持久化表 + 三级容量裁剪 + 空标题归一 + 落盘回填）。 拆分动因（Q-781）：原 [PersonDirector
- `NameVariantKey` object，`help/person/NameVariantKey.kt:24`，文件 121 行 —— 人物姓名变体归一工具（Q-841）：只用于**比对  去重**，绝不改写上屏原文。 背景：人物「本名  别名  字号  封号」上屏此前是严格
- `PersonAssets` object，`help/person/PersonAssets.kt:22`，文件 295 行 —— person 资产解析层（交接清单 #17：旧 relation 资产经 [PersonDirectory.register] 扩展点回填）
- `PersonDirectory` internal object，`help/person/PersonDirectory.kt:27`，文件 575 行 —— 人物档案目录：别名归并索引 + 同名分组消歧 + 种子档案 + 外部（CBDB）注册扩展点。 职责边界（模块 D2）： - 只做「称呼 → 
- `PersonDupRow` data class，`help/person/PersonDupRow.kt:11`，文件 38 行 —— 同名分组行（assetsperson_dup.txt 灌入，设计规格 §2.1 同名消歧）。 CBDB 里「丁佑」有两人（唐 749–801
- `PersonPinyin` object，`help/person/PersonPinyin.kt:13`，文件 97 行 —— 人名专用异读拼音层（规格切片-02 §6 人名注音；历史附件「人名中的多音字有很高概率读错」）。 字库给的是单字常用音，人名里会错读：郦食其
- `PersonProfile` data class，`help/person/PersonProfile.kt:38`，文件 122 行 —— 人物档案（规格切片-02 §3 人名行 + §升格段「点进去看到本名  字  号  封号  生卒  一件最出名的事」）。 古书里同一个人换着
- `PersonSource` sealed class，`help/person/PersonSource.kt:13`，文件 28 行 ⚠同名2处 —— 人物档案出处标注（规格切片-02 §升格段「数据可信 = 命」）。 每条人物记录必须带来源与版本： - [Cbdb]：Harvard CBD
- `ConfidenceTier` enum class，`help/person/PersonTier.kt:19`，文件 59 行 ⚠同名2处 —— 人物置信分层（规格设计规格 §2.1 + 历史附件 §2.1 人物系统）： | 层 | 来源 | 质量 | 用途 | |---|---|--
- `Appearance` data class，`help/person/graph/GraphModels.kt:12`，文件 66 行 ⚠同名2处 —— 一次出场：所属章节标题 + 正文截取段。 *
- `Node` data class，`help/person/graph/GraphModels.kt:26`，文件 66 行 —— 图谱节点。 @param faction 阵营  国别，D2 无载时由国号前缀规则兜底 @param appearances 出场段落（抽取
- `Edge` data class，`help/person/graph/GraphModels.kt:38`，文件 66 行 —— 共现边：sourcetarget 为节点 id，weight 为同段次数，chapters 为共现章节。 *
- `Graph` data class，`help/person/graph/GraphModels.kt:47`，文件 66 行 —— 整张关系图：节点 + 边 + 来源书名。 *
- `CoPresent` data class，`help/person/graph/GraphModels.kt:58`，文件 66 行 —— 同场人物快照：供半屏 Sheet「同场」清单使用。 @param personId 人物主键；气泡跳转通道携带用，关系图抽取侧无主键上下文时
- `PersonGraphExtractor` object，`help/person/graph/PersonGraphExtractor.kt:23`，文件 434 行 —— 文本 → 人物关系图（D2 支撑版）。 产线沿用旧抽取器：规则给候选 → 共现边（谁与谁、几次、哪章）+ 出场段落列表； 共现以「段」为单位
