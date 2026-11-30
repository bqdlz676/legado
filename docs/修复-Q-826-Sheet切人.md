# 修复回执 · Q-826 Sheet 切人（人物半屏 Sheet 同场人物 / 同名候选就地切换）

- 任务号：Q-826
- 线=功能 F（禁改配色 / 渐变 / 圆角 / 间距 / 动效曲线，未新增任何视觉参数）
- 改动文件：`app/src/main/java/io/legado/app/ui/book/read/ink/PersonSheetSections.kt`（+16/-2）；`app/src/main/java/io/legado/app/ui/book/read/ink/ReaderSheetState.kt`（+26/-1）；`app/src/main/java/io/legado/app/ui/book/read/ink/ReaderSheetOverlay.kt`（+53/-5）；新增测试 `app/src/test/java/io/legado/app/ui/book/read/ink/PersonSheetLinkTest.kt`（113 行）；锚点卡 `docs/锚点/Q-826-Sheet切人.md`；队列 / 台账各追加一行。
- 未验证项：未本地编译（禁跑 gradle / kotlinc / javac），未跑 JVM 单测，未真机渲染；编译、单测与交互真值以云端 CI 为准，本回执不替 CI 背书。

锚点卡：docs/锚点/Q-826-Sheet切人.md

## 守则回执

- 指纹（实跑 `python3 data_scripts/check-onboarding.py --emit` 现取）：docs/机制-总控必读.md=87ee0e769078；docs/机制-子代理必读.md=393f2d9f249f；docs/机制-验收代理必读.md=aed62135458c；docs/机制-文档子代理必读.md=1ff00f6633c3；docs/规范-工作模范样板.md=6ed1f64fac43
- 逐字引用 1：「**禁 git 写操作**：不许 add/commit/push/revert/checkout——提交由总控统一做。」（docs/机制-子代理必读.md:13）
- 逐字引用 2：「**文件域独占**：只碰任务书白名单里的文件；工作区里别人未提交的改动（`git status` 里不是你的）**不许删、不许改、不许提交**。」（docs/机制-子代理必读.md:15）
- 逐字引用 3：「**Kotlin 语法预检必跑**：`python3 data_scripts/kotlin-syntax-lint.py <你的文件>` 必须 PASS。」（docs/机制-子代理必读.md:73）
- 逐字引用 4：「**禁本地编译**：不许跑 gradle / kotlinc / assemble。编译只在云端 CI 发生。」（docs/机制-子代理必读.md:14）
- 适用条款：子代理必读 §0 R57 一条缺陷一单（只打通人物切人链路，地名候选等既有边界进「新发现问题」节不动手）；子代理必读 §1 证据链（grep 真实输出 + 未验证项显式声明）；子代理必读 §7-1 Kotlin 语法预检必跑；子代理必读 §7-5 新公开入口自证接线（`switchPerson` / `PERSON_LINK_PREFIX` 调用方 grep 回证）；样板 §1 禁本地编译；样板 §9 每处改动 grep -n 贴真实输出。

## 总结论

**有条件通过（编译 / 运行期真值待云端 CI）**：人物 Sheet ② 同场人物行与 ⑤ 同名候选行的 `links` 由「等于展示名」改为编码 `person:<主键>`；状态层新增 `switchPerson(next)` 保持 OPEN 在场态就地替换请求，不进两段式关闭链路、不重采快照；覆盖层新增 `handleSheetLink` 本地分派——人物前缀本地换人不外抛，其余 query 照旧回传外部回调，四个 body 调用点统一走同一分派口。kotlin-syntax-lint 四文件 PASS，孤儿门禁 0 无引用，problem-finding PASS；编译与真机交互以云端 CI 为准。

## 一、任务与范围

问题（已实证，不重新论证）：切片-11 §5.2 ②「本段同场人物（纯文本列表，每人一行，点一下切过去）」、⑤「同名的其他 N 人 ›」应能切到那个人；基线 `PersonSheetSections.kt` 的 `castSection` / `doubletSection` 里 `links = lines`（无主键），`ReaderSheetOverlay.kt` 的 `onLinkSelected` 注释自承「遗留通道暂无候选映射时为空操作」，点击是死路。

本单范围：只打通「人物 → 人物」半屏内切人，全程不关窗、不跳正文；不改数据层、不改档案 / 出场 / 共现查询口径，不改任何视觉参数。

## 二、改动清单（文件 + before/after）

### 2.1 `PersonSheetSections.kt`：链接载荷编码主键

- 新增常量与编码 helper（:117-121）：
  - `internal const val PERSON_LINK_PREFIX = "person:"`，装配层与覆盖层两层共用，禁止两处各写一遍字面量。
  - `private fun personLinkOrEmpty(personId: String): String`：主键非空 → `PERSON_LINK_PREFIX + it`；空白主键 → 空串（沿用既有「空串表示该行不可点」契约）。
- CAST 段（:194）：`val links = co.map { (pid, _) -> personLinkOrEmpty(pid) }`；`lines` 装配逻辑（:190-192）一字未动，展示文案不经链接载荷。
- DOUBLETS 段（:303）：`val links = others.map { other -> personLinkOrEmpty(other.personId) }`；`lines`（:300-302）逐字保留候选本名 / 兜底文案。
- before：两处构造均为 `links = lines`（展示名直填 query）。after：`links = links`（主键编码），`lines` 不变。

### 2.2 `ReaderSheetState.kt`：保持开窗的切换入口

- 新增 `fun switchPerson(next: ReaderDetailRequest)`（:163-169）：
  - 闸：`if (!isOpen || isExiting) return`——仅 OPEN 在场可见态才切；EXITING / REMOVED / 未开态直接 return，不抛异常、不改阶段。
  - 替换负载：`exitGate.open(next)` 在场登记入口幂等回落 OPEN，只把保留槽负载换成 `next`；`this.request = next`。
  - 不调 `dismiss` / `finishExitAnimation`，不触发离场动画；阶段停留 OPEN，`isComposed` 恒 true；守卫快照基线 `snapshotBefore` 原样保留，不重采弹起前快照。
- KDoc 补注（:55-57）：Q-826 后唯一的开着 Sheet 就地切换通道是 `switchPerson`（仅限人物链路），不改变 `open` 的 B20 拒收口径。
- 本类无滚动位移字段（阅读滚动 / 选中 / 下划线归宿主），无字段需归零；内容从顶部重新开始由覆盖层按新请求重组列表实现。

### 2.3 `ReaderSheetOverlay.kt`：本地分派口 `handleSheetLink`

- 四个 body 调用点（:73-76）统一把外部 `onLinkSelected` 换成本地 `handleLink`：PERSON / YEAR / CHAR / PLACE 同一分派口，不只接 PERSON 一处。
- 新增私有 `handleSheetLink(link, request, state, onLinkSelected)`（:90-119）：
  - 不以 `PERSON_LINK_PREFIX` 开头 → 原样 `onLinkSelected(link)`，其余三类 Sheet 既有行为零改动。
  - 前缀命中 → 剥前缀取主键；主键空白防御性回落外抛；展示名经 `DefaultPersonSheetResolver.displayNameOf(pid)` 回查，为空再按「人物#」+ 尾 6 位兜底（同装配层口径）。
  - 新请求：`kind = PERSON`、`token = 展示名`、`personId = 主键`、`bookId / chapterId / source` 沿用当前 request；调 `state.switchPerson(next)`，不外抛宿主。
- 取名依据（已写进函数 KDoc :84-87）：既有 `PersonSheetSectionList` 回调只透传 link、不透出行内展示文本，故按主键回查档案取名；查不到走兜底，不凭姓名猜身份。

### 2.4 测试件 `PersonSheetLinkTest.kt`（113 行，JUnit4，纯 JVM）

- 桩 `StubResolver` 注入共现对、候选档案、取名表，不直连 `PersonDirectory` 单例。
- 用例 1「CAST 段 links 前缀与 personId 对齐 空主键行为空串」：断言 links = `person:p-001111` / `""` / `person:p-002222`；lines 与桩取名逐字相等（`曹操` / `人物#` / `刘备`）。
- 用例 2「DOUBLETS 段 links 与候选 personId 对齐 lines 逐字保留」：本人剔除后两条候选 links = `person:p-333333` / `""`；lines = `孔甲` / `孔乙`，标题 `同名的其他 2 人 ›` 逐字保留。
- 同目录 `PersonSheetSectionsTest.kt`（Q-825 另一代理件）未修改。

## 三、grep 证据（实跑输出）

### 3.1 常量单点定义与两层引用

```
$ grep -n 'PERSON_LINK_PREFIX\|personLinkOrEmpty' app/src/main/java/io/legado/app/ui/book/read/ink/PersonSheetSections.kt
117:internal const val PERSON_LINK_PREFIX = "person:"
120:private fun personLinkOrEmpty(personId: String): String =
121:    personId.takeIf { it.isNotBlank() }?.let { PERSON_LINK_PREFIX + it }.orEmpty()
194:    val links = co.map { (pid, _) -> personLinkOrEmpty(pid) }
303:    val links = others.map { other -> personLinkOrEmpty(other.personId) }

$ grep -n 'PERSON_LINK_PREFIX' app/src/main/java/io/legado/app/ui/book/read/ink/ReaderSheetOverlay.kt
81: * 请求交 [ReaderSheetState.switchPerson] 保持开窗就地换人；其余 query 原样回传外部
96:    if (!link.startsWith(PERSON_LINK_PREFIX)) {
100:    val pid = link.removePrefix(PERSON_LINK_PREFIX)
```

### 3.2 旧 `links = lines` 清零

```
$ grep -n 'links = lines' app/src/main/java/io/legado/app/ui/book/read/ink/PersonSheetSections.kt
（无命中）
```

### 3.3 状态层切换入口与离场链路隔离

```
$ grep -n 'fun switchPerson\|!isOpen || isExiting\|exitGate.open(next)' app/src/main/java/io/legado/app/ui/book/read/ink/ReaderSheetState.kt
163:    fun switchPerson(next: ReaderDetailRequest) {
165:        if (!isOpen || isExiting) return
167:        exitGate.open(next)

$ sed -n '163,169p' ReaderSheetState.kt  # 函数体内无 dismiss / finishExitAnimation / beginExit 调用
```

### 3.4 四个 body 调用点统一分派

```
$ grep -n 'handleLink)\|state.switchPerson(next)' app/src/main/java/io/legado/app/ui/book/read/ink/ReaderSheetOverlay.kt
73:        ReaderDetailKind.PERSON -> PersonSheetBody(request, visible, onDismiss, handleLink)
74:        ReaderDetailKind.YEAR -> YearSheetBody(request, visible, onDismiss, handleLink)
75:        ReaderDetailKind.CHAR -> CharSheetBody(request, visible, onDismiss, handleLink)
76:        ReaderDetailKind.PLACE -> PlaceSheetBody(request, visible, onDismiss, handleLink)
118:    state.switchPerson(next)
```

### 3.5 新公开入口自证接线（§7-5）

```
$ grep -rn 'switchPerson' app/src/main --include=*.kt
ReaderSheetState.kt:163:    fun switchPerson(next: ReaderDetailRequest) {
ReaderSheetOverlay.kt:118:    state.switchPerson(next)

$ python3 data_scripts/check-orphan-entries.py --list
扫描声明 19 个；无外部引用 0 个：
```

### 3.6 机检原文

```
$ python3 data_scripts/kotlin-syntax-lint.py <四文件>
KOTLIN-LINT: PASS（4 个文件）

$ python3 data_scripts/check-problem-finding.py
PROBLEM-FINDING: PASS（现行通过 179 份 / 历史豁免 6 份 / 基线豁免 0 份 / 判红 0 份）
```

## 四、二阶 / 三阶影响推演

1. **切换人物后时间轴**：③ 时间轴按新请求的 token / personId 重新走 `appearancesOf(name)` 装配，`bookId` 沿用当前书过滤出场；旧人的出场记录不残留到新时间轴，顺序仍为首次 → 关键事迹 → 末次。
2. **切换人物后同名段**：⑤ 候选按新名字 `candidatesOf` 重算，本人以新 `personId` 剔除；切到的新人若仍有同名者，可在同一开窗会话内连续再点，链路不依赖重开 Sheet。
3. **切换后离场链路**：切换全程停留 OPEN，`beginExit` / `finishExitAnimation` 均未被触碰；随后用户下拉关闭时，`dismiss` 正常走两段式离场，离场段保留的是切换后那个人的请求，动画收束后照常摘子树。
4. **关闭后快照**：`snapshotBefore` 仍是首次弹起前采的基线，切人不改阅读页；关闭后 §5.4「阅读位置、滚动位置、下划线一字不差」比对仍按首开基线执行，切换链路不回写宿主任何阅读状态。

## 五、反例与边界（假设方案错误，找推翻证据）

- **空 personId**：共现对 / 候选档案主键为空白时，links 给空串，该行挂不可点手势，不产出 `person:` 空载荷；测试用例 1 / 2 各覆盖一处。
- **主键查不到档案**：`displayNameOf` 回退「人物#尾6位」，覆盖层再兜一层同口径；不凭姓名猜身份，不崩、不留空白态。
- **离场动画中 / 已关闭态误触**：`switchPerson` 内 `!isOpen || isExiting` 早退，阶段不动、基线不动、不抛异常；手势层在 visible=false 期间本就不可点，属双保险。
- **非人物前缀 query**：直接回落外部 `onLinkSelected`，纪年 / 字词 / 地名三类既有回跳行为与基线逐字一致。
- **若 `exitGate.open(next)` 在 OPEN 态有副作用**：复核基类 `enterOpen()` 仅把 phase 置 OPEN（幂等），不计数拒收、不清负载；唯一写入是 `retainedRequest = next`，正是覆盖层内容源所需。

## 六、认知成本

- 新增概念一个：链接载荷前缀 `person:`（常量单点定义，两层共用）；新增公开入口一个 `switchPerson`（与 `open` 并列为两条独立通道，KDoc 已写清边界）。
- 未新增抽象层、未改接口签名；接手人只需理解「装配层编码主键 → 覆盖层按前缀分派 → 状态层就地换请求」一条直链。

## 七、未改动面

- `PersonSheetResolver` 接口、`ReaderDetailRequest` 字段定义、`help/person/**` 数据层、`InkHalfSheet` 组件、既有四类 Sheet 正文渲染逻辑零改动；未新增 import（`runCatching` 为 Kotlin 标准库），未内联色值，未动任何配色 / 圆角 / 间距 / 动效曲线。

## 新发现问题

1. 切人后 ① 本段行为摘录未重采：新请求 `excerpt` / `detail` 置默认空串，新人「本段行为」段省略；如需展示新人当前段行为，需宿主按新 `personId` 重采摘录 —— 已入队（待后续派单补采集链路，本单不扩面）。
2. 链接载荷未透出行内展示原文，标题名依赖主键回查档案；若档案在会话期间被改动，标题名与上一行旧展示名可能短暂不一致 —— 待裁（是否要把行文本随 link 一并透出，留待验收 / 后续单定夺）。
3. 地名同名候选行（`DetailBodyLines` 纯文本渲染）基线本就未挂链接手势，不在本单人物切人范围内 —— 判废（本单不扩面，地名链路若需回跳另立项）。
