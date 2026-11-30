# 修复-D4 超长 needle 高亮守卫未落地（U8-5）

> 锚点卡：docs/锚点/D4-超长needle守卫.md（2026-11-29 收口补建：原报告缺锚点卡引用，按 ⑲/㊽ 回填，不改正文语义）。

## 守则回执

守则回执：
- 指纹：docs/机制-总控必读.md=4321d8bda542；docs/机制-子代理必读.md=ab354b280391；docs/机制-验收代理必读.md=51472ea750a4；docs/机制-文档子代理必读.md=6dd8114a6a74
- 逐字引用 1：「不许 add/commit/push/revert/checkout——提交由总控统一做。」（docs/机制-子代理必读.md:11）
- 逐字引用 2：「只碰任务书白名单里的文件；工作区里别人未提交的改动（`git status` 里不是你的）」（docs/机制-子代理必读.md:13）
- 逐字引用 3：「报告头必须带当前必读文件的 sha256 指纹与三条逐字引用」（docs/机制-文档子代理必读.md:38）
- 适用条款：守则回执——按 `docs/机制-守则回执规范.md` 贴当前磁盘指纹与三条逐字引用（docs/机制-文档子代理必读.md:38）；文件域独占——仅改本报告，未碰 `docs/修复-D38-暗星按需落盘.md`，未改任何 `.kt` 源文件与测试文件（docs/机制-子代理必读.md:13）；禁 git 写操作——未执行 add/commit/push/revert/checkout（docs/机制-子代理必读.md:11）；未验证项声明——沙箱禁编译，Kotlin/JVM 单测红绿留云端 CI，见第七节。

- 基线：任务书指定开工基线 main `c9ac3c2`；写码期间 HEAD 被他人文档提交前移至 `4abc6c8`（Q-549～Q-553 队列文档），本单未做任何 git 写操作，改动仍在工作区未提交。
- 任务范围：仅 `app/src/main/java/io/legado/app/ui/main/search/SearchHighlight.kt` 与其单测 `SearchHighlightTest.kt`。未改 UI 视觉、未改搜索排序与匹配打分、未新增第二份高亮实现、未碰其他搜索文件。
- 必读回源：`docs/问题清单.md:133`（D4，U8-5 🔴）；`docs/锚点/U8-搜索浮层.md:21-38`（U8-5 行 21；兜底边界行 38「超长 needle：高亮守卫先截断再渲染，不越界、不拖垮列表」）；`docs/审计-红项与源码对账-2026-11-27.md:170-173`（证据：`docs/审计-红项与源码对账-2026-11-27.md:24` 空串回退、`docs/审计-红项与源码对账-2026-11-27.md:28` 仅判 needle 比正文长，无长度上限/截断/退避守卫）。

## 一、任务与范围

口径（任务书 + 锚点原文）：现实现只挡「needle 比正文长」，未挡超长 needle 的匹配回溯/性能风险；守卫方式按锚点 U8-5「先截断再渲染，不越界、不拖垮列表」——先 `take(MAX)` 截断，再拿截断后的前缀参与 lowercase/匹配；只有截断后为空（或截断后仍长于正文 / 无命中）才回退单个普通 segment。空串、超长、正文更短均不抛异常、不留空段。

边界红线：不改 UI 着色与条目拼装；不改 `SearchMatcher` 的命中分值与稳定排序；不另起一套高亮切分。

### 方案取舍记录（初版被驳回一次）

- 初版实现：`trimmed.length > MAX` 时整段退避为普通墨色，不拿截断前缀匹配。
- 驳回理由：锚点原文是「先截断再渲染」，退避方案把「超长」等同于「不高亮」，连前缀已命中的情形也不上色，与锚点语义冲突；任务书复核意见明确要求 `take(MAX)` 后用截断 needle 参与匹配，10k 用例应能高亮前 64 个前缀字。
- 反证（退避方案唯一站得住的点）：超长粘贴词零高亮，实现更简单；但代价是牺牲前缀命中的高亮效果，且匹配常数问题已由「截断到上限」解决，退避并非必要。结论：采用截断前缀匹配，不保留退避分支作为超长处理路径。

## 二、改动清单（文件:行 + before/after）

### 2.1 `app/src/main/java/io/legado/app/ui/main/search/SearchHighlight.kt`

改前（原 21-30 行）：

```kotlin
fun split(text: String, query: String): List<MatchSegment> {
    if (text.isEmpty()) return emptyList()
    val needle = query.trim()
    if (needle.isEmpty()) return listOf(MatchSegment(text, false))

    val lowerHay = text.lowercase()
    val lowerNeedle = needle.lowercase()
    if (lowerNeedle.length > lowerHay.length) {
        return listOf(MatchSegment(text, false))
    }
```

改后（现 26、37-52 行）：

- 第 26 行新增单点常量：`const val MAX_HIGHLIGHT_NEEDLE_LENGTH: Int = 64`。KDoc 写明：工程守卫值（规格原文未规定数值）；设限理由（`indexOf` 子串扫描 + 逐段切分在超长 needle 下放大常数开销并产生碎段，拖垮列表滚动）；守卫方式（先截断到上限，再拿截断前缀参与匹配，匹配常数被上限钉死）；适用条件（仅作用于本函数高亮切分，不动排序/历史词/数据源；不依赖上游 VM 一定先截断；将来支持长句高亮时放宽此常量并重跑单测）；长度口径（UTF-16 码元，与既有 `length` 比较一致）。
- 第 39-40 行：`val trimmed = query.trim()`，空串回退单个普通 segment（既有逻辑，变量改名以区分截断前后）。
- 第 45-46 行：`val needle = trimmed.take(MAX_HIGHLIGHT_NEEDLE_LENGTH)`；仅当截断后 `needle.isEmpty()` 才回退普通 segment。无「原串超限即退避」分支。
- 第 48-52 行：lowercase 与「截断后 needle 长于正文」守卫保留原口径未动。
- 第 66、69 行：命中切片与游标仍用截断后的 `needle.length`，不越界。

### 2.2 `app/src/test/java/io/legado/app/ui/main/search/SearchHighlightTest.kt`

新增 4 个用例（原 10 个用例全部保留未改）：

- `oversized 10k needle matches truncated prefix without inflating segments`：needle=`"春".repeat(10_000)`，hay=64 个 `春` + `末`；断言不抛异常；首段高亮且文本等于 64 字前缀、长度等于常量值而非 10k；末段普通 `末`；`sumOf { it.text.length }` 等于原文长度（总长不增、不越界）。
- `needle exactly at upper bound still matches`：needle 为 64 个 `史`，hay=needle+`附文`；断言恰好上限 inclusive 仍命中，首段高亮长度等于常量值，总长不增。
- `text shorter than bound needle falls back to normal`：hay=`春秋`，needle=`春秋左传·庄公十年`（10 字，在上限内但长于正文）；断言单个普通 segment、总长不增。
- `mixed case query matches case insensitively within guard`：hay=`Spring and Autumn Annals`，query=`SPRING and autumn`；断言大小写不敏感命中保留，首段为 `Spring and Autumn`，总长不增。

既有用例对应任务书其余口径：空串（`blank query` / `whitespace only query`）、无命中、多命中、CJK、相邻合并、长于正文回退均保留。

## 三、grep 证据

上限常量与截断调用（源文件）：

```
26:    const val MAX_HIGHLIGHT_NEEDLE_LENGTH: Int = 64
45:        val needle = trimmed.take(MAX_HIGHLIGHT_NEEDLE_LENGTH)
46:        if (needle.isEmpty()) return listOf(MatchSegment(text, false))
```

测试新增用例与断言：

```
96:    fun `oversized 10k needle matches truncated prefix without inflating segments`() {
97:        val prefix = "春".repeat(SearchHighlight.MAX_HIGHLIGHT_NEEDLE_LENGTH)
99:        val needle = "春".repeat(10_000)
106:        assertEquals(prefix, seg.first().text)
107:        assertEquals(SearchHighlight.MAX_HIGHLIGHT_NEEDLE_LENGTH, seg.first().text.length)
110:        assertEquals(hay.length, seg.sumOf { it.text.length })
114:    fun `needle exactly at upper bound still matches`() {
121:        assertEquals(SearchHighlight.MAX_HIGHLIGHT_NEEDLE_LENGTH, seg.first().text.length)
126:    fun `text shorter than bound needle falls back to normal`() {
137:    fun `mixed case query matches case insensitively within guard`() {
```

调用方回证（新常量非死代码）：`grep -rn MAX_HIGHLIGHT_NEEDLE_LENGTH app/src` 命中源文件第 26/45/46 行与测试第 97/107/115/121 行；`SearchHighlight.split` 在 main 层唯一调用方为 `app/src/main/java/io/legado/app/ui/main/search/SearchResultList.kt:147`（`highlightedTitle`），签名未变。

机检结果：

- `python3 data_scripts/kotlin-syntax-lint.py` 对两个文件均 `KOTLIN-LINT: PASS`。
- `python3 data_scripts/check-orphan-entries.py --list` 清单中无 `MAX_HIGHLIGHT_NEEDLE_LENGTH`（常量在 `split` 内被引用，非孤儿入口）。
- 高亮实现唯一：`ui/main/search/` 内 `indexOf`/`MatchSegment` 切分只存在于 `SearchHighlight.kt`；`SearchMatcher.kt` 的 lowercase 属打分排序，未触碰。
- 守则回执机检：命令 `python3 data_scripts/check-onboarding.py`（本单补回执块与「新发现问题」小节后复跑），真实输出：

  ```
  FAIL docs/修复-D38-暗星按需落盘.md：逐字引用不足 3 条（实际 0）
  ONBOARD: FAIL（3 份报告）
  rc=1
  ```

  该 FAIL 行为 `docs/修复-D38-暗星按需落盘.md`（另一在飞单，本单未碰）；本单报告不在 FAIL 清单内。回执块经 `check_report` 直判 PASS（四枚指纹均为当前磁盘值、三条逐字引用回源命中、适用条款在册）；「新发现问题」节经 `check-problem-finding.py` 直判 PASS（1 条，含处置状态词「待裁」）。

改动统计（`git diff --numstat`，仅本单两文件）：

- `SearchHighlight.kt`：+25 / -3
- `SearchHighlightTest.kt`：+51 / -0
- 合计：2 个文件，+76 / -3

## 四、二阶三阶影响

- 直接效果：needle 超过 64 码元时，取前 64 码元前缀参与子串匹配；进入 `indexOf` 的匹配串长度恒 ≤64，超长粘贴词不再放大匹配常数与碎段数量。前缀能在正文中命中则按既有连续性规则高亮前缀部分，命中不了则整段墨色。
- 连带接口：`split(text, query)` 签名与返回结构（`List<MatchSegment>`）未变；唯一 Compose 调用方 `SearchResultList.highlightedTitle` 无需改动；着色仍由条目按 `highlighted` 取 `TEXT_ACCENT`，UI 视觉路径零改动。
- 排序与数据源：`SearchMatcher.score/rank` 未碰；检索命中、优先级、稳定排序、热门词、历史词均不受本守卫影响。守卫只决定「这条标题里哪几个字上色」，不决定「这条候选是否上榜、排第几」。
- 与上游截断的关系：VM 层 `InkSearchViewModel.capQuery` 已按 `SearchTokens.QUERY_MAX_LEN=50` 在检索/入库前截断；生产路径到达高亮层的 query 本就 ≤50，因此线上可见行为在 50 字以内与改前一致。本常量是纯函数层独立兜底：防直接调用 `split`（测试、未来新调用方、绕过 VM 的入口）喂入退化超长输入。两层阈值职责不同，不互相替代。
- 维护成本：新增 1 个命名常量与一段 KDoc，无新抽象层、无新公开入口；后人调整阈值只改常量一处并重跑单测。

## 五、反例与边界（含实现如何兜）

- 空文本：`text.isEmpty()` 仍返回空列表，不进入守卫分支（既有逻辑保留）。
- 空串 / 纯空白查询：`trim()` 后为空，返回单个普通 segment，不报错。
- 截断后为空：`take(MAX)` 后 `needle.isEmpty()` 回退单个普通 segment（当前 `trimmed` 非空且 `MAX>0` 时不可达，属口径内边界守卫；常量若被改为 0 才会走到）。
- 超长 needle（10k 夹具）：截断为 64 字前缀参与匹配；前缀命中则高亮前缀，未命中（或前缀长于正文）走既有「长于正文 / 无命中」分支回退墨色；片段总长等于原文，不增不减。
- 正文短于 needle：保留既有「`lowerNeedle.length > lowerHay.length` → 普通段」守卫；上限内的 10 字 needle 对 2 字正文照样回退。
- 恰好上限（64）：inclusive 边界，64 码元的 needle 仍正常命中高亮；65 才被截断。
- 大小写混合：lowercase 比较口径未变，混合大小写查询仍能命中。
- 代理对/emoji 边界（已知限制，本单未处理）：`take(64)` 按 UTF-16 码元切断，理论上可能在代理对中间切半；这与 VM 层 `substring(0, QUERY_MAX_LEN)` 是同一口径。BMP 内中文、拉丁字符各占 1 码元，不受影响；若将来支持 emoji 长句检索，需连同两层一起改码点计数。
- 内部连续空白：`trim()` 仍只去首尾，内部空白保留（既有行为，未改）。

## 六、认知成本

- 接手者只需认识一个新概念：`MAX_HIGHLIGHT_NEEDLE_LENGTH`（高亮 needle 守卫上限）。KDoc 已注明理由、适用条件、可调方式与长度口径。
- 未新增接口、未新增文件、未引入第二套切分逻辑；`split` 的阅读路径与改前一致，只多了截断一道前置分支。
- 易混点已在代码注释点明：本常量（高亮守卫）与 `SearchTokens.QUERY_MAX_LEN`（检索/入库截断）是两层，不要误删其一或当作重复配置。

## 七、未验证项

- 沙箱禁编译：未跑 gradle / kotlinc / JUnit，4 个新用例与既有 10 个用例均未在本机执行；结论待云端 CI 单测证实。
- 未真机走查：超长粘贴词的列表滚动表现未做实测；64 为工程守卫值，未附性能压测数据对比。
- 常量数值 64 无规格原文依据，属工程取值；锚点只要求「先截断再渲染、不越界、不拖垮列表」，未规定阈值。
- 工作区存在其他代理未提交的改动（`ArtifactSeedTable.kt`、`GlobeHostControllerTest.kt`、`SceneSnapshotTest.kt`、`ArtifactRegistryTest.kt`、`commit-scope-baseline.json` 等），本单未读未改未暂存。

## 八、交接（发现但未改的跨模块问题）

- 观察项（非缺陷）：`SearchTokens.QUERY_MAX_LEN=50`（VM 检索/入库截断）与本单 `MAX_HIGHLIGHT_NEEDLE_LENGTH=64`（高亮守卫）并存，阈值与职责两层不同。若后续要统一查询长度口径，建议另立一单同时评估 VM 截断层与高亮守卫层，本单不合并。
- 未发现其他属于本文件域之外的可疑缺陷。

## 九、新发现问题

- 代理对截断边界切半（已知限制，待裁）：`MAX_HIGHLIGHT_NEEDLE_LENGTH=64` 按 UTF-16 码元计数，`trimmed.take(MAX_HIGHLIGHT_NEEDLE_LENGTH)` 在截断边界可能把一个 UTF-16 代理对（emoji 等非 BMP 字符）切半；BMP 内中文、拉丁字符各占 1 码元不受影响，VM 层 `substring(0, QUERY_MAX_LEN)` 同为码元口径（见第五节「代理对/emoji 边界」条）。本单未处理、未立单：待裁——将来若支持 emoji 长句检索，须连同 VM 截断层与高亮守卫层一并改为码点计数，另立一单评估。
