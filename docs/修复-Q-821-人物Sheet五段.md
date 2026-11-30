锚点卡：docs/锚点/Q-821-人物Sheet五段.md

# 修复回执 · Q-821 人物 Sheet 五段（切片-11 §5.2 固定顺序）

> 基线：任务书签分支 `wip/q549-q553-20261129`；开工实测 `git rev-parse --short HEAD` = `9f82bb30`（任务书签的 `04f676eb` 之后已有一笔 docs 验收提交 `9f82bb30`，生产面未动）。基线事实：HEAD Verify 已全绿（run 46526035493），本单不把绿搞红。
> 范围：新增 `app/src/main/java/io/legado/app/ui/book/read/ink/PersonSheetSections.kt`；改 `ReaderSheetOverlay.kt` 人物调用点、`ReaderDetailRequest.kt` 三个可选字段；本单 docs（回执 / 反思 / 锚点 / 队列台账追加行）。未 commit / push；禁本地编译，未跑 gradle / kotlinc / javac / 单测。

## 守则回执

- 指纹（实跑 `python3 data_scripts/check-onboarding.py --emit` 现取）：docs/机制-总控必读.md=87ee0e769078；docs/机制-子代理必读.md=393f2d9f249f；docs/机制-验收代理必读.md=aed62135458c；docs/机制-文档子代理必读.md=1ff00f6633c3；docs/规范-工作模范样板.md=6ed1f64fac43
- 逐字引用 1：「**禁 git 写操作**：不许 add/commit/push/revert/checkout——提交由总控统一做。」（docs/机制-子代理必读.md:13）
- 逐字引用 2：「**文件域独占**：只碰任务书白名单里的文件；工作区里别人未提交的改动（`git status` 里不是你的）**不许删、不许改、不许提交**。」（docs/机制-子代理必读.md:15）
- 逐字引用 3：「Kotlin 语法预检必跑：`python3 data_scripts/kotlin-syntax-lint.py <你的文件>` 必须 PASS。」（docs/机制-子代理必读.md:73）
- 适用条款：子代理必读 §0 一条缺陷一单（只做人物 Sheet 五段，他单问题进交接节不动手）；子代理必读 §1 证据链（grep 真实输出 + 未验证项显式声明）；子代理必读 §7-1 Kotlin 语法预检必跑；子代理必读 §7-3 删改前先 sweep；样板 §1 禁本地编译；样板 §9 每处改动 grep -n 贴真实输出；样板 §17 单项自检 + 整体自检。

## 总结论

**有条件通过（编译 / 运行期真值待云端 CI）**：人物 Sheet 从 `DetailBodyLines` 通用摘录占位升级为 §5.2 五段固定顺序；装配抽成非 Composable 纯函数 `buildPersonSheetSections(request, resolver)`，Composable 只做渲染；六路取值 `runCatching` 兜底，空段省略、五段全空落「无载」；kotlin-syntax-lint 三文件 PASS、孤儿门禁 PASS、新增文件 403 行（≤600）；编译、真机渲染与点击切换真值以云端 CI 为准，本回执不替 CI 背书。

## 一、任务与范围

切片-11 §5.2 人物 Sheet 固定五段（顺序铁律不可调换）：① 本段行为（一句加粗）→ ② 本段同场人物（纯文本每人一行，点一下切过去）→ ③ 本书时间轴（首次出场→关键事迹→末次）→ ④ 档案（本名/字/号/封号/生卒/谱系 表格对齐）→ ⑤ 同名的其他 N 人 ›。段间云灰 1px 分隔线，色基 `ComponentPalette.COLOR_DIVIDER`。

覆盖口径：

1. **① 本段行为**：取 `request.excerpt` 首句；为空回退 `request.detail` 首行；再无则该段省略。首句按句读标点（。！？!?；;）截断，无句读取整行。
2. **② 本段同场人物**：`coAppearedPersonIds(selfId ?: token, 8)`，前 8 人；展示名走档案主键查名，查不到兜底「人物#」+ 尾 6 位；每行点击经既有 `onLinkSelected` 回传名字。
3. **③ 本书时间轴**：`appearancesOf(name)` 按当前书过滤（`request.bookId` 回退 `ReadBook.book.bookUrl`），`order` 升序；首次出场 → `profile.notableEvent` 关键事迹 → 末次出场；单条出场首末同条不重复。
4. **④ 档案**：本名 / 字 / 号 / 封号 / 生卒 / 谱系六行左标签右值；值缺失显「—」；六字段全空才整段省略。
5. **⑤ 同名的其他 N 人 ›**：`candidatesOf(token)` 剔除本人；N=0 整段省略；标题随 N 计数（N=1 显「同名的其他 1 人 ›」）。

## 二、改动清单（文件 + before/after）

### 2.1 新增 `app/src/main/java/io/legado/app/ui/book/read/ink/PersonSheetSections.kt`（403 行，lint PASS）

- `PersonSectionKind` 枚举（L36-41）：五段顺序即规格铁律。
- `PersonSheetSection` 数据模型（L51）：`kind / title / lines / labels / links / boldFirst`，非 Composable。
- `PersonSheetResolver` 接口（L64）：档案 / 出场 / 共现 / 候选 / 展示名 / 当前书六路出口；`DefaultPersonSheetResolver`（L86）薄委托 `PersonDirectory` / `PersonProfile` / `ReadBook` 既有门面。
- `buildPersonSheetSections(request, resolver)` 纯函数（L123）：五段装配，每路取值 `runCatching` 收敛；空段不入列。
- 私有装配：`actionLine`（L161）/ `castSection`（L172）/ `timelineSection`（L193）/ `archiveSection`（L234）/ `doubletSection`（L277）。
- 渲染层：`PersonSheetSectionList`（L307）/ `ArchiveRow`（L363）/ `PersonSheetDivider`（L394，色基 L397）。

### 2.2 `ReaderSheetOverlay.kt`（+17/-2）

- `PersonSheetBody`（L75）：装配改走 `buildPersonSheetSections(request, DefaultPersonSheetResolver)`（L82）；内容槽空段落 `HalfSheetFallback.MISSING_TEXT`，非空交 `PersonSheetSectionList`（L101）。
- 纪年 / 字词 / 地名三个调用点仍走 `DetailBodyLines`，未动；`DetailBodyLines` 保留。

### 2.3 `ReaderDetailRequest.kt`（+7/-0）

- 末尾追加可选字段 `personId: String? = null`、`bookId: String? = null`、`chapterId: String? = null`（L54-56），KDoc 同步（L41-44）。

### 2.4 为什么现有字段不够（扩展前证据）

- 既有字段仅 `kind / token / year / excerpt / detail / source / placeOthers`（ReaderDetailRequest.kt:42-50 基线）；`token` 是原文称呼（别名 / 字 / 号可能撞称），不是稳定主键。
- main 调用方仅四处（`grep -rn "ReaderDetailRequest(" app/src/main`）：ContentTextView.kt:585（YEAR）、`:619`（PERSON）、`:632`（PLACE）、`:1361`（CHAR）；PERSON 一处只传 `token = nm.name`、`year = nm.anchorYear`、`excerpt = lineText`、`detail = body`，无主键、无书号、无章号。
- 解析结果 `NameResolver.Hit`（NameResolver.kt:14-29）字段为 `name / kind / meta / detail / pinyin / wlat / wlng / placeId / placeKind / tier / others / anchorYear`，**无 personId**（`placeId` 仅地名）；`detail` 正文是 `〔meta〕+ nm.detail` 散文（ContentTextView.kt:607-612），未编码主键。
- 结论：现有字段无法表达档案稳定主键（共现 / 同名剔除本人需要 personId）与当前书标识（时间轴按当前书过滤需要 bookId）；故按任务约束追加三个带默认值的可空字段。测试侧四处调用（ReaderSheetExitGateTest / ReaderSheetStateRestoreTest / ReaderSheetStateTest / SheetExitPhaseGate*Test）全部命名传参，默认值兜底，零改动。

## 三、grep 证据（真实输出）

```
$ grep -n "PersonSectionKind.ACTION\|PersonSectionKind.CAST\|PersonSectionKind.TIMELINE\|PersonSectionKind.ARCHIVE\|PersonSectionKind.DOUBLETS" app/src/main/java/io/legado/app/ui/book/read/ink/PersonSheetSections.kt
136:            kind = PersonSectionKind.ACTION,
185:        kind = PersonSectionKind.CAST,
205:        return PersonSheetSection(PersonSectionKind.TIMELINE, "本书时间轴", emptyList())
221:    return PersonSheetSection(PersonSectionKind.TIMELINE, "本书时间轴", lines)
248:        return PersonSheetSection(PersonSectionKind.ARCHIVE, "档案", emptyList())
254:        kind = PersonSectionKind.ARCHIVE,
286:        return PersonSheetSection(PersonSectionKind.DOUBLETS, "", emptyList())
292:        kind = PersonSectionKind.DOUBLETS,
```

```
$ grep -n "internal fun buildPersonSheetSections\|interface PersonSheetResolver\|object DefaultPersonSheetResolver\|fun PersonSheetSectionList" app/src/main/java/io/legado/app/ui/book/read/ink/PersonSheetSections.kt
64:internal interface PersonSheetResolver {
86:internal object DefaultPersonSheetResolver : PersonSheetResolver {
123:internal fun buildPersonSheetSections(
307:internal fun PersonSheetSectionList(
```

```
$ grep -n "runCatching" app/src/main/java/io/legado/app/ui/book/read/ink/PersonSheetSections.kt
128:    val profile = runCatching { resolver.profileOf(name, request.personId) }.getOrNull()
178:    val co = runCatching { resolver.coAppeared(key, CAST_LIMIT) }
181:        runCatching { resolver.displayNameOf(pid) }
199:    val records = runCatching { resolver.appearancesOf(name) }.getOrElse { emptyList() }
201:        ?: runCatching { resolver.currentBookId() }.getOrNull().orEmpty()
282:    val candidates = runCatching { resolver.candidatesOf(name) }
```

```
$ grep -n "personId: String? = null\|bookId: String? = null\|chapterId: String? = null" app/src/main/java/io/legado/app/ui/book/read/page/ReaderDetailRequest.kt
54:    val personId: String? = null,
55:    val bookId: String? = null,
56:    val chapterId: String? = null,
```

```
$ grep -n "colorDivider\|0x[0-9A-Fa-f]\{8\}" app/src/main/java/io/legado/app/ui/book/read/ink/PersonSheetSections.kt
303: * [ComponentPalette.COLOR_DIVIDER]（经 [ComponentTokens.colorDivider] 令牌透出，不内联 hex）。
397:            color = ComponentTokens.colorDivider,
```

```
$ python3 data_scripts/kotlin-syntax-lint.py app/src/main/java/io/legado/app/ui/book/read/ink/PersonSheetSections.kt app/src/main/java/io/legado/app/ui/book/read/ink/ReaderSheetOverlay.kt app/src/main/java/io/legado/app/ui/book/read/page/ReaderDetailRequest.kt
KOTLIN-LINT: PASS（3 个文件）
```

```
$ python3 data_scripts/check-orphan-entries.py
ORPHAN-ENTRIES: PASS（扫描声明 19 个，孤儿 0）
```

```
$ git diff --stat -- app/src/main
 .../legado/app/ui/book/read/ink/ReaderSheetOverlay.kt | 19 +++++++++++++++++--
 .../app/ui/book/read/page/ReaderDetailRequest.kt      |  7 +++++++
 2 files changed, 24 insertions(+), 2 deletions(-)
```

```
$ git diff --numstat -- app/src/main
17	2	app/src/main/java/io/legado/app/ui/book/read/ink/ReaderSheetOverlay.kt
7	0	app/src/main/java/io/legado/app/ui/book/read/page/ReaderDetailRequest.kt
（PersonSheetSections.kt 为未跟踪新文件，403 行）
```

```
$ git status --porcelain app/src/main
 M app/src/main/java/io/legado/app/ui/book/read/ink/ReaderSheetOverlay.kt
 M app/src/main/java/io/legado/app/ui/book/read/page/ReaderDetailRequest.kt
?? app/src/main/java/io/legado/app/ui/book/read/ink/PersonSheetSections.kt
```

## 四、二阶 / 三阶影响

- **直接效果**：人物 Sheet 五段按规格顺序落槽；占位 `DetailBodyLines` 不再服务人物入口，其余三入口不变。
- **二阶（受影响接口 / 调用方）**：`ReaderDetailRequest` 新增三个可空可选字段，data class 既有构造与命名调用全部兼容；`PersonDirectory.coAppearedPersonIds / appearancesOf`、`PersonProfile.candidatesOf / profileOf` 均为既有公开门面，签名零变化；`onLinkSelected` 回调通道沿用既有签名（回传名字），宿主重查口径不动。
- **三阶（用户行为 / 复杂度 / 维护成本）**：读者点人名后看到行为 → 同场 → 时间轴 → 档案 → 同名的固定结构，认知路径稳定；新增概念仅「resolver 出口 + 分区模型」两层，命名直述用途；新文件 403 行，远低于 600 行棘轮上限。
- **竞态推演**：装配在组合期同步完成（纯读单例，出场表 / 档案层自持锁），不引入新协程 / 新线程；`runCatching` 把单例查询异常收敛为空段，不阻断 Sheet 弹起；出场表跨书裁剪 / 淘汰发生在读侧快照之外，本层只读不写，不与登记路径争锁。

## 五、自查反例（先假设本方案错误，找反例）

- **反例 1 · 现有字段其实能编码 personId**：已扫四处 main 调用与 `Hit` 全字段，`detail` 为散文、无主键编码位；`token` 是可撞称的称呼。若未来 detail 协议改为带主键串，应回读本回执 §2.4 证据再裁决是否撤字段——回退条件已记锚点卡 §三。
- **反例 2 · 五段顺序被空段打乱**：纯函数按枚举顺序依次 `+=`，空段只是不入列，剩余段相对次序不变；`validate` 类顺序校验在既有 `HalfSheetContent` 模型上，本模型以枚举序 + 行号单调双保险。
- **反例 3 · 同名候选把本人算进 N**：⑤ 按 `personId == selfId` 剔除；`selfId` 取档案主键，回退 `request.personId`。边界：档案查不到且 `personId` 为 null 时无法识别人本人，候选不剔除（保守不删人，宁可多列不误删），该边界已列入未验证项。
- **反例 4 · 当前书过滤误删跨书记录**：`bookId` 空（请求未带且 `ReadBook.book` 不可定位）时过滤器跳过，跨书记录保留；不会拿空串去匹配空 bookId 桶。
- **反例 5 · 档案全空仍出六行「—」**：规格要求「整段无任何字段时才省略」；实现先判六值全空返空段，否则六行齐显、缺值「—」，与规格逐字对齐。
- **反例 6 · 共现查询传入称呼而非主键**：`coAppearedPersonIds` 内部本就走 `profileOf(personId) ?: normalize` 归一（AppearanceTable.kt:142），称呼入参与既有详情页 / 气泡口径一致，不另造归一链。

## 六、认知成本

- 接手者读 `PersonSheetSections.kt` 类注释即可看清：上半文件纯数据 / 纯函数（可测），下半文件 Composable 渲染；resolver 接口是唯一数据出口，测试注入桩即可覆盖空表。
- 未跨文件拆分、未改既有 `HalfSheetContent` 模型；档案标签列 `labels` 是本模型为「表格对齐」加的唯一附加字段，其余段为空。

## 七、未验证项

1. **编译面**：未本地执行，真值待云端 CI；新文件 import、internal 可见性、`RowScope.weight` 扩展、委托调用只有编译器能终判，本回执不替 CI 背书。
2. **运行期真值**：五段渲染、点击同场 / 同名切换、空段省略与「无载」兜底未上机；待真机或截图基建回填。
3. **新字段消费方**：`ContentTextView` 不在本单文件域，`personId / bookId / chapterId` 暂无 main 调用填值；现走称呼与 `ReadBook` 回退口径，待后续接线单灌入。
4. **纯函数单测**：本单未补 JVM 用例；resolver 桩注入路径已留，测试单另派。
5. 工作区存量他单改动（data_scripts、docs 多份、其他 kt）不属本单范围，未在本回执内核验。

## 八、新发现问题

1. **状态：待裁**。`NameResolver.Hit` 不带 personId，人物入口拿不到稳定主键；现装配层用称呼归一兜底，撞称场景下同场 / 同名剔除本人可能失准。是否在解析层补主键回传，留待后续裁决（交人物解析域）。
2. **状态：已入队**。`buildPersonSheetSections` 纯函数尚无 JVM 单测（空表 / 坏数据 / 单条出场 / 同名仅本人 / 全空兜底五类边界）；随后续测试单挂账补齐。
3. **状态：已闭环**。§5.2 五段顺序、空段省略、段间令牌分隔线、档案缺值「—」、五段全空落「无载」均已落代码；lint 三文件 PASS、孤儿门禁 PASS。
4. **状态：判废**。本单不改 `InkHalfSheet` 容器、不复用旧 `HalfSheetContent` 模型重排、不接线 `ContentTextView` 传新字段（文件域红线）；不补第二套颜色 / 字号常量。
5. **状态：已处置**。`chapterId` 字段现装配层不消费，已在 KDoc 标明「预留定位用」；待章级定位需求落地时再接，不留旧格式兼容层。

## 九、红线核对

- 文件域：仅 `PersonSheetSections.kt`（新增）/ `ReaderSheetOverlay.kt` / `ReaderDetailRequest.kt` + 本单 docs；未碰 `InkHalfSheet` / `ReaderSheetExitGate` / `InkReadActivity` / `PersonDetailActivity` / 既有测试件。
- 未 `git add` / `commit` / `push`；未跑 gradle / kotlinc / javac / 单测。
- 未改纪年 / 字词 / 地名三入口；`DetailBodyLines` 保留供其使用。
