# 写码报告 W-410 · 批单一单三包（主题预设 / 字体列表 / 文本变换）

## 1. 任务与范围

- 分支 `wip/q549-q553-20261129`，仓根 `legado/`。
- 域：`core/host/{themepresets,fontlistpane,texttransform}`，三包互不 import，各自声明 Model / Host / Stats / Test，不抽公共基类、不建 `host/common`。
- 交付白名单 12 个文件（main 9 + test 3），物理行合计 1414：
  - 包 A `core/src/main/java/io/legado/app/core/host/themepresets/`：`ThemePresetsModel.kt`、`ThemePresetsHost.kt`、`ThemePresetsStats.kt`；测试 `core/src/test/java/io/legado/app/core/host/themepresets/ThemePresetsHostTest.kt`（14 条 `@Test`）。
  - 包 B `core/src/main/java/io/legado/app/core/host/fontlistpane/`：`FontListPaneModel.kt`、`FontListPaneHost.kt`、`FontListPaneStats.kt`；测试 `core/src/test/java/io/legado/app/core/host/fontlistpane/FontListPaneHostTest.kt`（13 条 `@Test`）。
  - 包 C `core/src/main/java/io/legado/app/core/host/texttransform/`：`TextTransformModel.kt`、`TextTransformHost.kt`、`TextTransformStats.kt`；测试 `core/src/test/java/io/legado/app/core/host/texttransform/TextTransformHostTest.kt`（15 条 `@Test`）。
- 纯 JVM：仅用 kotlin 标准库、`kotlin.math`（本包未实际引用）与 `org.junit`；无 `android.*` / `androidx.*` / `java.io` / `java.nio` / 系统时钟调用（三包均不携带时间量，Host 不取系统时钟）。
- 单文件物理行 ≤202（硬顶 600）；每包 `@Test` ≥11，合计 42 条；无 `@Ignore`、无占位断言、无反射 / 读源码断言。
- 本单未碰工作区其他未提交改动；避让清单内既有子目录（readingtheme 主题色板、fontsizeplate 字号板、fontfallback 等）与 `core/a2/`、`.gitignore`、`app/src/main/assets/*`、`core/render/ForceLayout.kt`、既有 `docs/*` 一律未读未改。

## 2. 三包契约

### 2.1 包 A · 主题预设面板状态机（themepresets）

公开签名：
- `const val CUSTOM_PRESET_CAP: Int = 20`（Model.kt:21）；`const val CONTRAST_DIFF_FLOOR: Int = 120`（Model.kt:24）
- `data class PresetItem(id, name, bgArgb, fgArgb, builtin: Boolean)`（Model.kt:35）
- `data class PresetsState(items, appliedId: String?, dirty: Boolean)`（Model.kt:50）
- `sealed interface ThemePresetsEvent`：`DataReady(list)` / `Apply(id)` / `AddCustom(item)` / `DeleteCustom(id)` / `Reset`（Model.kt:57）
- `enum class ThemePresetsMark { PLAIN, REJECTED, RENAMED, LOW_CONTRAST }`（Model.kt:76）
- `enum class ThemePresetsStage { Ready, Degraded, Empty, Failed }`（Model.kt:94）
- `class ThemePresetsHost`：`dispatch(event): PresetsState`；可读 `state / stage / reason / lastMark / stats`（Host.kt:27、33、37、41、45）
- `data class ThemePresetsStats(eventTotal, rejectedCount, renamedCount, lowContrastCount)`：`snapshot(): Map<String, Int>`；`companion object { val Empty }`（Stats.kt:14、23、30）

判据编号 ↔ 落点 `文件:行`：
- 判据①（内置预设不可删除，`DeleteCustom` 对 builtin 被拒计 rejected）：Host.kt:127 `onDelete`；Host.kt:134 `if (target.builtin)` → `REJECTED`、`rejectedCount+1`、条目保留。
- 判据②（自定义名称重复时加后缀「(2)」「(3)」并计 renamed）：Host.kt:159 `resolveFreeName`（基准名占用后依次试 `名(2)`、`名(3)` 直到空闲）；Host.kt:112-118 改名命中 → `RENAMED`、`renamedCount+1`、`hasRenamed=true`。
- 判据③（`Apply` 后 appliedId 更新、dirty=false）：Host.kt:83 `appliedId = target.id`；Host.kt:84 `dirty = false`。
- 判据④（RGB 三通道差值绝对值之和 <120 判对比不足，计 lowContrast 但仍允许应用）：Host.kt:171 `contrastDiff`（逐通道差值取正再求和）；Host.kt:85-91 低于 `CONTRAST_DIFF_FLOOR` → `LOW_CONTRAST`、`lowContrastCount+1`、`hasLowContrast=true`，快照照常落库。
- 判据⑤（`AddCustom` 上限 20，超出被拒计 rejected）：Host.kt:105 统计现有自定义条数；Host.kt:106 `customCount >= CUSTOM_PRESET_CAP` → `REJECTED`、`rejectedCount+1`、不入快照。
- 判据⑥（三态 Ready / Degraded(有 renamed/lowContrast) / Empty(无预设) / Failed）：Host.kt:184 `deriveStage`（Failed 优先 → Empty → Degraded → Ready）；Model.kt:94 `ThemePresetsStage`。本包事件集合内无独立失败入口，Failed 由空 id / 空名 `AddCustom` 触发（Host.kt:99-104）。

### 2.2 包 B · 字体列表面板状态机（fontlistpane）

公开签名：
- `data class FontItem(family, path: String, sizeBytes: Long, selected: Boolean)`（Model.kt:27）
- `data class FontListState(items, filter: String, missing: List<String>)`（Model.kt:41）
- `sealed interface FontListPaneEvent`：`DataReady(list)` / `SetFilter(text)` / `Select(family)` / `MarkMissing(list)` / `Reset`（Model.kt:48）
- `enum class FontListPaneMark { PLAIN, REJECTED, EXCLUSIVE, MISSING, INVALID }`（Model.kt:67）
- `enum class FontListPaneStage { Ready, Degraded, Empty, Failed }`（Model.kt:88）
- `class FontListPaneHost`：`dispatch(event): FontListState`；`visibleItems(): List<FontItem>`；可读 `state / stage / lastMark / stats`（Host.kt:27、60、33、41、45）
- `data class FontListPaneStats(eventTotal, rejectedCount, exclusiveCount, missingCount, invalidCount)`：`snapshot(): Map<String, Int>`；`companion object { val Empty }`（Stats.kt:14、23、31）

判据编号 ↔ 落点 `文件:行`：
- 判据①（filter 对 family 大小写不敏感包含匹配，空 filter 不过滤）：Host.kt:136 `matches`（空串直接 `true`）；Host.kt:140 `family.contains(filter, ignoreCase = true)`；Host.kt:81-83 `SetFilter` 先 `trim()`。
- 判据②（`Select` 单选：置中同时清除其余 selected 计 exclusive）：Host.kt:96-104 先遍历把全部 `selected` 置 false，再置目标为 true；Host.kt:107 `exclusiveCount+1`、`EXCLUSIVE`。
- 判据③（`Select` 不存在 family 被拒计 rejected）：Host.kt:89-92 `firstOrNull` 未命中 → `REJECTED`、`rejectedCount+1`。
- 判据④（`MarkMissing` 把对应项标记为缺失：从可选集合移除但保留在 items 计 missing）：Host.kt:111-125 仅把家族名并入 `missing` 集合，`items` 不删条目；Host.kt:122 `missingCount+added`、`MISSING`；可见性由 `visibleItems()`（Host.kt:60）与 `matches` 联合排除。
- 判据⑤（sizeBytes <0 按 0 计并计 invalid）：Host.kt:67 负值归一为 `0L`；Host.kt:68-75 检出负值即累计 `invalidCount`、`hasInvalid=true`。
- 判据⑥（三态 Ready / Degraded(有 missing/invalid) / Empty(无字体) / Failed）：Host.kt:143 `deriveStage`（Empty → Degraded → Ready）；Model.kt:88 `FontListPaneStage`。本包事件集合内无失败入口，Failed 分支为契约对称预留，当前不可达。

### 2.3 包 C · 文本变换面板状态机（texttransform）

公开签名：
- `enum class TransformKind { SIMPLIFIED, TRADITIONAL, FULLWIDTH, HALFWIDTH, UPPER, LOWER }`（Model.kt:22）
- `data class TransformState(original, current: String, applied: List<TransformKind>)`（Model.kt:49）
- `sealed interface TextTransformEvent`：`Load(text)` / `Apply(kind)` / `Undo` / `Reset`（Model.kt:56）
- `enum class TextTransformMark { PLAIN, REJECTED, IDEMPOTENT, MISS }`（Model.kt:72）
- `enum class TextTransformStage { Ready, Degraded, Empty, Failed }`（Model.kt:90）
- `val SIMP_TO_TRAD / TRAD_TO_SIMP: Map<Char, Char>`（Model.kt:122、125）
- `class TextTransformHost`：`dispatch(event): TransformState`；可读 `state / stage / lastMark / stats`（Host.kt:27、33、41、45）
- `data class TextTransformStats(eventTotal, rejectedCount, idempotentCount, missedCount)`：`snapshot(): Map<String, Int>`；`companion object { val Empty }`（Stats.kt:14、23、30）

判据编号 ↔ 落点 `文件:行`：
- 判据①（映射自包含写在包内，繁简只做 20 个常用字表，未命中字符原样保留）：Model.kt:98 `SIMP_TRAD_PAIRS`（20 条常用字对照，不引外部数据）；Host.kt:117-118 查表未命中回退原字符 `?: char`；Host.kt:152 `countUnmapped` 只统计 CJK 基本区未覆盖汉字。
- 判据②（`Apply` 同 kind 二次应用幂等，结果不变则不计 applied）：Host.kt:73-76 变换结果与当前一致 → `IDEMPOTENT`、`idempotentCount+1`，不入栈、不记历史。
- 判据③（`Undo` 按 applied 栈回退一步，空栈 rejected）：Host.kt:93-96 历史为空 → `REJECTED`、`rejectedCount+1`；Host.kt:98-101 弹出上一步原文与栈顶种类。
- 判据④（FULLWIDTH/HALFWIDTH 只影响 ASCII 与全角标点区间）：Host.kt:129-138 `toFullWidth`（空格→`　`，`0x21..0x7E` 映射全角）；Host.kt:140-149 `toHalfWidth`（全角空格回退，`0xFF01..0xFF5E` 回半角），其余字符原样保留。
- 判据⑤（`Load` 清空 applied 栈）：Host.kt:61-66 `onLoad` 同时清 `applied` 与 `history`。
- 判据⑥（三态 Ready / Degraded(有未命中字符) / Empty(原文为空) / Failed）：Host.kt:163 `deriveStage`（Empty → Degraded → Ready）；Model.kt:90 `TextTransformStage`。本包事件集合内无失败入口，Failed 分支为契约对称预留，当前不可达。

## 3. 查重记录（五层）

### 3.1 目录层

命令：
```
find core app -type d | grep -iE 'themepresets|fontlistpane|texttransform'
```
输出（本单新建 6 个目录）：
```
core/src/main/java/io/legado/app/core/host/fontlistpane
core/src/main/java/io/legado/app/core/host/texttransform
core/src/main/java/io/legado/app/core/host/themepresets
core/src/test/java/io/legado/app/core/host/fontlistpane
core/src/test/java/io/legado/app/core/host/texttransform
core/src/test/java/io/legado/app/core/host/themepresets
```
仓内无其他同名目录；`core/host/` 下既有子目录（readingtheme、fontsizeplate、fontfallback 等）未触碰。

### 3.2 类名层

命令：
```
grep -rnE '(class|data class|enum class|sealed interface|object)\s+(PresetItem|PresetsState|ThemePresetsEvent|ThemePresetsMark|ThemePresetsStage|ThemePresetsHost|ThemePresetsStats|FontItem|FontListState|FontListPaneEvent|FontListPaneMark|FontListPaneStage|FontListPaneHost|FontListPaneStats|TransformKind|TransformState|TextTransformEvent|TextTransformMark|TextTransformStage|TextTransformHost|TextTransformStats)\b' core/src app/src | grep -vE '/host/(themepresets|fontlistpane|texttransform)/'
```
输出一处简单名撞车：
- `app/src/main/java/io/legado/app/ui/font/FontAdapter.kt:22`：`data class FontItem(...)`（包 `ui.font`，字段为 family / privateFolder，与本包 `core.host.fontlistpane.FontItem(family, path, sizeBytes, selected)` 字段集合不同）。本包未 import 对方包。

### 3.3 符号层

命令（逐个新公开符号，core/src + app/src，排除本单三包 host 目录）：
```
grep -rnE '\b(PresetItem|PresetsState|ThemePresetsEvent|ThemePresetsMark|ThemePresetsStage|ThemePresetsHost|ThemePresetsStats|FontItem|FontListState|FontListPaneEvent|FontListPaneMark|FontListPaneStage|FontListPaneHost|FontListPaneStats|TransformKind|TransformState|TextTransformEvent|TextTransformMark|TextTransformStage|TextTransformHost|TextTransformStats|SIMP_TO_TRAD|TRAD_TO_SIMP)\b' core/src app/src | grep -vE '/host/(themepresets|fontlistpane|texttransform)/'
```
输出结论：
- `FontItem` 外部命中全部归 `ui.font` 既有适配器与对话框（`FontAdapter.kt:22/28/37`、`FontSelectDialog.kt:236/238/240/243`），与本包字段语义无交集。
- 本包其余新符号（Host / Stats / Event / Mark / Stage / State / 查表 Map 等）在三包目录之外零引用，属新层未接线预期（见 §7）。

### 3.4 已入库层（HEAD，host 路径限定）

命令：
```
git ls-tree -r --name-only HEAD | grep -E 'core/host/(themepresets|fontlistpane|texttransform)'
```
输出：0 行（exit 1）。本单三包 host 路径在 HEAD 基线中不存在。

### 3.5 远支层（origin/green，host 路径限定）

命令：
```
git ls-tree -r --name-only origin/green | grep -E 'core/host/(themepresets|fontlistpane|texttransform)'
```
输出：0 行（exit 1）。本单三包 host 路径在远支中不存在。

## 4. 四闸末行原文

1. 语法级预检：
```
python3 data_scripts/kotlin-syntax-lint.py <12 个文件>
```
末行原文：
```
KOTLIN-LINT: PASS（12 个文件）
```
过程备注：Host / Test 文件头已加显式同包 import（kotlin 允许同包显式 import，编译面无风险）；枚举条目各占一行，规避 lint 对行内逗号条目捕获漏判。

2. core 纯净度（分包 main + test 各一遍，共 6 次）：
```
python3 data_scripts/check-core-purity.py core/src/main/java/io/legado/app/core/host/<pkg>
python3 data_scripts/check-core-purity.py core/src/test/java/io/legado/app/core/host/<pkg>
```
末行原文（按包顺序）：
```
✓ core 纯净：3 个 .kt 无平台/androidx 与 ui 反向依赖
✓ core 纯净：1 个 .kt 无平台/androidx 与 ui 反向依赖
✓ core 纯净：3 个 .kt 无平台/androidx 与 ui 反向依赖
✓ core 纯净：1 个 .kt 无平台/androidx 与 ui 反向依赖
✓ core 纯净：3 个 .kt 无平台/androidx 与 ui 反向依赖
✓ core 纯净：1 个 .kt 无平台/androidx 与 ui 反向依赖
```

3. 孤儿入口清单（默认根摸底）：
```
python3 data_scripts/check-orphan-entries.py --list
```
末行原文：
```
扫描声明 19 个；无外部引用 0 个：
```
补充：以本单三包 main 目录为根、`--globs Theme Font Text` 复扫，扫描声明 18 个、无外部引用 17 个——17 个新公开符号暂无生产调用方，属新层未接线预期，待壳层接线单收口（见 §7）；其余 1 个为包内跨文件互引（State 快照被 Host 构造），不计孤儿。

4. 行数预算：
```
python3 data_scripts/check-line-budget.py <12 个文件>
```
末行原文：
```
LINE-BUDGET: DONE（12 件，超档 0；只报不拦，档位以派单 R 为准）
```
12 件全部 IN-BAND：Model / Stats 有效行 17–56、Host 有效行 122–163、Test 有效行 124–145。

## 5. 三节自检

### 5.1 二阶三阶影响

- 直接效果：三包各自产出不可变状态快照（`PresetsState` / `FontListState` / `TransformState`）与事件封闭集合，Host 是纯函数迁移器；视觉侧只消费快照、把操作翻译成事件，不能就地改状态。
- 谁将来消费：主题面板接包 A，字体选择面板接包 B，正文工具条的繁简 / 全半角 / 大小写变换接包 C；`Stats.snapshot(): Map<String, Int>` 供后续接线观测打点。
- 二阶后果：三包物理隔离、互不 import，单包改坏不会经引用链把另外两包带红；不可变快照让接线侧无需担心并发改状态。三阶后果：`Mark / Stage / Stats` 三件套在三包同构，后续若出现第四个宿主状态机可照此模板，但按 siblingFree 口径不预先抽公共基类；简单名 `FontItem` 与 `ui.font` 既有类型重名，接线单须按全限定名区分，避免裸 import 串包。

### 5.2 反例与边界（逐条写兜底）

1. 空数据 / 无源：包 A 首次未载入预设为 Empty，`Apply` / `DeleteCustom` 对未知 id 驳回不改快照；包 B `DataReady(emptyList())` 落 Empty，筛选 / 选中在空源上得零命中、不抛异常；包 C `Load("")` 落 Empty，变换在空串上幂等返回。全程不留空白态。
2. 越界与非法输入：包 A 空 id / 空名 `AddCustom` 落 Failed 并计 rejected，超 20 条自定义上限再追加被拒；包 B `sizeBytes < 0` 归一为 0 并计 invalid，缺失家族不可再被选中；包 C 繁简查表未命中汉字原样保留，不计入可还原栈。
3. 时序与幂等：包 A 同一预设重复应用不产生第二条低对比计数之外的副作用；包 B 连续两次选中不同家族，第二次只清掉第一次的选中态，独占计数累加；包 C 同种类二次应用结果不变即幂等，不重复入栈，`Undo` 一次只回退一步。
4. 快照回退：三包 `Reset` 均回到初始快照；累计统计不清零，避免复位后观测打点丢失。包 C `Load` 与 `Reset` 语义区分：前者载入新原文并清变换栈，后者整体清空回 Empty。
5. 时钟边界：本单三包状态迁移不依赖任何墙钟；回放测试可构造任意事件序列，Host 内部不读取系统时间。
6. 编码边界：包 C 全角 / 半角只改写 ASCII 可打印字符与全角标点区间，CJK 与其他符号在双向转换中保持原样；繁简表仅覆盖 20 个常用字，其余汉字不参与映射，避免误转多义字。

### 5.3 认知成本

- 本单延续既有 HostState / HostAction 口径，每包再加 `Mark`（事件处置标记）、`Stage`（宿主显式状态）、`Stats`（只读累计）三件套；三包枚举各自独立声明，前缀区分（ThemePresets* / FontListPane* / TextTransform*）。
- 命名澄清：`Stats` 中各包只取自己的统计子集——包 A 记 renamed / lowContrast，包 B 记 exclusive / missing / invalid，包 C 记 idempotent / missed；包 B 无改名支路、包 A/C 无独占支路，对应字段不设，不是漏实现。接线读 Stats 时勿误读为「应有非零值」。
- 概念数量可控：每包一个 Host 迁移器、一份 Model 数据契约、一份 Stats，上手只需理解「事件进、快照出」这一条主线；包 B 的 `visibleItems()` 是事件封闭集合之外的只读辅助入口，不属于 `FontListPaneEvent`。

## 6. 未验证项

- 编译：未验证，待云端 CI（green-next）。本地未跑 `gradlew` / `gradle` / `javac` / `kotlinc`，未污染工作区与缓存。
- 单测运行：42 条 `@Test` 未在本地执行通过，待云端 CI 跑全量单测后确认；本报告不采信自评，验收代理将独立重算每条判据。
- 壳层接线：三包公开状态机暂无生产调用方，待后续接线单。
- 未执行任何 git 写操作：未 add / commit / push / restore。

## 7. 交接

- 待壳层接线：`ThemePresetsHost` / `FontListPaneHost` / `TextTransformHost` 及各自 State / Stats 公开符号暂无外部引用，建议接线单点名为主题预设面板域、字体选择面板域、正文文本变换域；接线单应给 `check-orphan-entries.py` 补 `--roots core/src/main/java/io/legado/app/core/host` 复扫，避免重蹈 `enterSky` 零调用三绿事故。
- 同名类型口径：既有 `ui.font.FontAdapter.FontItem`（字段 family / privateFolder）与本包 `core.host.fontlistpane.FontItem`（字段 family / path / sizeBytes / selected）重名，后续若两路口径需要合并，应派给对应域核对全限定名与默认集语义；本单未改既有件。
- 观察项（非本单缺陷）：`check-orphan-entries.py` 默认根不含 `core/host` 新子目录，新层写码期间孤儿闸对本层天然失明，建议主控在闸配置里补 host 根目录。

## 8. 回执

域: core/host/{themepresets,fontlistpane,texttransform}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W410 | 新建 12 | 测试 42 条 | 判废 0 | 对照组 0
