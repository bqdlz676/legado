# wip-BUBBLE1 交付报告 · S-02 气泡协议双轨偏差收口

- 工作树：`scratch/wt-bubble`，分支 `wip/BUBBLE1`，基线 HEAD `43ebc9abd8c7e6710a385e81419e880786f89b12`（wip/WAVEBASE 基线同步）
- 日期：2026-12-16
- 任务：把「旧套 `BubbleModels.kt` 仍被 Resolver 消费、冻结套 `contract/BubbleContractModels.kt` KDoc 引用未声明字段」的双轨偏差收成单轨；不能收的钉成可复核结论。

## 一、结论先行

1. 冻结契约 KDoc/声明错位已修：切片-02 §2 存在 Missing 兜底语义（允许查网络 / 加入生字本），按任务分支在冻结套 `BubbleContent` 补上 `allowWebSearch` / `allowNotebook` 两个布尔声明（默认 false，带注释），悬空 KDoc 链接落地。
2. Resolver **本单未切**冻结套。牵连面超出一单边界：`BubbleProvider` 接口签名、11 个 Provider、阅读壳 6 文件、半屏映射、9+ 测试文件都挂旧套；旧套还有 5 个规格外增强字段在冻结套无落点。半切必然留下编译红，按任务书退回为「修错位 + 旧套标记待退役 + 全量消费者清单」。
3. 旧套文件**保留不删**（R5：仍有生产消费者，不许删）；旧套头注已标待退役，新代码不得再向旧套补字段。
4. 本地编译 / 单测：**未执行**（R1 禁本地编译）；CI 绿红以云端对账为准。

## 二、规格与现状锚点（原文）

- 规格：`docs/落文-规格切片/切片-02-气泡协议.md`
  - §1 `BubbleContent` 九字段：kind / token / phonetic / headline / body / detail / actions / candidates / source；`candidates: List<String>`。
  - §2 识别优先级链；「全空走 Missing 兜底（允许『查网络 / 加入生字本』）」。
  - §6 Provider 接口：`fun query(token: String, anchor: ContextAnchor): BubbleContent?`。
- 现状清单：`摸排-代码全清单与规格比对-20261215.md` 第 268 行 S-02 条原文——「双轨并存——旧套 `BubbleModels.kt`（16 字段）仍被 Resolver 消费，冻结套 `contract/BubbleContractModels.kt` KDoc 引用了未声明的 `allowWebSearch`/`allowNotebook`」。

## 三、双轨字段逐字段对照

旧套 `help/bubble/BubbleModels.kt` `BubbleContent`：15 个 data 字段 + 1 个计算属性 `candidateCycle`（即清单所称 16 字段）。冻结套 `contract/BubbleContractModels.kt` `BubbleContent`：9 个 data 字段。

### 3.1 同名同类型（口径一致）

- `token: String`：旧 `BubbleModels.kt:69` ↔ 冻结 `BubbleContractModels.kt:90`
- `phonetic: String?`：旧 `:70` ↔ 冻结 `:91`
- `headline: String`：旧 `:71` ↔ 冻结 `:92`
- `body: String`：旧 `:72` ↔ 冻结 `:93`
- `detail: String`：旧 `:73` ↔ 冻结 `:94`
- `actions: List<Action>`：旧 `:74` ↔ 冻结 `:95`；`Action` 两边同指 `contract.Action`（旧套 `BubbleModels.kt:3` 已 import 冻结 Action，sealed 层级无双份）
- `source: String`：旧 `:76` ↔ 冻结 `:97`

### 3.2 同名不同类型

- `kind`：旧 `:68` 为 `String`（取值 `BubbleKind` 中文常量，九值：字/词/典故/人名/地名/年号/干支/朔望/未识）；冻结 `:89` 为 `Kind` 枚举（八值 wire 中文，**无 MISSING/未识 值**）。类型与取值域都不同。
- `candidates`：旧 `:75` 为 `List<BubbleCandidate>`（元素含 `query` 裸串 / `display` 装饰展示名 / `personId` 可空主键，`BubbleModels.kt:114`）；冻结 `:96` 为 `List<String>`（规格 §1 原文裸串口径）。

### 3.3 旧有冻无

- `allowWebSearch: Boolean = false`（旧 `:77`）——本单已补进冻结套，见第四节。
- `allowNotebook: Boolean = false`（旧 `:78`）——本单已补进冻结套，见第四节。
- `coPresence: List<CoPresentPerson> = emptyList()`（旧 `:79`）：D8 同场人物名单；类型定义 `CoPresenceProvider.kt:231`。冻结套无落点。
- `prefix: PrefixEntry? = null`（旧 `:80`）：W07 指称回指锁定词条；类型定义 `CommonPrefixProvider.kt:169`。冻结套无落点。
- `appearance: BubbleAppearance? = null`（旧 `:81`）：W06 首末次出场摘要；类型定义 `BubbleModels.kt:96`。冻结套无落点。
- `timeline: EraTimelineSnapshot? = null`（旧 `:82`）：年号同年多政权对照快照；类型定义 `EraTimeline.kt:37`。冻结套无落点。
- `candidateCycle: BubbleCandidateCycle`（旧 `:84`，计算属性）：候选循环导航；类型定义 `CandidateNavigator.kt:12`。冻结套无落点。

### 3.4 冻有旧无（类型 / 常量层，非 BubbleContent 主体字段）

- `Kind` 枚举（`BubbleContractModels.kt:21`）。
- `CandidateType` 四值枚举（`:99`）、`Confidence` 三值常量对象（`:117` 一带）、`Candidate` 十字段消歧候选（`:131` 一带）、`MISSING_SOURCE` 常量、`PERSON_LINK_PREFIX` 常量。
- `Action.OpenArtifact` 第五子类（`:67`）：旧套经 `contract.Action` 共享，未复制第二份 sealed。

### 3.5 仅 KDoc 提到（改前悬空引用）

- `allowWebSearch` / `allowNotebook`：冻结 `Action` KDoc（`BubbleContractModels.kt:36`）以 `[BubbleContent.allowWebSearch]` / `[BubbleContent.allowNotebook]` 引用，但改前 `BubbleContent` 未声明这两个符号，KDoc 链接悬空。

## 四、KDoc / 声明错位修复（改前 → 改后）

文件：`app/src/main/java/io/legado/app/help/bubble/contract/BubbleContractModels.kt`

### 4.1 规格判定

切片-02 §2 原文：「全空走 Missing 兜底（允许『查网络 / 加入生字本』）」——存在对应语义，走任务书「规格有语义 → 冻结套补声明」分支，不删 KDoc 引用。旧套 `BubbleModels.kt:58-59,77-78` 已在生产用同名字段承载该语义，口径可直接对齐。

### 4.2 改前

- `BubbleContent`（改前 `:84-94`）九字段，无 `allowWebSearch` / `allowNotebook`。
- `Action` KDoc `:36`：「改由 `[BubbleContent.allowWebSearch]` / `[BubbleContent.allowNotebook]` 两个标志位告知 UI 出按钮」——链接指向不存在的成员。

### 4.3 改后

- `BubbleContent` 主体九字段之后补两个带缺省值的标志位（改后 `:99-100`）：
  - `val allowWebSearch: Boolean = false`
  - `val allowNotebook: Boolean = false`
- 类 KDoc 补一段说明：末尾两个布尔位是 §2 Missing 兜底入口开关，不属于 §1 内容模型主体；正常命中恒 false，仅 Missing 兜底气泡置 true（改后 `:73-74`）。
- `@param allowWebSearch` / `@param allowNotebook` 两行入 KDoc（改后 `:85-86`）。
- `Action` KDoc 引用不动，链接随声明补齐落地。
- 兼容性：两字段带默认值，契约侧既有九字段构造点（artifact 实体层、`ArtifactBubbleProviderTest` 等）不传新字段即按 false 兜底，不破坏既有构造口径。

## 五、Resolver 切换评估：本单未切（理由钉死）

### 5.1 接口签名挂旧套

- `BubbleProvider.kt:27` `query(...)`、`:30` `hitAt(...)`、`:34` `matchAllusion(...)`、`:37` `matchWord(...)` 返回类型均为旧套 `BubbleContent?`。接口不改，所有 Provider 无法产出冻结套；接口一改，全部实现类签名跟着变。

### 5.2 生产构造旧套 BubbleContent 的点位（HEAD 原文 grep）

- `AppearIndexProvider.kt:170,187,209`
- `ArtifactBubbleProvider.kt:79`（`:78` `toLegacy(contract.BubbleContent): BubbleContent` 是现存契约→旧套桥）
- `CharProvider.kt:53`
- `CoPresenceProvider.kt:133,166,191`
- `CommonPrefixProvider.kt:148`
- `DateProvider.kt:137,184,206`
- `MissingProvider.kt:24`
- `PersonProvider.kt:138`
- `PlaceProvider.kt:103,139`
- `WordProvider.kt:70,84`
- `BubbleResolver.kt:127`（Missing 兜底构造）

### 5.3 UI / 壳层消费旧套（HEAD 原文 grep）

- `App.kt:140`：`BubbleResolver.preload(appCtx)` 全局预热入口。
- `ui/book/read/ink/InkReadActivity.kt:36`：import `BubbleResolver`。
- `ui/book/read/ink/InkReadController.kt:18-21`：import `BubbleCandidate/BubbleContent/BubbleKind/BubbleResolver`；`:132-133` 气泡缓存 `LinkedHashMap<String, BubbleContent>`；`:140` `bubbleContent` 状态；`:906-907` 按 `BubbleKind.PERSON` 分派；`:1016` `switchCandidate(candidate: BubbleCandidate)`。
- `ui/book/read/ink/InkReaderShell.kt:33-34,101,110`：`BubbleContent?` / `(BubbleCandidate) -> Unit` 回调签名。
- `ui/book/read/ink/InkReaderBook.kt:12,66,79`：`BubbleCandidate` 回调类型透传。
- `ui/book/read/ink/InkBubble.kt:44-46`：import `BubbleCandidate/BubbleContent/BubbleKind`；`:348-349` 读 `content.allowWebSearch` / `content.allowNotebook` 出「联网 / 生字本」入口。
- `ui/book/read/ink/CandidateCycle.kt:3,44,99`：消费 `BubbleCandidate.display`。
- `ui/components/HalfSheetModel.kt:4-6,282-284`：import 旧套三类型，`build(content: BubbleContent)` 按 `BubbleKind.*` 分派 Sheet 顺序。

### 5.4 测试消费旧套（HEAD 原文 grep）

- `help/bubble/BubbleResolverTest.kt`：桩件 `Stub : BubbleProvider` 返回旧套 `BubbleContent?`；`content(...)` 工厂构造旧套；断言 `BubbleKind.*`、`BubbleCandidate(query, display)`、`allowWebSearch/allowNotebook`。
- `help/bubble/BubbleD8FieldsTest.kt`：断言 `coPresence` / `appearance` / `prefix`、`PrefixEntry`、`BubbleKind.ALLUSION`。
- `help/bubble/CandidateNavigatorTest.kt`：`BubbleCandidateCycle` / `BubbleCandidate`。
- `help/bubble/CommonPrefixProviderTest.kt`：`PrefixResolveResult` / `PrefixEntry`。
- `help/bubble/EraTimelineTest.kt`：`EraTimelineSnapshot`。
- `help/bubble/CoPresenceProviderTest.kt:75,90,91`、`AppearIndexProviderTest.kt:106`：旧套字段断言。
- `ui/book/read/ink/CandidateCycleTest.kt`、`InkBubbleBenchmarkTest.kt:6-8`、`InkBubbleRouteResolverTest.kt:4-5,135`、`ui/components/HalfSheetMapperTest.kt:3-5`：旧套类型 / 字段断言。
- `help/bubble/ArtifactBubbleProviderTest.kt`：契约侧 `ContractContent` 别名构造 + `legacyContent(...)` 旧套构造并存（双轨在测试内的直接证据）。

### 5.5 不能在本单安全切换的四条理由

1. **D8/W06/W07 增强字段无冻结落点**：`coPresence` / `prefix` / `appearance` / `timeline` 四个字段及其子类型（`CoPresentPerson` / `PrefixEntry` / `EraTimelineSnapshot` / `BubbleAppearance`）在冻结套没有对应位置；收口前必须先决策这些字段是升格进冻结契约、还是留在旧套承载层由适配层映射。本单无权替契约拍板形态。
2. **候选结构差异需决策**：旧套 `BubbleCandidate` 三字段（query/display/personId）是规格外增强，承载展示装饰与人物主键；冻结套按规格 §1 是 `List<String>`。收口要决定回退裸串、还是把候选结构升格进冻结契约；`personId` 随候选切换锚定档案的链路（`InkReadController.kt:1013-1016`）依赖旧结构。
3. **kind 类型与取值域差异**：`String` 常量 vs `Kind` 枚举，且旧套有 `MISSING=未识` 而冻结八值无此域；全链（Provider 构造、UI when 分派、Sheet 映射、测试断言）都要加映射层。
4. **半切即编译红**：接口签名与实现类、UI 状态类型、测试工厂必须同批改完；拆成半切会留下签名不匹配，违反「不半切、不留兼容层」与 CI 修红优先口径。

### 5.6 现存桥接与历史包袱备注

- artifact 实体层（`help/artifact/EntityProvider.kt`、`EmptyEntityProvider.kt`、`ArtifactFallback.kt`、`ArtifactFallbackResult.kt`、`provider/RegistryEntityProvider.kt`）已直接产出 `contract.BubbleContent`；`ArtifactBubbleProvider.kt:78` `toLegacy` 负责契约→旧套翻译。即双轨边界目前划在「名物实体层 ↔ 气泡 Provider/壳层」之间。
- `HalfSheetModel.kt:267` KDoc 自称消费「help.bubble 冻结协议」，实际 import 的是旧套类型——文档与类型名错位，是双轨混淆的历史遗留，收口单需一并校正措辞。
- 旧套 `BubbleModels.kt` 头注本单已加待退役横幅（改后 `:8-12`）：指明冻结单轨为 `contract.BubbleContent`，新代码不得再向旧套补字段；未挂 `@Deprecated` 注解，避免触发告警门禁。

## 六、测试改动

### 6.1 新增

- `app/src/test/java/io/legado/app/help/bubble/contract/BubbleContractContentTest.kt`（包 `...help.bubble.contract`，纯 JVM）：
  - `主体九字段构造后原样读回`：kind/token/phonetic/headline/body/detail/actions/candidates/source 逐项断言。
  - `兜底入口标志位缺省为 false`：`allowWebSearch=false`、`allowNotebook=false`。
  - `Missing 兜底气泡两个标志位置 true 后原样保留`：显式 true 读回 true。
  - `无候选时 candidates 为空列表`。

### 6.2 既有测试

- 未删、未改任何既有测试（R4）。`BubbleResolverTest` 等继续按旧套语义断言；Resolver 行为本单未动，语义保持。
- 未执行本地单测（R1）；上述新测试是否随云端 CI 转绿，以 CI 对账为准。

## 七、二阶 / 三阶影响推演

1. **对气泡 Provider 生态**：冻结套补齐两标志位后，契约侧与旧套在「联网 / 生字本入口」口径对齐；后续收口单改 Provider 时，这两个字段无需再做结构翻译。D8 三字段 + timeline 快照的契约落点是收口单的前置决策项，不影响现有 Provider 运行。
2. **对 UI 层消费**：`InkBubble.kt:348-349` 读的标志位字段名两套一致，收口时这两行不用改名；但候选展示名 / 主键、kind 枚举分派、Sheet 顺序映射仍需适配层。`HalfSheetModel` 的 KDoc 措辞错位需随收口一并校正。
3. **对后续规格切片**：S-05 纪年联动、S-11 半屏 Sheet 直接消费冻结 `Candidate`（消歧候选十字段），与本次 `BubbleContent` 改动互不影响；S-02 收口完成前，新切片不得再向旧套模型追加字段。
4. **三阶 / 维护成本**：双轨并存期间，新增气泡类型（职官 / 避讳 / 异体字）要同时想清落在哪一套；本单横幅已把「旧套待退役」写明，降低后来者误往旧套扩字段的概率。收口单的工作量集中在接口签名迁移 + 候选结构决策 + kind 映射，不涉及渲染层重做。
5. **反例与边界**：空输入 / 未命中 / 年份缺失三态在冻结 `Candidate` 出口已有兜底；本次新增两字段带缺省值，空构造不会抛缺字段异常。artifact 侧构造点不传新字段，默认 false，与旧套「正常命中 false」语义一致。

## 八、改动清单（改前 → 改后，file:line）

1. `app/src/main/java/io/legado/app/help/bubble/contract/BubbleContractModels.kt`
   - 改前 `:84-94`：`BubbleContent` 九字段，无两标志位；`:72-82` KDoc 无两 `@param`。
   - 改后 `:88-101`：补 `allowWebSearch: Boolean = false`、`allowNotebook: Boolean = false`；KDoc `:73-74` 补语义说明、`:85-86` 补两 `@param`。
2. `app/src/main/java/io/legado/app/help/bubble/BubbleModels.kt`
   - 改前 `:5-15`：头注无退役标记。
   - 改后 `:8-12`：加待退役横幅（指向冻结套与本报告），未改任何字段 / 构造器。
3. 新增 `app/src/test/java/io/legado/app/help/bubble/contract/BubbleContractContentTest.kt`：4 用例，见 §6.1。
4. 本报告 `scratch/wt-bubble/wip-BUBBLE1-交付.md`。

## 九、push 对账与未闭合项

### 9.1 对账

- 开工前 `git ls-remote origin wip/BUBBLE1`：无输出（远端无同名分支），rc=0；本地基线 `43ebc9abd8c7e6710a385e81419e880786f89b12`。
- 提交：唯一一次 `git push origin HEAD:wip/BUBBLE1`；push 后远端 sha / CI 绿红在最终回复附报。
- 本地编译：未执行（R1）。

### 9.2 未闭合项（留给后续收口单，不在本单半切）

1. `BubbleProvider` 接口与 11 个 Provider 从旧套 `BubbleContent` 迁到冻结套 `BubbleContent` 的全量切换。
2. D8/W06/W07 字段（coPresence / prefix / appearance / timeline）在冻结契约的承载形态决策与迁移。
3. 候选结构决策：`BubbleCandidate(query/display/personId)` 升格进冻结契约，还是冻结侧扩出等价结构；`List<String>` 与三字段候选的映射层。
4. `kind` 双轨归一：`String` 常量 → `Kind` 枚举；`MISSING=未识` 是否补进 `Kind` 枚举值。
5. UI 壳层（Controller / Shell / Book / InkBubble / CandidateCycle / HalfSheetModel）签名随接口迁移；`HalfSheetModel` KDoc 「冻结协议」措辞校正。
6. 收口完成、旧套再无生产与测试消费者后，才允许删 `BubbleModels.kt` 及其专属子类型（`BubbleCandidate` / `BubbleAppearance` / `BubbleCandidateCycle` 等）；删前按 R5 重新 grep 定义面 + 调用面清单。
