# 写码 · chronicle 月令卡三区内容裁决（2026-12-02）

> 规格：docs/落文-规格切片/切片-27-国学宇宙观层.md（§一 1.1 / 1.3、§三 冲突 7/10/17、§四 4.5、C-18/C-19）
> 段位：A 段写码期；纯 JVM 内核，不编译、不跑单测（真值只认云端 CI）。

## 交付

- `core/src/main/java/io/legado/app/core/chronicle/YuelingCardPlanner.kt`（443 行）：月令卡「头部 + 正文行 + 出处行」三区内容裁决纯函数契约 + 门面；只出键与枚举，不拼中文展示句，不读时钟/网络/文件。
- `core/src/test/java/io/legado/app/core/chronicle/YuelingCardPlannerTest.kt`（337 行，26 个 @Test）：三区字段、行序、锚点完整性、四态降级、折叠方案、确定性与长循环边界。
- 合计 780 行（预算：主件 280–450 / 单测 200–350 / 硬顶 900，均在内）。

### 三区字段表

**头部（有序键值对，键序固定；空值键不出对，不留空串对）**

| 键常量 | 取值键名 | 来源 | 规格锚点 |
|---|---|---|---|
| KEY_TERM | `solarTerm` | 上游注入节气名（位次 1..24 与名称互校） | 切片:884（C-18 头部节气名） |
| KEY_MONTH_BRANCH | `monthBranch` | 上游注入月建地支（十二地支校验） | 切片:469（T7 月建以节气为界，本单只消费结果） |
| KEY_HOU | `hou` | 上游注入当期初候名；空则不出此键 | 切片:177（冲突 10：一期 24 初候） |
| KEY_DATE | `date` | 上游格式化后的日期标注；空则不出此键 | 兜底：规格未给日期键结构，按头部四键口径留位，值由上游注入 |

**正文行（有序列表；行序固定，空白键行不入卡正文）**

| 行序 | 枚举键 | specKey | 文案键来源 | 规格锚点 |
|---|---|---|---|---|
| 0 | PHENOLOGY | `phenology` | 物候表候名/描述键（上游解析注入） | 切片:179（冲突 10 锚点 礼记.txt:877） |
| 1 | WEATHER | `weather` | 节气天气表气象态键（上游解析注入） | 切片:156（冲突 7：文案分表维护，本层不查表） |
| 2 | XIU | `xiu` | 星宿记录键（T4 documentaryXiu） | 切片:446（T4 字段表） |
| 3 | LÜ | `lü` | 律名键（T4 soundLü） | 切片:446（T4 字段表） |
| 4 | ELEMENT | `element` | 当令五行键（T4 dominantElement） | 切片:446（T4 字段表） |
| 5 | EDICT | `edict` | 行令/宜忌短语键（T4 edict，非命理解读） | 切片:446（T4 字段表） |

每行字段：`order`（从 0 起）/ `key` / `labelKey` / `collapsible` / `collapsed` / `anchor`（行级 RowAnchor：anchorId + lineNo；出处不完整为 null）。

**出处行（四字段齐全才算完整；缺一即降级，出处行隐藏为 null）**

| 字段 | 缺失判定 | 缺失字段键 | 规格锚点 |
|---|---|---|---|
| bookName 书名 | 空白 | `source.bookName` | 切片:485（T9：指向库内典籍并挂行号） |
| sectionName 篇名 | 空白 | `source.sectionName` | 切片:485（T9） |
| anchorId 锚点 id | 空白 | `source.anchorId` | 切片:891（C-19：锚点非空） |
| lineNo 原文行号 | null 或 ≤0 | `source.lineNo` | 切片:891（C-19：行号锚点非空） |

### 折叠阈值

- 中档容量 3 行：规格 §4.5.3「月令卡正文行截断 3 行 + 展开，展开不跳视角」（切片:355）。
- 小档 2 行 / 大档 4 行：兜底，规格未给小大档行数；理由：字身越大同屏可容行数越少，故小档少一行、大档多一行（W21 兜底自报）。
- 折叠只隐藏展示、不丢行：全量行仍在 `bodyRows`；展开态全可见；溢出行 `collapsible=true`，折叠态 `collapsed=true`。

### 各态判定（优先级：表外 > 缺出处 > 缺候 > 完整；多缺口并存取最严档，全量进 missingFields）

| 状态枚举 | 触发条件 | 规格锚点 / 兜底理由 |
|---|---|---|
| COMPLETE | 节气可解析、月建合法、出处四字段齐全、候名非空、正文行非空 | 切片:353（§4.5.1 不假造） |
| MISSING_HOU | 初候名为空；兜底并入：正文行全空（规格四态无「缺正文」专档，并入缺内容降级，缺失字段单列 `body`） | 切片:353（缺出处不入卡正文）；兜底并入口径见状态 KDoc |
| MISSING_SOURCE | 出处四字段任一缺失；出处行隐藏，不出死按钮 | 切片:485（T9 缺正文不出「读原文」）、切片:890（C-19 无原文该行隐藏） |
| OUT_OF_RANGE | 节气位次越界/未登记/位次与名称互校不一致；月建空白或不在十二地支 | 切片:363（交节边界兜底口径）；月建合法性为本层闸门口径 |

### W19 撞车三查（core/src/main/java 全量 grep）

- `Yueling`：0 命中。
- `月令`：仅 `SolarTermPhenology.kt:19/146` KDoc 引《月令七十二候集解》书名，无月令卡三区组织。
- `出处行`：命中 `core/card/CardSizeNegotiator.kt`（见下 W22 矩阵）。
- `SourceAnchor` / `SourceRef`：0 命中。
- 结论：无等价实现，落码；既有件不改动。

### W22 同义实现冲突矩阵

- 既有件：`core/card/CardSizeNegotiator.kt`。职责：给定卡型/三段文本/可用宽，算卡面几何（折行字数、行高、截断留痕），出处仅为一段 `source: String` 文本。
- 本件口径：三区内容裁决——头部键序、正文行类别与行序、出处锚点四字段完整性、降级态与缺失清单、折叠容量裁决。
- 差异：彼件无锚点四字段模型、无降级态枚举、无行级锚点；本件不算几何行高。两层正交，不并存双轨。
- 建议裁决人：B 段接线时确认卡片几何仍走 CardSizeNegotiator、内容结构走本件；无冲突需改判。

## 自检

- `python3 data_scripts/kotlin-syntax-lint.py core/src/main/java/io/legado/app/core/chronicle/YuelingCardPlanner.kt core/src/test/java/io/legado/app/core/chronicle/YuelingCardPlannerTest.kt`
  末行原文：`KOTLIN-LINT: PASS（2 个文件）`
- `python3 data_scripts/check-core-purity.py`
  末行原文：`✓ core 纯净：521 个 .kt 无平台/androidx 与 ui 反向依赖`

## 未验证项与交接

- 未本地编译、未跑单测（禁本地编译；红绿只认云端 CI，E8）。
- 节气位次/名称、月建地支、初候名、地域要素均由上游注入；`GanzhiCosmo.kt` / `JieqiSolver.kt` 另单在飞，本单不重算干支节气，接线期对齐其结果形态。
- 星宿/律/五行/宜忌四类文案键的上游表条目由对应数据单落库；本件只校验键非空并入行，不背文案账。
- 出处锚点四字段的真实典籍行号台账由 T4/T9 数据单回填；本件只做完整性裁决与行级锚点派生（`出处id.行类键`），不内置典籍行号表。
- 地域要素 `region` 入参当前仅透传备查，不改写候名；南北偏移候次归物候顾问件。
- 跨模块交接（D6）：未发现需转交其他子 AI 的越界问题。
