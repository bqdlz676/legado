# 实现报告 · D16 神仙库 C/D 七条骨架数据填实（deity-40…46）

> 三段锚点（收口补登）：选型：docs/验收-选型-D16-契约层.md；验收：docs/验收-D16-十七类注册.md；规格：docs/落文-规格切片/（该功能按 F-73 退回设计段重设，规格以切片目录当期版本为准）。


> 锚点卡：docs/锚点/D16-名物库.md（2026-11-29 收口补录：原报告缺锚点卡引用，按 ⑲/㊽ 回填，不改正文语义）。

> 开工基线：任务书指定 HEAD `c9ac3c2`（main）；工作区期间他人提交推进至 `4abc6c8`，本单未做任何 git 写操作（无 add/commit/push/checkout/revert）。
> 改动文件域：仅 `ArtifactSeedTable.kt` 的 deity-40…46 七条与必要 deity 测试断言；未碰其他主代码、未碰他人未提交改动。

## 守则回执（2026-11-29 收口补录）

- 指纹：`docs/机制-子代理必读.md=ab354b280391`；`docs/机制-总控必读.md=4321d8bda542`；`docs/落文-规矩总纲.md=6c4eaabada79`（sha256 前 12 位，本轮实算）。
- 逐字引用 1：「不要通读全仓、不要通读总纲，不要自己"顺便"扩大范围。」（docs/机制-子代理必读.md:3）
- 逐字引用 2：「**禁本地编译**：不许跑 gradle / kotlinc / assemble。编译只在云端 CI 发生。」（docs/机制-子代理必读.md:12）
- 逐字引用 3：「**文件域独占**：只碰任务书白名单里的文件；工作区里别人未提交的改动（`git status` 里不是你的）**不许删、不许改、不许提交**。」（docs/机制-子代理必读.md:13）
- 适用条款：守则回执（报告头带必读指纹与三条逐字引用）；文件域独占（仅改 ArtifactSeedTable.kt 七条与 deity 测试）；未验证项声明（沙箱禁编译，编译面待 CI）。

## 一、任务与范围

1. 只填实 `app/src/main/java/io/legado/app/help/artifact/seed/ArtifactSeedTable.kt` 中 deity-40…46 七条的可回源事实（body/detail/duty/source/originCitation/sourceAnchor/licenseRegistered/tier）。
2. 引文逐字取自 `docs/数据-D16-CDs七条外部回源.md`、`docs/数据-D16-CDs外部典籍许可补登单.md` 指认段落；不自行摘要、不补现代转录正文。
3. 许可闸口径（补登单 §一三档定义）：「公版」须版本复核通过、平台署名义务确认后才可登记入库；「公版（文本）；在线转录版本待核」属未闭环，`licenseRegistered` 仍为 false。
4. 待核源 S-07《风俗通义》、S-13《三官经》、S-14《北斗经》不得写成已登记，不得用其现代转录补正文；S-11《搜神记》史源边界待裁，同样未闭环。
5. 红线：deity 数据块（deity-01…46 文本字段）对「吉凶/宜忌/祈福/供奉/灵验/占验/现役宗教/封神/保佑/显灵/降祸/香火/赐福/禳祷/签运」0 命中；「国殇/礼魂/八仙/二十八宿神」为允许内容，未删改、未标禁用。

## 二、改动清单（文件:行 + before/after）

### 2.1 种子表 `app/src/main/java/io/legado/app/help/artifact/seed/ArtifactSeedTable.kt`

- 文件头注释（18–21 行）：C/D 口径由「7 条库内无正文留空」改为「六条定位公版文本回填史源句、转录待核 license 仍 false；土地 S-11 待核留骨架」。
- C 组分组注释（1030 行）、D 组分组注释（1080 行）：同步改为回填后口径。

逐条落点（行号为本单改后工作区行号）：

1. **deity-40 天官**（taoist，S-05）
   - id/名/type：1032 行，未改 id 与体系。
   - body：1034 行。after：`《三国志》卷八《张鲁传》裴注引鱼豢《典略》：「作三通，其一上之天，著山上，其一埋之地，其一沉之水，谓之三官手书。」`（补登单 S-05 原文一句，回源报告 docs/数据-D16-CDs七条外部回源.md:39）。
   - detail：1035 行。东汉末五斗米道三官手书祭仪三通分属天/地/水；尚未人格化为天官大帝；人格神名号与定型职司出自晚出《三官经》（S-13，待核，不录）；与《周礼》天官官制同名异轨。
   - duty：1038 行。`史源未载：《典略》仅记三官手书祭仪，人格神定型职司待道藏本复核（S-13 待核）`。
   - source/originCitation：1036 / 1039 行，`《三国志》卷八《张鲁传》裴注引鱼豢《典略》` / `《三国志》卷八《张鲁传》裴注引《典略》`。
   - sourceAnchor：1039 行 `S-05`；licenseRegistered：1039 行 `false`；tier：1041 行 `L3`；relations：1040 行保留既有消歧注记。

2. **deity-41 地官**（taoist，S-05）
   - id/名/type：1044 行。
   - body：1046 行，同 S-05 三官手书句（三官共用同一史源锚点，补登单 S-05 对应条目）。
   - detail：1047 行。三通之一埋于地；尚未人格化为地官大帝；定型职司待 S-13；与《周礼》地官司徒同名异轨。
   - duty：1050 行，`史源未载：《典略》仅记三官手书祭仪，人格神定型职司待道藏本复核（S-13 待核）`。
   - source/originCitation/anchor：1048 / 1051 行；anchor `S-05`；licenseRegistered `false`；tier：1053 行 `L3`；relations：1052 行保留。

3. **deity-42 水官**（taoist，S-05）
   - id/名/type：1056 行。
   - body：1058 行，同 S-05 三官手书句。
   - detail：1059 行。三通之一沉于水；尚未人格化为水官大帝；定型职司待 S-13；库内「水官」为职官称谓，与《左传》水正玄冥分立。
   - duty：1062 行，`史源未载：《典略》仅记三官手书祭仪，人格神定型职司待道藏本复核（S-13 待核）`。
   - source/originCitation/anchor：1060 / 1063 行；anchor `S-05`；licenseRegistered `false`；tier：1065 行 `L3`；relations：1064 行保留。

4. **deity-43 北斗星君**（taoist，S-12）
   - id/名/type：1068 行；aliases `七星` 保留。
   - body：1070 行。`《史记》卷二十七《天官书》：「北斗七星，所谓旋玑玉衡，以齐七政。……斗为帝车，运于中央，临制四乡，分阴阳，建四时，均五行，移节度，定诸纪，皆系于斗。」`（补登单 S-12 原文一句，回源报告 docs/数据-D16-CDs七条外部回源.md:93）。
   - detail：1071 行。仅录星名与星象句，不支撑星君神格；七星君名号定型于《北斗经》（S-14，待核，不录）；与 astronomy 星宿条目显式切分，拆分待二期裁决。
   - duty：1074 行，`史源未载：《史记·天官书》仅录星名星象，星君神格职司待道藏本复核（S-14 待核）`。
   - source/originCitation/anchor：1072 / 1075 行；anchor `S-12`；licenseRegistered `false`；tier：1077 行 `L3`；relations：1076 行保留。

5. **deity-44 城隍**（folk，S-06）
   - id/名/type：1082 行。
   - body：1084 行。`《北齐书》卷二十《慕容俨传》：「城中先有神祠一所，俗號城隍神，公私每有祈禱。」`（补登单 S-06 原文一句，回源报告 docs/数据-D16-CDs七条外部回源.md:112；字形照录台账繁体）。
   - detail：1085 行。证北齐时郢城已有「城隍神」俗号神祠；围城祷神、风浪漂断荻洪及「冥祐」「神助」等应验叙事不录；「城池守护神」定型职司无对应句，待后续补核；与《庄子》城壕/城池义消歧。
   - duty：1088 行，`史源未载：已核公版史文仅记城隍神俗号神祠，城池守护神定型职司待后续史源补核`。
   - source/originCitation/anchor：1086 / 1089 行；anchor `S-06`；licenseRegistered `false`；tier：1091 行 `L3`；relations：1090 行保留。

6. **deity-45 土地**（folk，S-11 待核，留骨架）
   - id/名/type：1094 行。
   - body：1096 行，空串；detail：1097 行，空串。S-11 史源边界（蒋子文是否即后世民间土地小神）待规格按红线 6.2-4 裁决，裁决前只作线索登记，不进全量数据。
   - duty：1100 行，`史源未载：S-11 史源边界待规格裁决，裁决前只作线索登记`（不留空串，标注未载原因）。
   - source：1098 行，线索标注 `外部公版引入（S-11《搜神记》卷五蒋子文条，史源边界待裁，裁决前只作线索登记）`；originCitation：1101 行空串；sourceAnchor：1101 行 `null`；licenseRegistered：1101 行 `false`；tier：1103 行 `L3`；disambiguation：1102 行保留与社神分立注记。

7. **deity-46 神荼郁垒**（folk，S-08/S-09/S-10 三源互证；S-07 待核未采）
   - id/名/type：1106 行；aliases `神荼`、`郁垒` 保留。
   - body：1108 行。《论衡·订鬼》引古本《山海经》度朔山二神人段（补登单 S-08 原文一句，回源报告 docs/数据-D16-CDs七条外部回源.md:155）+《荆楚岁时记》「绘二神贴户左右，左神荼，右郁垒，俗谓之门神。」（补登单 S-10 原文一句，回源报告 docs/数据-D16-CDs七条外部回源.md:158）。
   - detail：1109 行。二神人阅领万鬼、执恶害之鬼以苇索食虎；佚文转引口径（古本《山海经》佚文，转引自《论衡·订鬼》《后汉书·礼仪志》刘昭注，今本无此段，不标今本篇目）；《后汉书》刘昭注引名作「郁櫑」异文并列。
   - duty：1112 行，`主阅领万鬼；门户画像二神，左神荼，右郁垒`（据 S-08/S-10 原文职能，中性史源表述）。
   - source/originCitation：1110 / 1113 行；anchor：1113 行 `S-08；S-09；S-10`；licenseRegistered：1113 行 `false`；variantNote：1114 行佚文转引与异文注记；tier：1115 行 `L2`。

### 2.2 测试 `app/src/test/java/io/legado/app/help/artifact/registry/ArtifactRegistryTest.kt`

- 122–164 行：原「C/D 七条骨架全空 / L3 / false / null」断言重写为新契约：
  - 七条 `licenseRegistered` 均 false、`duty` 均非空（129–132 行）。
  - 六条回填 body/detail 非空、锚点逐条等于 S 编号（135–148 行）。
  - 40/41/42/43/44/45 duty 以「史源未载」开头；46 duty 非空（150–153 行）。
  - tier：46 为 L2，其余六条为 L3（155–158 行）。
  - 45 body/detail 空、anchor null（161–164 行）。
- 177–195 行：新增 `deity数据块禁词零命中红线扫描`，遍历 46 条文本字段对 15 个禁词逐条 `assertFalse`。

### 2.3 测试 `app/src/test/java/io/legado/app/help/artifact/provider/RegistryEntityProviderTest.kt`

- 225–233 行：骨架兜底示例由「天官 / 城隍」改为「土地」（deity-45 为唯一仍留骨架条目）；断言气泡 body 兜底到 headline 或 name，不出空气泡。

## 三、grep 回证（真实输出）

1. deity id 计数：`grep -c 'id = "deity-' ArtifactSeedTable.kt` → `46`。
2. 四组 type 计数：`grep -o 'type = "[a-z_]*"' ... | sort | uniq -c` → `state_cult 27 / myth 12 / taoist 4 / folk 3`，与基线 27/12/4/3 一致。
3. 许可闸：`grep -n 'licenseRegistered = true' ArtifactSeedTable.kt` → 无输出（exit=1），全表无 true。
4. 六条外部锚点：
   - 1039 / 1051 / 1063 行 `sourceAnchor = "S-05", licenseRegistered = false`
   - 1075 行 `sourceAnchor = "S-12", licenseRegistered = false`
   - 1089 行 `sourceAnchor = "S-06", licenseRegistered = false`
   - 1113 行 `sourceAnchor = "S-08；S-09；S-10", licenseRegistered = false`
   - 1101 行（deity-45）`sourceAnchor = null, licenseRegistered = false`
5. 七条 duty 均非空（1038/1050/1062/1074/1088/1100/1112 行）；其中六条以「史源未载」开头，46 为文献职司句。
6. 禁词扫描（deity 块 567–1118 行）：`sed -n '567,1118p' ... | grep -nE '吉凶|宜忌|祈福|供奉|灵验|占验|现役宗教|封神|保佑|显灵|降祸|香火|赐福|禳祷|签运'` → 无输出（exit=1，0 命中）。
7. 允许词复核：同区间 `grep -nE '国殇|礼魂|八仙|二十八宿神'` → 无命中（本单七条未涉及，未删改、未标禁用）。
8. 语法预检：`python3 data_scripts/kotlin-syntax-lint.py` 对种子表、ArtifactRegistryTest、RegistryEntityProviderTest 三文件均 `KOTLIN-LINT: PASS`。
9. 本单三文件 `git diff --stat`：ArtifactSeedTable.kt 91 行改动；RegistryEntityProviderTest.kt 13 行；ArtifactRegistryTest.kt 74 行；合计 116 insertions / 62 deletions（含注释与断言重写）。

## 四、二阶三阶影响 / 反例边界 / 认知成本

### 4.1 二阶三阶影响

1. 直接效果：六条回填条目气泡 body 不再走 headline 兜底；Provider 装配链（`RegistryEntityProvider.buildContent` 117 行 fallback）未改，空 body 兜底逻辑对 45 仍生效。
2. 连带接口：`licenseRegistered` 供闭环路由 / 许可页读取；七条维持 false，非闭环条目不出「观」反跳（已核 `app/src/main/java/io/legado/app/help/artifact/closure/DeityClosure.kt:48/76`，闭环判定只按 id 18–27，不读 body/license，`DeityClosureTest` 不受本单数据改动影响）。
3. 后续数据片：S-13/S-14 影印本复核闭环后，三官 / 北斗人格神职司与七星君名号才可二次回填；S-11 史源边界裁决后，45 正文才可回填。
4. 维护成本：未新增抽象、未新增公开符号；外部锚点以 S 编号书写，体例待后续数据片统一。

### 4.2 反例与边界

1. 空数据：45 body/detail 为空，Provider 兜底 headline（既有链），不出空气泡；测试 225–233 行锁定该行为。
2. 断网：本单数据为内存种子，无运行时网络依赖；在线转录版本待核属入库前版本复核事项，不影响离线查询。
3. 待核源隔离：46 未采 S-07《风俗通义》异文；三官 / 北斗未引 S-13/S-14 镜像句；45 未引《搜神记》蒋子文叙事。
4. 同名消歧：relations / disambiguation / variantNote 保留既有分立口径（天官/地官/水官与《周礼》官制、水官与玄冥、城隍与《庄子》城壕、土地与社神、门神与祀典门神），未合并。
5. 同名多候选：未改匹配与候选逻辑；46 别名匹配行为同既有口径。

### 4.3 认知成本

1. 未新增概念层；接手人只需理解两条轴：许可闸（licenseRegistered，版本复核闭环才 true）与分层（tier，按来源多寡 / 孤证判）。
2. 需澄清一点：`sourceAnchor` 库内条目体例为 `txt:行号`，本单外部条目用台账 S 编号；两种体例并存，待验收确认后在数据片规范中统一。

## 五、未验证项

1. 沙箱禁本地编译：未跑 gradle / kotlinc / JUnit；三文件仅过 `kotlin-syntax-lint.py` 预检 PASS，单测绿红以云端 CI 为准。
2. 在线转录字句未以正史点校本 / 公版丛书本 / 道藏影印本逐字复核（台账口径：S-05/06/08/09/10/12 在线转录版本待核）；引文照录台账与回源报告已核对句，未独立开页复核影像。
3. deity-46 判 L2 为本单按「三源公版互证一致」的推断，未交手校 / 三源置信流程复核；其余六条 L3 为单源 / 待核兜底。
4. 外部锚点 S 编号体例未经验收代理确认；`originCitation` 外部书名篇卷写法为沿用既有条目格式。
5. 45 史源边界未裁决；其 body/detail 留空是否满足产品「气泡一句话」预期，待裁决后回填时再验。
6. 未跑 `check-orphan-entries.py`：本单未新增任何 `fun`/`class`/公开符号，孤儿扫描不适用。

## 六、跨模块交接（发现但未改）

1. `app/src/main/java/io/legado/app/help/artifact/seed/ArtifactSeedTable.kt:237` 法门寺条目 detail 含「供奉」一词，属 temple 域、不在本单 deity 红线范围；是否按中性措辞调整，建议派给名寺模块复核。
2. 工作区另有他人未提交改动（`InkActionDispatcher.kt`、`SearchHighlight.kt`、`GlobeActivity.kt`、`GlobeHostController.kt`、`SearchHighlightTest.kt`、`GlobeHostControllerTest.kt`、`SceneSnapshotTest.kt`、`DeityClosureTest.kt`、`closure/` 目录、`commit-scope-baseline.json` 及多份他人报告），本单一律未读改、未暂存。
3. 待闭环挂账：S-13《三官经》影印本复核 → 三官人格神名号与定型职司；S-14《北斗经》影印本复核 → 七星君全七名；S-11 红线 6.2-4 裁决 → 土地神格正文；S-07 公版白文换本 → 神荼郁垒执鬼叙事异文补登。
