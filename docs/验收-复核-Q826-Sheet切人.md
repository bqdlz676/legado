# 验收-复核-Q826 Sheet 切人（人物半屏 Sheet 同场 / 同名就地换人，独立验收）

锚点卡：docs/锚点/Q-826-Sheet切人.md（只读）
规格原文：docs/落文-规格切片/切片-11-半屏Sheet.md §5.2（L20 / L26）、§5.4（L32，逐字对照）

## 机器头

- 任务号：Q-829（独立验收代理；被验写码单 Q-826）
- 线＝功能 F：有条件通过（编译面待 CI）
- 被验 commit：`fc7fac99`（代码提交 `feat(Q-826): 人物 Sheet 内点同场/同名就地切人，不关窗不跳正文`；父提交 `f704b789`）；判定集严格限定 `git diff f704b789 fc7fac99 -- app/src/main app/src/test`，工作区其余在途改动不纳入本单判定。
- 判定结论：**有条件通过（编译面待 CI）**——静态九项判据全部销项成立；本单含新增文件 + 新增 import + 新增公开方法签名，按验收硬规最高只能判「有条件通过（编译面待 CI）」，禁止判 PASS。

## ANCHOR-ACK

1. 任务首行逐字：你是独立验收代理。只判不改：不许改任何 Kotlin / 文档，不许 git add/commit/push/checkout，不许跑 gradlew/gradle/javac/kotlinc 与本地单测。仓库 `/home/user/Doubao/chats/38454122521460994/legado`，分支 `wip/q549-q553-20261129`；被验提交 `fc7fac99`，判定集 `git diff f704b789 fc7fac99 -- app/src/main app/src/test`。
2. 绝对路径：
   - /home/user/Doubao/chats/38454122521460994/legado/docs/验收-复核-Q826-Sheet切人.md（本报告）
   - /home/user/Doubao/chats/38454122521460994/legado/docs/锚点/Q-826-Sheet切人.md（规格锚点卡，只读）
   - /home/user/Doubao/chats/38454122521460994/legado/docs/落文-规格切片/切片-11-半屏Sheet.md（规格原文，只读）
   - /home/user/Doubao/chats/38454122521460994/legado/app/src/main/java/io/legado/app/ui/book/read/ink/PersonSheetSections.kt（被验，只读）
   - /home/user/Doubao/chats/38454122521460994/legado/app/src/main/java/io/legado/app/ui/book/read/ink/ReaderSheetState.kt（被验，只读）
   - /home/user/Doubao/chats/38454122521460994/legado/app/src/main/java/io/legado/app/ui/book/read/ink/ReaderSheetOverlay.kt（被验，只读）
   - /home/user/Doubao/chats/38454122521460994/legado/app/src/test/java/io/legado/app/ui/book/read/ink/PersonSheetLinkTest.kt（被验，只读）
3. 边界声明：本验收全程只读——未改任何 Kotlin / 文档（本报告与队列台账登记除外），未做 git add/commit/push/checkout/revert，未跑 gradlew/gradle/javac/kotlinc/本地单测；所有代码取证行号均按 `git show fc7fac99:<path>` 提交快照复核，不采工作区漂移版本。工作区另有 Q-823/Q-824/Q-827/Q-828 等在途与并发改动（含 `PersonDetailActivity.kt`、`help/person/`、`InkBubble.kt`、`PersonSheetSectionsTest.kt`），均不在判定集，未复核、不归因本单。
4. 第一步命令：`git status --porcelain`、`git log --oneline --parents -3 fc7fac99`、`git diff --numstat f704b789 fc7fac99 -- app/src/main app/src/test` 取 HEAD 与改动面；再按九项判据逐项自取数（提交版四文件全文、diff 全量、指定 grep、证据包与门禁脚本）。

## 守则回执

- 指纹（验收方实跑 `python3 data_scripts/check-onboarding.py --emit` 现取，磁盘复算一致）：docs/机制-总控必读.md=87ee0e769078；docs/机制-子代理必读.md=393f2d9f249f；docs/机制-验收代理必读.md=aed62135458c；docs/机制-文档子代理必读.md=1ff00f6633c3；docs/规范-工作模范样板.md=6ed1f64fac43
- 逐字引用 1：「自己算行数、字节、`sha256`、`mtime`；自己写脚本比对」（docs/机制-验收代理必读.md:24）
- 逐字引用 2：「编译与单测真值只由云端 CI 给。」（docs/规范-工作模范样板.md:17）
- 逐字引用 3：「没贴的视为未改，验收代理直接判 FAIL。」（docs/规范-工作模范样板.md:60）
- 逐字引用 4：「判 PASS 等于替 CI 背书，属于越权。」（docs/机制-验收代理必读.md:89）
- 适用条款：验收必读 §1 独立性（不采信写码方自评，计数与结论自己重算）；§2 逐字对照（规格 / 契约 / 判据三类禁压缩）；§3 自己取数（命令 + 真实输出）；§9 编译面（本单新增文件 + 新增 import + 新增公开方法签名，结论最高「有条件通过（编译面待 CI）」）；§10 证据包（先跑 acceptance-evidence.py 并贴原样输出）；§11 提交验收走 `--rev` 快照；样板 §1 禁本地编译；样板 §9 每处改动 grep -n 贴真实输出；样板 §10 计数现场实测。

## 一、总结论与「必须由 CI 判的面」

**一句话结论：有条件通过（编译面待 CI）。** 九项静态判据逐项销项成立，未发现实质阻断缺陷；编译、单测运行期、Compose 组合期行为以云端 clean 编译 + 全量单测为准，本验收不替 CI 背书。

必须由 CI 判的面（沙箱静态不可判，逐条列出）：

1. 新增测试件 `PersonSheetLinkTest.kt` 对 `PersonProfile` / `PersonSource.Classic` / `ReaderDetailRequest` / `ReaderDetailKind` 的构造签名与类型推断是否咬合（静态比对字段名一致，真重载解析 / 可空性只有编译器能判）。
2. 桩 `StubResolver` 六方法 override 签名与 `PersonSheetResolver` 接口是否逐字一致（返回类型 / 可空标注），编译期才查得出 override 不匹配。
3. `internal const val PERSON_LINK_PREFIX` 同包可见性：覆盖层 / 测试件同包引用是否通过 internal 访问校验。
4. 新公开方法 `ReaderSheetState.switchPerson(next: ReaderDetailRequest)` 的调用咬合（`ReaderSheetOverlay.kt:118`）与公开 API 面无签名冲突。
5. JUnit4 依赖在 `testImplementation` 作用域可用（既有 Q-825/Q-828 测试同口径，静态假定成立）；两个 `@Test` 在 JVM 单测链路真实跑绿。
6. Compose 组合期：换人后 `PersonSheetBody` 按新请求重组列表、`visible` 保持 true、不播离场 / 入场动画——属组合期运行行为，静态不可判，待 CI 组装级与后续真机复核。

## 二、逐项销项（九项，逐条给自取证据）

### 项 1 · 链接编码（CAST / DOUBLETS links 与 lines 逐行对齐；主键编码；空主键空串；lines 文案逐字未改）—— PASS

规格回源：切片-11 L20「② 本段同场人物（纯文本列表，每人一行，点一下切过去）」；L26「⑤ 同名的其他 N 人 ›」。

- 前缀单点定义：`PersonSheetSections.kt:117` `internal const val PERSON_LINK_PREFIX = "person:"`；`grep -rn '"person:"' app/src/main/java/io/legado/app/ui/book/read/ink/` 仅命中 :117 一处，无第二份硬编码前缀。
- 编码函数：`PersonSheetSections.kt:120-121`
  - `private fun personLinkOrEmpty(personId: String): String = personId.takeIf { it.isNotBlank() }?.let { PERSON_LINK_PREFIX + it }.orEmpty()`
  - 主键非空 → `person:<pid>`；主键空白 → `.orEmpty()` 给空串（沿用「空串表示该行不可点」既有契约，`PersonSheetSections.kt:47`）。
- CAST 段对齐：lines 源 `PersonSheetSections.kt:189` `val lines = co.map { (pid, _) -> … }`；links 源 `:194` `val links = co.map { (pid, _) -> personLinkOrEmpty(pid) }`。同一列表 `co`、同一迭代顺序，逐行对齐。
- DOUBLETS 段对齐：lines 源 `:299` `val lines = others.map { other -> … }`；links 源 `:303` `val links = others.map { other -> personLinkOrEmpty(other.personId) }`。同一列表 `others`、同一迭代顺序，逐行对齐。
- lines 展示文案父子逐字一致（`git diff` 证明）：判定集 diff 中 CAST / DOUBLETS 两处仅删除旧 `links = lines,` 两行、新增 `links` 映射两行；`lines =` / `title =` / 兜底名表达式无任何 `-` 行。剔行号后父子比对命令与结论：
  - 命令：`diff <(grep -E "title =|val lines|lines =|displayNameOf|人物#|other.name" /tmp/q826/parent-Sections.kt | sed -E 's/^[0-9]+://') <(grep -E "title =|val lines|lines =|displayNameOf|人物#|other.name" /tmp/q826/PersonSheetSections.kt | sed -E 's/^[0-9]+://')`
  - 输出：空（`LINES-TEXT-IDENTICAL: 剔行号后 lines/title/兜底文案父子逐字一致`）。
- 标题文案逐字未改：`:197` `"本段同场人物"`；`:306` `"同名的其他 ${others.size} 人 ›"`（含 › 符号，与规格 L26 一致），父提交同文案。

### 项 2 · 就地切人语义（非 OPEN 早退；替换后 isOpen / exitRequest 非空；isExiting 不置真；无越权重置；基线快照不重采）—— PASS

落点：`ReaderSheetState.kt:163-169` `fun switchPerson(next: ReaderDetailRequest)`。

- 非 OPEN / 离场态直接 return：`:165` `if (!isOpen || isExiting) return`。`isOpen` 派生自 `request != null`（`:86-87`），覆盖 REMOVED / 已关；`isExiting` 派生自离场闸 phase == EXITING（`:90-91`），覆盖离场动画中。早退不抛异常、不改阶段、不动基线。
- 替换后 `isOpen` 仍非空：`:168` `this.request = next`；`next` 形参类型为非空 `ReaderDetailRequest`，赋值后 `isOpen = true`。
- 替换后 `exitRequest` 仍非空：`:167` `exitGate.open(next)`；`ReaderSheetExitGate.kt:39-42` `open(request)` 先 `retainedRequest = request` 再 `enterOpen()`，`exitRequest` 即 `retainedRequest`（`ReaderSheetState.kt:94-95`），替换后为 `next`，非空。
- `isExiting` 不被置真：`exitGate.open(next)` 内部 `enterOpen()`，`SheetExitPhaseGate.kt:77-79` `enterOpen()` 直接置 `phase = OPEN`；方法体无 `beginExit` / 任何向 EXITING 迁移的调用，`isExiting` 保持 false。
- 无 `dismiss` / `finishExitAnimation` / `enterOpen` 之外的重置：方法体仅 `:167` `exitGate.open(next)`（内部走 `enterOpen`，属允许入口）与 `:168` 请求赋值；无 `guard.*` 调用、无 `rejectedRequestCount` 改写、无 `releaseOnHostDestroy` / `restoreAfterRecreation` 调用。
- 快照基线（`snapshotBefore`）不被重采：方法体零 `guard` 引用；基线槽 `:109-110` `internal val snapshotBefore` 原样保留，关闭后仍按首份基线做 §5.4 一字不差比对。
- 静态复核退出闸基类：`SheetExitPhaseGate.kt:92-99` `tryOpen()` 在非 REMOVED 段会拒收并计数；本方法走的是 `exitGate.open()`（即 `enterOpen` 直赋 OPEN），与既有 `open()` 路径 `ReaderSheetState.kt:143` 同一入口，OPEN 态幂等回落 OPEN，不触发阶段迁移、不污染拒收计数口径。

### 项 3 · 分派口统一（四 body 同一 handleLink；非 person: 原样外抛；空主键回落外抛）—— PASS

落点：`ReaderSheetOverlay.kt:68-76`。

- 同一分派口：`:68-70` `val handleLink: (String) -> Unit = { link -> handleSheetLink(link, request, state, onLinkSelected) }`；四分支 `:73` PERSON、`:74` YEAR、`:75` CHAR、`:76` PLACE 全部传 `handleLink`，不存在只接 PERSON 一处导致纪年 / 字词 / 地名三类回归。
- 非 `person:` 前缀原样外抛：`handleSheetLink` `:96-99` `if (!link.startsWith(PERSON_LINK_PREFIX)) { onLinkSelected(link); return }`，payload 逐字透传，无改写、无前缀剥离。
- 空主键防御回落：`:100` `val pid = link.removePrefix(PERSON_LINK_PREFIX)`；`:102-105` `if (pid.isBlank()) { onLinkSelected(link); return }`，不构造空主键请求、不崩、不留空白态。
- 三类既有链路回归面：YEAR / CHAR / PLACE body（`:157-172`、`:176-191`、`:195-210`）签名与既有一致，仅回调形参从裸 `onLinkSelected` 换成同一 `handleLink`；非人物 query 在 `:97` 逐字回传，既有外抛通道语义不变。

### 项 4 · 容错（取名异常 / 空名兜底「人物#」+ 末 6 位；整段不把异常抛进渲染层）—— PASS

- 覆盖层取名兜底：`ReaderSheetOverlay.kt:106-109`
  - `runCatching { DefaultPersonSheetResolver.displayNameOf(pid) }.getOrNull()?.takeIf { it.isNotBlank() } ?: "人物#${pid.takeLast(6)}"`
  - `displayNameOf` 抛异常 → `getOrNull()` → 兜底名；返回空白 → `takeIf` 落空 → 兜底名；兜底口径「人物#」+ 主键尾 6 位，与装配层同口径。
- 装配层 CAST 行级兜底：`PersonSheetSections.kt:189-192` 每行 `runCatching { resolver.displayNameOf(pid) }.getOrElse { "人物#${pid.takeLast(6)}" }`；共现取数 `:187-188` `runCatching { resolver.coAppeared(...) }.getOrElse { emptyList() }`；候选取数 `:293-294` `runCatching { resolver.candidatesOf(name) }.getOrElse { emptyList() }`。
- 异常不进渲染层：覆盖层 `handleSheetLink` 中唯一外部取值调用即 `displayNameOf`，已包 `runCatching`；其余为前缀判断 / 字符串剥离 / 请求构造 / 状态赋值，无抛出口。装配层六路取数既有 `runCatching` 口径本单未改。
- 边界复核：主键短于 6 位时 `takeLast(6)` 返回整段主键；主键为空串已在 `:102-105` 提前回落外抛，不会走到取名兜底。

### 项 5 · 令牌与风格（零内联 8 位十六进制；只用既有 ComponentTokens；无新增 internal 符号 import）—— PASS

- 内联 hex 扫描（提交版四文件）：`grep -nE "#[0-9a-fA-F]{8}\b|#[0-9a-fA-F]{6}\b" <四文件>` → ZERO-HIT，无内联色值。
- 新增行色值扫描：`git diff f704b789 fc7fac99 -- app/src/main app/src/test | grep -E "^\+" | grep -E "#[0-9a-fA-F]{6,8}"` → ZERO-HIT。
- 新增行颜色 / 令牌引用扫描：同 diff `+` 行 grep `ComponentTokens|Color\(` → ZERO-HIT；本单未新增任何颜色取用，既有颜色全部走 `ComponentTokens`（如 `PersonSheetSections.kt:333` `stoneBlue`、`:358` `colorLink`、`:359` `textPrimary`、`:385` `textSecondary`、`:410` `colorDivider`，均为父提交既有令牌）。
- 新增 import 面：`git diff ... | grep -E "^\+import "` 仅命中测试件 8 条（`AppearanceRecord` / `PersonProfile` / `PersonSource` / `ReaderDetailKind` / `ReaderDetailRequest` / `assertEquals` / `assertTrue` / `Test`）；main 侧零新增 import。
- internal 符号 import 复核：四文件 import 清单无 `androidx.compose.foundation.layout.weight` 之类 foundation layout 内部符号；`Modifier.weight(1f)`（`PersonSheetSections.kt:400`）为 `RowScope` 成员扩展、父提交 `f704b789` 即存在（父版 :386），无需 import，非本单新增。

### 项 6 · 测试真伪（断言可失败性；恒真断言排查；同目录既有测试未误改）—— PASS（带 1 条弱断言观察）

测试件：`app/src/test/java/io/legado/app/ui/book/read/ink/PersonSheetLinkTest.kt`（JUnit4，`import org.junit.Test` :10；纯 JVM 桩 resolver）。

- 桩实现可改数据改变断言结果：`StubResolver`（:26-44）共现 / 候选 / 取名全部用例注入，不直连单例。
- 用例一 `CAST 段 links 前缀与 personId 对齐 空主键行为空串`（:65-88）逐条：
  - `:67` 桩共现 `[("p-001111",2), ("",1), ("p-002222",3)]`；`resolver` 桩于 `:68-72` 注入取名映射。
  - `:77-80` `assertEquals(listOf("person:p-001111", "", "person:p-002222"), cast.links)`：编码前缀 / 对齐 / 空主键空串三处任一被改即失败，可失败断言。
  - `:81` `assertTrue(cast.links[0].startsWith(PERSON_LINK_PREFIX))`：前缀被改即失败；与上条部分重复，仍可失败。
  - `:82` `assertEquals(PERSON_LINK_PREFIX, "person:")`：弱断言（见观察 a）。
  - `:85-86` `expectedLines = co.map { (pid, _) -> resolver.displayNameOf(pid) }` 后 `assertEquals(expectedLines, cast.lines)`：锁定 lines 仍走 resolver 取名口径，可失败。
  - `:87` `assertEquals(listOf("曹操", "人物#", "刘备"), cast.lines)`：空主键行兜底名「人物#」逐字锁定，可失败。
- 用例二 `DOUBLETS 段 links 与候选 personId 对齐 lines 逐字保留`（:90-112）逐条：
  - `:92-96` 候选 `p-self 孔子`（本人）/ `p-333333 孔甲` / `"" 孔乙`；本人按 `it.personId != selfId` 剔除（装配 `:295` 既有口径）。
  - `:106` `assertEquals(listOf("person:p-333333", ""), doublets.links)`：对齐 + 空主键空串，可失败。
  - `:107` `assertEquals(PERSON_LINK_PREFIX, "person:")`：弱断言（同观察 a）。
  - `:110` `assertEquals(listOf("孔甲", "孔乙"), doublets.lines)`：展示名逐字保留，可失败。
  - `:111` `assertEquals("同名的其他 2 人 ›", doublets.title)`：标题计数与文案锁定，可失败。
- 恒真断言排查：机检 `python3 data_scripts/check-test-assert-truth.py <测试件>` → `TEST-ASSERT-TRUTH: PASS（扫描 1 个测试文件，REFLECT/RAWSOURCE/EMPTYASSERT 三类 0 命中）`；无反射取成员、无整份 readText contains、无 `assertTrue(true)` 空断言。
- 观察 a（非阻断）：`:82` 与 `:107` 两条 `assertEquals(PERSON_LINK_PREFIX, "person:")` 只钉内部常量字面量，可失败但不锁生产行为新面，与两条 links 全量对齐断言重复。登记见「新发现问题」第 4 条。
- 同目录既有测试未误改：`git diff --name-only f704b789 fc7fac99 | grep PersonSheetSectionsTest` → ZERO-HIT；`PersonSheetSectionsTest.kt` 由另一单（Q-825/Q-828）负责，本单未触碰。

### 项 7 · 文件域与规模（diff 仅四文件；行数 ≤600；未碰 Activity / help/person / XML / InkBubble）—— PASS

- `git diff --name-status f704b789 fc7fac99 -- app/src/main app/src/test`：
  - `M PersonSheetSections.kt`（416 行，+16/-2）
  - `M ReaderSheetState.kt`（218 行，+26/-1）
  - `M ReaderSheetOverlay.kt`（266 行，+53/-5）
  - `A PersonSheetLinkTest.kt`（113 行，+113/-0）
- 行数复核（提交版 `git show fc7fac99:<path> | wc -l`）：416 / 218 / 266 / 113，全部 ≤600；测试件 113 行。
- 禁碰面零命中：`git diff --name-only f704b789 fc7fac99 | grep -E "PersonDetailActivity|help/person|\.xml|InkBubble"` → ZERO-HIT。

### 项 8 · 回归面（coAppearedPersonIds / ReaderSheetGuard / B20 拒收闸 / B21 两段式零改动）—— PASS

- 回归符号 diff 扫描：`git diff f704b789 fc7fac99 -- app/src/main | grep -nE "coAppearedPersonIds|ReaderSheetGuard|guard\.|rejectedRequestCount|beginExit|finishExit|exitGate|snapshotBefore"`；命中行全部为新增 KDoc 提及（`ReaderSheetState.kt:57`、`:155`、`:159`）与新方法内 `:167 exitGate.open(next)`，无既有 `open` / `dismiss` / `finishExitAnimation` / 守卫调用点被改写。
- Guard 源文件零触碰：`git diff --name-only f704b789 fc7fac99 | grep -E "ReaderSheetGuard|CandidateCycle|AppearanceStore"` → ZERO-HIT。
- B20 拒收闸：`open()` 方法体（`ReaderSheetState.kt:127-145`）在判定集内无 `-` 行；代次闸 `:129`、离场闸 `:134`、守卫闸 `:139` 口径原样保留。
- B21 两段式：`dismiss()` `:176-186`、`finishExitAnimation()` `:189-191`、`ReaderSheetExitGate.kt` / `SheetExitPhaseGate.kt` 阶段机零改动；新通道 `switchPerson` 不进入两段式关闭链路。
- 共现数据源：`DefaultPersonSheetResolver.coAppeared` 委托 `PersonDirectory.coAppearedPersonIds`（`PersonSheetSections.kt:93-94`），本单未改其签名与语义。

### 项 9 · 机检（自跑贴原文）—— 见第三节，机检汇总：lint PASS；证据包建议「有条件通过（编译面待 CI）」；g64 单测真值 PASS；孤儿入口 0。

## 三、机检输出原文（验收方自跑，未采信写码方回执）

### 3.1 `python3 data_scripts/kotlin-syntax-lint.py <四文件>`

```
KOTLIN-LINT: PASS（4 个文件）
RC=0
```

### 3.2 `python3 data_scripts/acceptance-evidence.py --rev fc7fac99 --paths <四文件>`（RC=0）

```
## 验收证据包（acceptance-evidence.py --rev fc7fac99）

### 1. 改动面
- `app/src/main/java/io/legado/app/ui/book/read/ink/PersonSheetSections.kt`（状态 M，416 行）
- `app/src/main/java/io/legado/app/ui/book/read/ink/ReaderSheetState.kt`（状态 M，218 行）
- `app/src/main/java/io/legado/app/ui/book/read/ink/ReaderSheetOverlay.kt`（状态 M，266 行）
- `app/src/test/java/io/legado/app/ui/book/read/ink/PersonSheetLinkTest.kt`（状态 A，113 行，本轮新增）

### 2. 机检汇总
- **kotlin-syntax-lint.py**：PASS（rc=0）`app/src/main/java/io/legado/app/ui/book/read/ink/PersonSheetSections.kt`
- **kotlin-syntax-lint.py**：PASS（rc=0）`app/src/main/java/io/legado/app/ui/book/read/ink/ReaderSheetState.kt`
- **kotlin-syntax-lint.py**：PASS（rc=0）`app/src/main/java/io/legado/app/ui/book/read/ink/ReaderSheetOverlay.kt`
- **kotlin-syntax-lint.py**：PASS（rc=0）`app/src/test/java/io/legado/app/ui/book/read/ink/PersonSheetLinkTest.kt`
- **check-anchor-card.py / check-onboarding.py**：SKIP（rc=0）`(rev 快照模式，报告门禁跳过)`

### 3. 编译面风险清单
- [跨包引用] `app/src/main/java/io/legado/app/ui/book/read/ink/PersonSheetSections.kt:-`：跨包 import 24 条：androidx.compose.foundation.Canvas；androidx.compose.foundation.layout.Column；androidx.compose.foundation.layout.Row；androidx.compose.foundation.layout.fillMaxWidth；androidx.compose.foundation.layout.height；androidx.compose.foundation.layout.padding；androidx.compose.foundation.layout.width；androidx.compose.foundation.text.BasicText；androidx.compose.runtime.Composable；androidx.compose.ui.Modifier；androidx.compose.ui.geometry.Offset；androidx.compose.ui.text.TextStyle……
- [跨包引用] `app/src/main/java/io/legado/app/ui/book/read/ink/ReaderSheetState.kt:-`：跨包 import 5 条：androidx.compose.runtime.getValue；androidx.compose.runtime.mutableStateOf；androidx.compose.runtime.setValue；io.legado.app.ui.book.read.page.ReaderDetailRequest；io.legado.app.ui.components.ReaderSnapshot
- [签名/可见性改动] `app/src/main/java/io/legado/app/ui/book/read/ink/ReaderSheetState.kt:-`：与 fc7fac99^ 相比签名变化：switchPerson(next: ReaderDetailRequest)
- [跨包引用] `app/src/main/java/io/legado/app/ui/book/read/ink/ReaderSheetOverlay.kt:-`：跨包 import 18 条：androidx.compose.foundation.layout.Arrangement；androidx.compose.foundation.layout.Column；androidx.compose.foundation.layout.padding；androidx.compose.foundation.text.BasicText；androidx.compose.runtime.Composable；androidx.compose.runtime.LaunchedEffect；androidx.compose.ui.Modifier；androidx.compose.ui.text.TextStyle；androidx.compose.ui.text.font.FontFamily；androidx.compose.ui.unit.dp；androidx.compose.ui.unit.sp；io.legado.app.ui.book.read.page.ReaderDetailKind……
- [新增文件] `app/src/test/java/io/legado/app/ui/book/read/ink/PersonSheetLinkTest.kt:1`：本文件为本轮新增（fc7fac99^ 中不存在同名路径）
- [import 改动] `app/src/test/java/io/legado/app/ui/book/read/ink/PersonSheetLinkTest.kt:3`：新增 import：io.legado.app.help.person.AppearanceRecord；io.legado.app.help.person.PersonProfile；io.legado.app.help.person.PersonSource；io.legado.app.ui.book.read.page.ReaderDetailKind；io.legado.app.ui.book.read.page.ReaderDetailRequest；org.junit.Assert.assertEquals；org.junit.Assert.assertTrue；org.junit.Test
- [跨包引用] `app/src/test/java/io/legado/app/ui/book/read/ink/PersonSheetLinkTest.kt:-`：跨包 import 8 条：io.legado.app.help.person.AppearanceRecord；io.legado.app.help.person.PersonProfile；io.legado.app.help.person.PersonSource；io.legado.app.ui.book.read.page.ReaderDetailKind；io.legado.app.ui.book.read.page.ReaderDetailRequest；org.junit.Assert.assertEquals；org.junit.Assert.assertTrue；org.junit.Test

### 4. 三值建议
- **结论：有条件通过（编译面待 CI）**
- 依据：存在编译面敏感改动：import 改动、新增文件、签名/可见性改动
- 依据：验收结论不得写成 PASS；编译面以云端 clean 编译 + 单测全绿为准
- 边界：真类型推断、重载解析、泛型约束、协程契约只有编译器能判；本包不替代 clean 编译。
```

### 3.3 补充机检 `python3 data_scripts/check-test-assert-truth.py PersonSheetLinkTest.kt`

```
TEST-ASSERT-TRUTH: PASS（扫描 1 个测试文件，REFLECT/RAWSOURCE/EMPTYASSERT 三类 0 命中）
RC=0
```

### 3.4 补充机检 `python3 data_scripts/check-orphan-entries.py --list`

```
扫描声明 19 个；无外部引用 0 个：
RC=0
```

### 3.5 `python3 data_scripts/check-problem-finding.py docs/验收-复核-Q826-Sheet切人.md`

```
PROBLEM-FINDING: PASS（现行通过 1 份 / 历史豁免 0 份 / 基线豁免 0 份 / 判红 0 份）
RC=0
```

### 3.6 `python3 data_scripts/check-anchor-card.py docs/验收-复核-Q826-Sheet切人.md`

```
WARN  验收-复核-Q826-Sheet切人.md：次要提及 Q-829 无锚点卡（若为已收口并入号可忽略）
── docs/验收-复核-Q826-Sheet切人.md  → PASS
汇总: PASS=1 FAIL=0（共 1 份）
RC=0
```

> WARN 说明：Q-829 为本验收单编号（次要提及），主对象 Q-826 锚点卡 `docs/锚点/Q-826-Sheet切人.md` 真实存在；按 M-08 R2 次要提及仅提示不判红。

### 3.7 `python3 data_scripts/check-report-fields.py docs/验收-复核-Q826-Sheet切人.md`

```
PASS docs/验收-复核-Q826-Sheet切人.md
REPORT-FIELDS: PASS（1 份，0 份不合格）
RC=0
```

> 裸跑（不带报告参数）复核：`check-report-fields.py` 全量模式下本报告仍列 `PASS docs/验收-复核-Q826-Sheet切人.md`；全量 20 份不合格均为历史在途 / 并行单留档报告，不在本单判定集，未复核、不归因本单。`check-anchor-card.py` 裸跑为 `EMPTY: 未提供待检报告`（空集口径，diff 型调用走报告参数），已按上方 3.6 传本报告路径复核 PASS。

### 3.8 回执门禁复核（`check-onboarding.py` 直调 `check_report`）

```
PROBS: 空（PASS）
```

> 备注：`check-onboarding.py` CLI 工作区模式另扫出 12 处历史在途报告问题（Q799 / Q821 / core 端口补测等），均为规则上线前或并行单留档，不在本单判定集，未复核、不归因本单。

## 四、改坏推演（二阶 / 三阶影响 + 反例边界 + 认知成本）

### 4.1 直接效果

人物 Sheet ②同场人物 / ⑤同名候选行点击后，覆盖层不关闭、不跳正文，本地把在场请求替换为目标人物，列表按新请求重组。

### 4.2 二阶 / 三阶影响

- 对 B20 连点闸：`switchPerson` 是与 `open` 独立的第二条通道，不经过守卫判重；外部新开会话仍走 `open` 既有拒收闸，两条通道不互相替代（`ReaderSheetState.kt:147-150` KDoc 已写明）。二阶后果：会话内连点不同人物会连续替换，不做同人去重——属设计内行为，若未来要求「同人再点拒收」需另立闸（见新发现问题第 5 条）。
- 对 §5.4 关闭后一致性：切换不重采 `snapshotBefore`，阅读页位置 / 滚动 / 选中 / 下划线全程只读不改；关闭后仍按首开基线比对，铁律不受影响。
- 对 B21 两段式离场：切换期间阶段停留 OPEN、`visible` 保持 true、子树不摘除；切换后再关闭，`dismiss` 以新请求交离场闸播离场动画，保留槽负载随新请求更新。
- 对纪年 / 字词 / 地名三类 Sheet：回调统一包到 `handleLink`，非人物前缀逐字外抛；既有外抛消费方拿到的 query 与改造前一致，不产生第二套载荷格式。
- 对测试面：新增纯 JVM 桩 resolver 双用例锁定编码与文案；既有 `PersonSheetSectionsTest.kt` 未改，五段装配既有 9 用例口径不受本单影响。

### 4.3 反例 / 边界（最强反对者视角）

- 空主键行：装配层给空串不可点；覆盖层防御性回落外抛，不构造空请求。
- 主键查不到档案 / 取名抛异常 / 返回空名：覆盖层与装配层双层兜底「人物#」+ 尾 6 位，不凭姓名猜身份。
- 离场动画中 / 已关闭 / REMOVED 态点链接：`switchPerson` 早退，不抛异常、不摘子树。
- 非人物前缀 query：原样外抛，纪年 / 字词 / 地名链路不回归。
- 理论反例：若某类既有 Sheet 的裸 query 恰好以 `person:` 开头，会被本地拦截；现状生产者（`DetailBodyLines` 纯文本行、`placeOthers` 纯文本）不挂手势、不产出此前缀载荷，本仓静态扫描未见第二份 `person:` 字面量，该反例当前不成立。
- 快照边界：切换不改阅读页，但若后续有人在 `switchPerson` 链路里补采摘录 / 滚动位移，必须重新评估 §5.4 基线口径；本单未留此类钩子。

### 4.4 认知成本

- 新符号两处：`PERSON_LINK_PREFIX`（装配 / 覆盖两层共用常量，`PersonSheetSections.kt:117`）、`ReaderSheetState.switchPerson`（`:163`）；命名与 `open` / `dismiss` 并列，职责单一（会话内换人）。
- 未新增第二套阶段判断、未在状态类加滚动位移字段；离场闸复用既有 `open` 入口，接手人读 `open` 即可理解 `switchPerson` 的闸位关系。

## 五、未验证项（显式，不写成已验证）

1. 云端 clean 编译 + 全量 JVM 单测是否全绿：沙箱禁本地编译 / 单测，以 CI 为准。
2. 换人后 Compose 重组列表、`visible` 保持 true、不播离场 / 入场动画的组合期行为：静态不可判，待 CI 组装级与后续真机复核。
3. 真机观感 / 触控热区 / 滚动手感：未上真机，按用户口径 L4 真机冒烟解除，不冒充达标。
4. `DefaultPersonSheetResolver.displayNameOf(pid)` 在真实档案库命中 / 落空时的取名结果：桩数据验证装配口径，真实库命中率待运行期观察。

## 六、新发现问题

1. 切人后 ① 本段行为摘录未重采：`ReaderSheetOverlay.kt:110-117` 新请求只沿用 `bookId` / `chapterId` / `source`，`excerpt` / `detail` 走 `ReaderDetailRequest` 默认空串，新人「本段行为」段省略；如需展示新人当前段行为，需宿主按新 `personId` 重采摘录——已入队（待后续单补采集链路，本单不扩面）。
2. 标题名按主键回查档案，链接载荷未透出行内展示原文；若档案在会话期间被改动，标题与行内旧展示名可能短暂不一致——待裁（是否把行文本随 link 一并透出，留后续单定夺）。
3. 地名同名候选行（`DetailBodyLines` 纯文本渲染，`ReaderSheetOverlay.kt:252-263`）基线本就未挂链接手势，不在人物切人范围内——判废（本单不扩面；地名链路若需回跳另立项）。
4. 测试件两条 `assertEquals(PERSON_LINK_PREFIX, "person:")`（`PersonSheetLinkTest.kt:82`、`:107`）为常量钉字面量的弱断言，与 links 全量对齐断言重复，未新增生产行为锁定面——已入队（后续单可改为前缀参与 links 全量比对，避免常量被改时双断言空转）。
5. `switchPerson` 不经过 B20 守卫判重，会话内连点两条人物链接会连续替换；属设计内会话内通道，但若未来要求「同人再点拒收 / 同人生效去重」需另立闸——待裁。
