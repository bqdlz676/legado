# 马克思（D18）条目数据 · 来源与许可说明

> 合规口径（备案 :955-961 逐字）：「Marx/Engels 著作公版 + 中文译本（中央编译局）+ Marxists Internet Archive + Wikidata（CC0）+ Wikipedia（CC BY-SA 标注）」；
> 「只用公开出版物 + 公版信息 + 标注出处，不用内部/涉密数据」。
> 取用日期：2026-12-02。取源快照：`data_scripts/_cache/marx-20261202/`。

## 一、登记来源（每条 data 的 source 字段均可回此表）

### 源 S1：DBpedia 实体条目（Karl_Marx / Friedrich_Engels / 城市实体）
- 许可：`DBPEDIA-BYSA` —— DBpedia 抽取自 Wikipedia 的结构化事实，CC BY-SA 3.0；app 侧署名使用
- 开源包收录：禁入（编译局/人民出版社译本与 BY-SA 事实不进 luowen-data）
- 取用日期：2026-12-02
- 出处/URL：https://dbpedia.org/data/Karl_Marx.json ; https://dbpedia.org/data/Friedrich_Engels.json ; https://dbpedia.org/sparql
- 取用范围：生卒日期与地点、教育经历、学位/导师、政党归属、配偶、概念名词、城市经纬度；只取结构化事实，不复制 Wikipedia 正文
- 仓内快照：data_scripts/_cache/marx-20261202/dbp_persons_facts.json ; dbp_coords.json

### 源 S2a：仓外既存选读件 makesi.txt（人民出版社通行译本选段）
- 许可：`TRANSLATION-CPC-PENDING` —— 中文译文（中央编译局/人民出版社通行译本选段）；译本版权状态待复核，原著为公版
- 开源包收录：禁入（编译局/人民出版社译本与 BY-SA 事实不进 luowen-data）
- 取用日期：2026-12-02
- 出处/URL：仓内快照：data_scripts/_cache/marx-20261202/src_makesi.txt（原文件位于并行 LlmApp 资产目录）
- 取用范围：著作篇名、原著年代、概念中文摘录；译文依据人民出版社通行译本，原著作者作品为公版

### 源 S2b：仓外既存选读件 cn_makesi_x.txt（中央编译局通行译本选段）
- 许可：`TRANSLATION-CPC-PENDING` —— 中文译文（中央编译局/人民出版社通行译本选段）；译本版权状态待复核，原著为公版
- 开源包收录：禁入（编译局/人民出版社译本与 BY-SA 事实不进 luowen-data）
- 取用日期：2026-12-02
- 出处/URL：仓内快照：data_scripts/_cache/marx-20261202/src_cn_makesi_x.txt
- 取用范围：《1844 年经济学哲学手稿》《资本论》第二/三卷选段与章次；原著公版

### 源 S2c：仓外既存选读件 cn_makesi_zz.txt（中央编译局通行译本选段）
- 许可：`TRANSLATION-CPC-PENDING` —— 中文译文（中央编译局/人民出版社通行译本选段）；译本版权状态待复核，原著为公版
- 开源包收录：禁入（编译局/人民出版社译本与 BY-SA 事实不进 luowen-data）
- 取用日期：2026-12-02
- 出处/URL：仓内快照：data_scripts/_cache/marx-20261202/src_cn_makesi_zz.txt
- 取用范围：《共产党宣言》《德意志意识形态·费尔巴哈》《哥达纲领批判》《社会主义从空想到科学的发展》选段；原著公版

### 源 S3：仓内既有世界地名坐标表 world_place.txt（D3 地名层）
- 许可：`GEO-FACT` —— 仓内既有世界地名坐标表（D3 地名层）事实坐标；今址概位
- 开源包收录：禁入（编译局/人民出版社译本与 BY-SA 事实不进 luowen-data）
- 取用日期：2026-12-02
- 出处/URL：app/src/main/assets/world_place.txt
- 取用范围：巴黎等 DBpedia 缺坐标城市的今址概位；精度到城市级

### 源 S4：仓内规格/流水登记锚点
- 许可：`SPEC-ANCHOR` —— 仓内规格/流水登记锚点（非外部事实源；仅作流程锚点，不替代史实出处）
- 开源包收录：禁入（编译局/人民出版社译本与 BY-SA 事实不进 luowen-data）
- 取用日期：2026-12-02
- 出处/URL：docs/流水-2026-11-24-15点后-逐字.md:320,:322；落文-全规格备案-含凭据.md:720,:955-961
- 取用范围：专题内已登记的事件/城市锚点；非外部史实出处，涉具体年份仍以 S1/S2 为准

## 二、未取到的源（本轮不可达，相关条目已入 unresolved）

| 源 | 状态 | 拟取用范围 |
| --- | --- | --- |
| Marxists Internet Archive（marxists.org） | 不可达（000） | 公版原文与英译对照 |
| Wikidata（wikidata.org） | 不可达（000） | CC0 事实层 |
| Wikisource | 不可达（000） | 原著德/英公版文本 |
| Project Gutenberg | 阻断（503） | 公版原文 |
| Archive.org | 不可达（000） | 公版存档 |
| QLever 镜像（qlever.dev） | 实体陈旧/Q 号错位，弃用 | — |

## 三、许可分层统计

逐条 license 分布见 `topic_marx_manifest.json` 的 `licenseDistribution`。

## 四、未解清单

共 24 条，逐条见 `marx_unresolved.tsv`；取不到的条目不入库、不凭记忆补。
