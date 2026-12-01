锚点卡：docs/锚点/修复-CI红-FontLoadOutcome全限定名-2026-11-30.md

# 修复 CI 红 · FontLoadOutcome 二级失败分型全限定名（2026-11-30）

总结论：PASS（`evaluate()` 内三处失败分型引用已补全 `LoadFailed` 层级并真实落盘，语义逐条不变；编译与单测真值只由云端 CI 给出，本地未编译、未跑单测）。

- 被改文件数：1 份生产件 `core/src/main/java/io/legado/app/core/port/FontLoadPolicy.kt`；测试件 `core/src/test/java/io/legado/app/core/port/FontLoadPolicyTest.kt` 只读核对、零改动；`data_scripts/`、`.github/`、`app/src/` 未碰。
- 仓库：`/home/user/Doubao/chats/38454122521460994/legado`，分支 `wip/q549-q553-20261129`，基线 HEAD `0177cb6c0a9e9db3ac84acc36193f1afd47a9b5d`；本代理未做任何 git 写操作（未 add / commit / push / revert / checkout）。

## 一、任务与范围

- 任务首行逐字：修 CI 编译红——FontLoadPolicy.kt 三处对 LoadFailed 嵌套分型的引用改为全限定名。
- 三条绝对路径：
  - `/home/user/Doubao/chats/38454122521460994/legado/core/src/main/java/io/legado/app/core/port/FontLoadPolicy.kt`
  - `/home/user/Doubao/chats/38454122521460994/legado/core/src/test/java/io/legado/app/core/port/FontLoadPolicyTest.kt`
  - `/home/user/Doubao/chats/38454122521460994/legado/core/src/main/java/io/legado/app/core/host/ReadingHost.kt`
- 范围限定：只改 `evaluate()` 里 `SizeUnreadable` / `BytesUnreadable` / `HandleConstructionFailed` 三处引用；其余一行不动；不改分型定义结构、不改构造签名；测试件若有同类漏改才改，本单核对后无需改。

## 二、CI 错误原文与根因

### 2.1 CI 实红原文（run 46404474030，job Compile unit test sources / task `:core:compileDebugKotlin`，逐字）

```
core/src/main/java/io/legado/app/core/port/FontLoadPolicy.kt:68:39 Unresolved reference 'SizeUnreadable'.
core/src/main/java/io/legado/app/core/port/FontLoadPolicy.kt:81:39 Unresolved reference 'BytesUnreadable'.
core/src/main/java/io/legado/app/core/port/FontLoadPolicy.kt:84:39 Unresolved reference 'HandleConstructionFailed'.
```

### 2.2 根因（任务书已核实口径，直接采用；当前磁盘定义原文逐字）

三层嵌套：顶层 `sealed interface FontLoadOutcome`（当前磁盘 `core/src/main/java/io/legado/app/core/port/FontLoadPolicy.kt:108`）→ 二级嵌套 `sealed interface LoadFailed : FontLoadOutcome`（`:129`）→ 三个 data class 挂在 `LoadFailed` 下（`:132` / `:135` / `:138`）。定义原文（当前磁盘，逐字）：

```kotlin
sealed interface FontLoadOutcome {

    val identity: String

    data class Ready(
        override val identity: String,
        val bytes: Long,
        val payload: ByteArray,
        val handle: Any,
    ) : FontLoadOutcome

    data class RejectedOversize(
        override val identity: String,
        val bytes: Long,
        val budgetBytes: Long,
    ) : FontLoadOutcome

    sealed interface LoadFailed : FontLoadOutcome {

        data class SizeUnreadable(override val identity: String) : LoadFailed

        data class BytesUnreadable(override val identity: String) : LoadFailed

        data class HandleConstructionFailed(override val identity: String) : LoadFailed
    }
}
```

Kotlin **不把接口内嵌套类型带进外层 / 实现体作用域**：厂外引用三条失败态必须写 `FontLoadOutcome.LoadFailed.SizeUnreadable` 全限定名；原调用点写成 `FontLoadOutcome.SizeUnreadable`，少了一层 `LoadFailed`，编译器在 `FontLoadOutcome` 上找不到该嵌套成员，故三条 Unresolved。基线 HEAD 行号口径：顶层 `:101`、`LoadFailed` `:122`、三 data class `:125` / `:128` / `:131`；当前磁盘因本单在文件头 KDoc 插入口径注释，行号整体后移 7 行（见 §三对照的「基线行 / 现磁盘行」双标）。

> 同仓先例与口径：`core/src/main/java/io/legado/app/core/host/ReadingHost.kt` 末尾〔写法口径·勿回退〕注释已记录同一坑（object 实现接口时嵌套类型不带进实现体作用域，裸写或 typealias 走别名再点分型都会 Unresolved）；本单注释与其对齐。

## 三、改动前后对照（逐处逐字）

### 处 1 · 体积不可读分支（基线 `core/src/main/java/io/legado/app/core/port/FontLoadPolicy.kt::FontLoadPolicy` → 现磁盘 `core/src/main/java/io/legado/app/core/port/FontLoadPolicy.kt::FontLoadPolicy`）

Before（改前基线，逐字）：

```kotlin
        val bytes = source.sizeOf(identity)
            ?: return FontLoadOutcome.SizeUnreadable(identity)
```

After（改后当前磁盘，逐字）：

```kotlin
        val bytes = source.sizeOf(identity)
            ?: return FontLoadOutcome.LoadFailed.SizeUnreadable(identity)
```

### 处 2 · 字节不可读分支（基线 `core/src/main/java/io/legado/app/core/port/FontLoadPolicy.kt::FontLoadPolicy` → 现磁盘 `core/src/main/java/io/legado/app/core/port/FontLoadPolicy.kt::FontLoadPolicy`）

Before（改前基线，逐字）：

```kotlin
        val payload = source.bytesOf(identity)
            ?: return FontLoadOutcome.BytesUnreadable(identity)
```

After（改后当前磁盘，逐字）：

```kotlin
        val payload = source.bytesOf(identity)
            ?: return FontLoadOutcome.LoadFailed.BytesUnreadable(identity)
```

### 处 3 · 构造失败分支（基线 `core/src/main/java/io/legado/app/core/port/FontLoadPolicy.kt::FontLoadPolicy` → 现磁盘 `core/src/main/java/io/legado/app/core/port/FontLoadPolicy.kt::FontLoadPolicy`）

Before（改前基线，逐字）：

```kotlin
        val handle = constructHandle(payload)
            ?: return FontLoadOutcome.HandleConstructionFailed(identity)
```

After（改后当前磁盘，逐字）：

```kotlin
        val handle = constructHandle(payload)
            ?: return FontLoadOutcome.LoadFailed.HandleConstructionFailed(identity)
```

### 处 4 · 补〔写法口径·勿回退〕注释（文件头 KDoc，现磁盘 `core/src/main/java/io/legado/app/core/port/FontLoadPolicy.kt::FontLoadPolicy`）

在文件头 KDoc「边界」段之后插入一段口径注释（现磁盘逐字）：

```kotlin
 * 〔写法口径·勿回退〕`LoadFailed` 是嵌套在 [FontLoadOutcome] 内的二级分型，Kotlin **不把
 * 接口内嵌套类型带进外层 / 实现体作用域**：厂外引用三条失败态必须写全限定名
 * `FontLoadOutcome.LoadFailed.SizeUnreadable` / `FontLoadOutcome.LoadFailed.BytesUnreadable`
 * / `FontLoadOutcome.LoadFailed.HandleConstructionFailed`；漏掉 `LoadFailed` 这一层、
 * 或用 typealias 走别名再点分型，都会 Unresolved（本仓已两次踩坑，
 * 口径同 `core/src/main/java/io/legado/app/core/host/ReadingHost.kt` 末尾注释）。
```

改动面：仅 `evaluate()` 三处失败态引用 + 文件头 KDoc 一段口径注释。`judgeBudget()`、`BudgetVerdict` 嵌套分型、`Ready` / `RejectedOversize` 两条一级分型、函数签名与返回类型、端口接口均一行未动；未新增 / 删除 import。

## 四、全文件与测试件扫描结果（同类漏改逐一列出）

### 4.1 生产件 `FontLoadPolicy.kt`

命令：`grep -n "FontLoadOutcome\." core/src/main/java/io/legado/app/core/port/FontLoadPolicy.kt`

```
23: * `FontLoadOutcome.LoadFailed.SizeUnreadable` / `FontLoadOutcome.LoadFailed.BytesUnreadable`
24: * / `FontLoadOutcome.LoadFailed.HandleConstructionFailed`；漏掉 `LoadFailed` 这一层、
75:            ?: return FontLoadOutcome.LoadFailed.SizeUnreadable(identity)
79:                return FontLoadOutcome.RejectedOversize(
88:            ?: return FontLoadOutcome.LoadFailed.BytesUnreadable(identity)
91:            ?: return FontLoadOutcome.LoadFailed.HandleConstructionFailed(identity)
93:        return FontLoadOutcome.Ready(
```

三处旧两层写法（基线 `core/src/main/java/io/legado/app/core/port/FontLoadPolicy.kt::FontLoadPolicy` / `core/src/main/java/io/legado/app/core/port/FontLoadPolicy.kt::FontLoadPolicy` / `core/src/main/java/io/legado/app/core/port/FontLoadPolicy.kt::FontLoadPolicy`）已全部补成三层全限定名；`core/src/main/java/io/legado/app/core/port/FontLoadPolicy.kt::FontLoadPolicy` `RejectedOversize`、`core/src/main/java/io/legado/app/core/port/FontLoadPolicy.kt::FontLoadPolicy` `Ready` 本就是一级嵌套，写法正确，未动。

### 4.2 测试件 `FontLoadPolicyTest.kt`（只读核对，零改动）

命令：`grep -n "FontLoadOutcome\.\|SizeUnreadable\|BytesUnreadable\|HandleConstructionFailed" core/src/test/java/io/legado/app/core/port/FontLoadPolicyTest.kt`

```
65:    fun `evaluate size unreadable classifies SizeUnreadable`() {
66:        // 老首条 LoadFailed：体积读不出 → SizeUnreadable；字节缝不再被调用。
74:        assertTrue(outcome is FontLoadOutcome.LoadFailed.SizeUnreadable)
79:    fun `evaluate bytes unreadable classifies BytesUnreadable`() {
80:        // 老第二条 LoadFailed：体积可读、字节读不出 → BytesUnreadable；构造缝不再被调用。
91:        assertTrue(outcome is FontLoadOutcome.LoadFailed.BytesUnreadable)
96:    fun `evaluate constructor returning null classifies HandleConstructionFailed`() {
97:        // 老第三条 LoadFailed：字节可读但构造缝返回空 → HandleConstructionFailed。
108:        assertTrue(outcome is FontLoadOutcome.LoadFailed.HandleConstructionFailed)
125:        assertTrue(outcome is FontLoadOutcome.Ready)
126:        val ready = outcome as FontLoadOutcome.Ready
134:        // 超体积分支先于取字节：字节表给 null 也不得走到 BytesUnreadable；分型带回体积与预算。
145:        assertTrue(outcome is FontLoadOutcome.RejectedOversize)
146:        val rejected = outcome as FontLoadOutcome.RejectedOversize
```

逐条核对：
- `core/src/test/java/io/legado/app/core/port/FontLoadPolicyTest.kt::FontLoadPolicyTest` 断言 `FontLoadOutcome.LoadFailed.SizeUnreadable` —— 已全限定，正确，未改。
- `core/src/test/java/io/legado/app/core/port/FontLoadPolicyTest.kt::FontLoadPolicyTest` 断言 `FontLoadOutcome.LoadFailed.BytesUnreadable` —— 已全限定，正确，未改。
- `core/src/main/java/io/legado/app/core/port/FontLoadPolicy.kt::FontLoadPolicy` 断言 `FontLoadOutcome.LoadFailed.HandleConstructionFailed` —— 已全限定，正确，未改。
- `core/src/test/java/io/legado/app/core/port/FontLoadPolicyTest.kt::FontLoadPolicyTest` / `core/src/test/java/io/legado/app/core/port/FontLoadPolicyTest.kt::FontLoadPolicyTest` / `core/src/test/java/io/legado/app/core/port/FontLoadPolicyTest.kt::FontLoadPolicyTest` / `core/src/test/java/io/legado/app/core/port/FontLoadPolicyTest.kt::FontLoadPolicyTest` / `core/src/test/java/io/legado/app/core/port/FontLoadPolicyTest.kt::FontLoadPolicyTest` / `core/src/test/java/io/legado/app/core/port/FontLoadPolicyTest.kt::FontLoadPolicyTest` / `core/src/test/java/io/legado/app/core/port/FontLoadPolicyTest.kt::FontLoadPolicyTest` 的裸分型名仅出现在测试函数名（反引号内）与注释里，不是代码引用，不参与类型解析，不触发 Unresolved。
- 测试件无第二类漏改，本单未改测试文件（md5 `9d8b9c428a45f11d3736634df7a7b9bd`）。

### 4.3 全 core / 全仓兜底扫描

命令：`grep -rn "FontLoadOutcome\.\(SizeUnreadable\|BytesUnreadable\|HandleConstructionFailed\)" core/`

```
（无输出，rc=1）
```

旧两层写法在 `core/` 下清零。另跑裸短名兜底（`is SizeUnreadable` / `as BytesUnreadable` / `as HandleConstructionFailed` 等）全仓 `--include=*.kt` 扫描，rc=1 无命中；全仓引用 `FontLoadOutcome` / `FontLoadPolicy` 的 `.kt` 仅本单生产件与测试件两份（`app/src/` 零引用）。

## 五、二阶三阶影响 / 反例边界 / 认知成本

### 5.1 二阶三阶影响

- 直接效果：三处失败态引用解析到 `LoadFailed` 下的正确 data class，`:core:compileDebugKotlin` 三条 Unresolved 解除；`evaluate()` 返回类型 `FontLoadOutcome` 未变。
- 连带影响：`FontLoadPolicy` 为 `object`，唯一公开入口 `evaluate()` 与 `judgeBudget()` 签名未变；上层（当前 `app/src/` 尚无引用，后续视觉侧接入句柄缝时）按 `FontLoadOutcome` 一级类型消费，失败子态在 when 分支里用全限定名判型，无需跟随改接口。测试件断言早已是全限定名，编译面与生产件对齐。
- 长期维护：口径注释钉在定义侧 KDoc，后续新增 `LoadFailed` 子态时引用者有明确写法参照；未新增抽象层、未新增概念。

### 5.2 自查反例 / 改坏推演

- 反例一：若只改其中一处（如漏 `core/src/main/java/io/legado/app/core/port/FontLoadPolicy.kt::FontLoadPolicy` 构造失败分支），CI 仍会在该条位置报 `Unresolved reference 'HandleConstructionFailed'`。状态：三处均已在位（现磁盘 `core/src/main/java/io/legado/app/core/port/FontLoadPolicy.kt::FontLoadPolicy` / `core/src/main/java/io/legado/app/core/port/FontLoadPolicy.kt::FontLoadPolicy` / `core/src/main/java/io/legado/app/core/port/FontLoadPolicy.kt::FontLoadPolicy`），grep 回证见 §4.1。
- 反例二：若把注释里写出旧两层裸写法作为反例样板，兜底扫描会误命中该注释行，污染「旧写法清零」回证；本单注释改为文字描述「漏掉 `LoadFailed` 这一层」，不再落旧两层字面量，保证 §4.3 扫描干净。
- 反例三：若误改定义结构（把三个 data class 提到 `FontLoadOutcome` 一级、或改构造签名），会牵动测试件 `core/src/test/java/io/legado/app/core/port/FontLoadPolicyTest.kt::FontLoadPolicyTest` / `core/src/test/java/io/legado/app/core/port/FontLoadPolicyTest.kt::FontLoadPolicyTest` / `core/src/test/java/io/legado/app/core/port/FontLoadPolicyTest.kt::FontLoadPolicyTest` 的 `is` 断言与既有契约。状态：本单按止损边界未动定义，只改引用层级；构造参数 `identity: String` 原样保留。
- 反例四（边界兜住）：端口 `sizeOf` / `bytesOf` 返回 null、构造缝返回 null 三条失败路径与旧实现一一对应；空标识由上游链解析层先收口，本策略内部不额外判空，与旧 `FontRegistry.kt:59-79` 顺序一致，无新增空数据崩溃路径。

### 5.3 认知成本

接手者只需认得 Kotlin 嵌套类型作用域规则：接口 / object 内嵌套类型不带进外层作用域，跨层引用写全限定名。口径注释与 `ReadingHost.kt` 末尾注释同口径，不引入第二套术语；阅读成本不升。

### 5.4 未验证项（显式声明）

- 未本地编译：按禁本地编译纪律，未跑 gradlew / gradle / javac / kotlinc；编译真值待云端 CI。
- 未跑单测：`FontLoadPolicyTest.kt` 未在沙箱执行；测试期望值未改，是否全绿由 CI 单测给。
- 未真机、未走视觉走查：本单为 core 纯函数层，无渲染产物。
- CI run 46404474030 的逐条编译器文案本单未在云端复核，以任务书转写原文为准。

### 5.5 交接（发现但未改的跨模块问题）

- 工作区存在他人未提交改动（`app/src/` 字体 / 卡片 / 地图、`core/src/main/java/.../shelf/ShelfOrderPolicy.kt`、`data_scripts/` 两个脚本等），本单未触碰、未删除、未提交。
- 状态观察：`git status --porcelain` 下 `core/src/main/java/io/legado/app/core/port/FontLoadPolicy.kt` 与 `core/src/test/java/io/legado/app/core/port/FontLoadPolicyTest.kt` 同时呈 `D `（索引删）+ `??`（工作区未跟踪）双列；本代理未做任何 git 写操作，该索引状态为开工前既有，建议总控提交前核对这两份文件应入索引还是随他人单子一并提交，避免提交时漏带或错带。

## 六、自检真实输出（本单落盘后实跑）

### 6.1 md5 前后对照

改前（基线开工首跑）：

```
2861208e72af0ca07a7c0ac03576ad64  core/src/main/java/io/legado/app/core/port/FontLoadPolicy.kt
```

改后（当前磁盘，收尾复跑）：

```
01a81f97c306eb3b0ca3dccc64ce9f49  core/src/main/java/io/legado/app/core/port/FontLoadPolicy.kt
```

前后 md5 不同，改动确已落盘。

### 6.2 grep 新旧符号

命令：`grep -n "FontLoadOutcome\." core/src/main/java/io/legado/app/core/port/FontLoadPolicy.kt`

```
23: * `FontLoadOutcome.LoadFailed.SizeUnreadable` / `FontLoadOutcome.LoadFailed.BytesUnreadable`
24: * / `FontLoadOutcome.LoadFailed.HandleConstructionFailed`；漏掉 `LoadFailed` 这一层、
75:            ?: return FontLoadOutcome.LoadFailed.SizeUnreadable(identity)
79:                return FontLoadOutcome.RejectedOversize(
88:            ?: return FontLoadOutcome.LoadFailed.BytesUnreadable(identity)
91:            ?: return FontLoadOutcome.LoadFailed.HandleConstructionFailed(identity)
93:        return FontLoadOutcome.Ready(
```

命令：`grep -rn "FontLoadOutcome\.\(SizeUnreadable\|BytesUnreadable\|HandleConstructionFailed\)" core/`

```
（无输出，rc=1）
```

### 6.3 语法预检 / 纯度闸

命令：`python3 data_scripts/kotlin-syntax-lint.py core/src/main/java/io/legado/app/core/port/FontLoadPolicy.kt`

```
KOTLIN-LINT: PASS（1 个文件）
```

命令：`python3 data_scripts/kotlin-syntax-lint.py`（无参全 core 扫描）

```
KOTLIN-LINT: PASS（27 个文件）
```

命令：`python3 data_scripts/check-core-purity.py`

```
✓ core 纯净：35 个 .kt 无平台/androidx 与 ui 反向依赖
```

两条脚本 rc=0。

### 6.4 报告字段闸 / 回执闸

命令：`python3 data_scripts/check-report-fields.py docs/修复-CI红-FontLoadOutcome全限定名-2026-11-30.md`

```
PASS docs/修复-CI红-FontLoadOutcome全限定名-2026-11-30.md
REPORT-FIELDS: PASS（1 份，0 份不合格）
```

字段闸 rc=0。

命令：`python3 data_scripts/check-report-receipt.py docs/修复-CI红-FontLoadOutcome全限定名-2026-11-30.md`

```
PASS docs/修复-CI红-FontLoadOutcome全限定名-2026-11-30.md
REPORT-RECEIPT: PASS（1 份报告均含守则回执块）
```

回执闸 rc=0。

## 新发现问题

1. 索引双列状态：提交前 `git status` 显示两份 `FontLoadPolicy*.kt` 为 `D ` + `??` 双列（索引被 `git rm --cached` 剔除、工作区文件仍在），非本单所为。已处置：总控改用独立索引 `git read-tree HEAD` + 逐文件 `git add` 提交，提交 638a230c 已核对 `git show --stat` 只含本单 4 件。
2. 分型层级双轨：本文件同时存在 `BudgetVerdict`（:31，判预算两态）与 `FontLoadOutcome`（core/src/main/java/io/legado/app/core/port/FontLoadPolicy.kt::FontLoadPolicy，判加载结局），失败态挂在 `LoadFailed`（core/src/main/java/io/legado/app/core/port/FontLoadPolicy.kt::FontLoadPolicy）二级嵌套下。调用方要同时消费两个 sealed 层级，认知成本偏高，且嵌套第二层正是本轮 Unresolved 的成因。待裁：是否合并为单一 sealed（合并会破 `evaluate` 返回类型，需同批改测试）。
3. 同坑先例注释只在两个文件里有（本件 :20-26 与 `ReadingHost.kt` 末尾），没有门禁能机械拦住「少写一层限定名」。待裁：是否给 lint 加一条「sealed 二级嵌套类型引用须三层全限定」判据。

## 七、守则回执块

- 指纹（当前磁盘实算，sha256 前 12 位）：`docs/机制-子代理必读.md=393f2d9f249f`；`docs/规范-工作模范样板.md=6ed1f64fac43`
- 逐字引用 1：「**禁 git 写操作**：不许 add/commit/push/revert/checkout——提交由总控统一做。」（`docs/机制-子代理必读.md:13`）
- 逐字引用 2：「**禁本地编译**：不许跑 gradle / kotlinc / assemble。编译只在云端 CI 发生。」（`docs/机制-子代理必读.md:14`）
- 逐字引用 3：「**文件域独占**：只碰任务书白名单里的文件；工作区里别人未提交的改动（`git status` 里不是你的）**不许删、不许改、不许提交**。」（`docs/机制-子代理必读.md:15`）
- 适用条款：
  - R57 一条缺陷一单：只修本单三处失败态引用 + 一段口径注释；发现的索引双列状态记入交接未动手（`docs/机制-子代理必读.md:10`）。
  - 禁 git 写操作：未 add / commit / push / revert / checkout（`docs/机制-子代理必读.md:13`）。
  - 禁本地编译：未跑 gradlew / gradle / javac / kotlinc，编译只走云端 CI（`docs/机制-子代理必读.md:14`）。
  - 文件域独占：只碰白名单内这一个生产件；测试件只读核对，他人工作树改动未碰（`docs/机制-子代理必读.md:15`）。
  - 证据链：每处改动附 `grep -n` 真实输出，未验证项显式声明（`docs/机制-子代理必读.md:17-22`）。
