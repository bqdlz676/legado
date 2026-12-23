# 写码报告 W-416 · 批单一单三包（页码滑条 / 字体向导 / 词条卡片）

## 1. 任务与范围

- 分支 `wip/q549-q553-20261129`，仓根 `legado/`。
- 域：`core/host/{pageslider,readingfontwizard,dictwordcard}`，三包互不 import，各自声明 Model / Host / Stats / Test，不抽公共基类、不建 `host/common`。
- 交付白名单 12 个文件（main 9 + test 3），物理行合计 1418：
  - 包 A `core/src/main/java/io/legado/app/core/host/pageslider/`：`PageSliderModel.kt`（65）、`PageSliderHost.kt`（209）、`PageSliderStats.kt`（31）；测试 `core/src/test/java/io/legado/app/core/host/pageslider/PageSliderHostTest.kt`（179，16 条 `@Test`）。
  - 包 B `core/src/main/java/io/legado/app/core/host/readingfontwizard/`：`ReadingFontWizardModel.kt`（73）、`ReadingFontWizardHost.kt`（201）、`ReadingFontWizardStats.kt`（29）；测试 `core/src/test/java/io/legado/app/core/host/readingfontwizard/ReadingFontWizardHostTest.kt`（178，16 条 `@Test`）。
  - 包 C `core/src/main/java/io/legado/app/core/host/dictwordcard/`：`DictWordCardModel.kt`（85）、`DictWordCardHost.kt`（149）、`DictWordCardStats.kt`（33）；测试 `core/src/test/java/io/legado/app/core/host/dictwordcard/DictWordCardHostTest.kt`（186，14 条 `@Test`）。
- 纯 JVM：仅用 kotlin 标准库、`kotlin.math`（本三包未实际引用）与 `org.junit`；无 `android.*` / `androidx.*` / `java.io` / `java.nio` / 系统时钟调用（三包均不携带时间量，Host 不取系统时钟）。
- 单文件物理行 ≤209（硬顶 600）；每包 `@Test` ≥11，合计 46 条；无 `@Ignore`、无占位断言、无反射 / 读源码断言。
- 本单未碰工作区其他未提交改动；避让清单内既有子目录（fontsizeplate / fontfallback / dictionarypopup 等）与 `core/a2/`、`.gitignore`、`app/src/main/assets/*`、`core/render/ForceLayout.kt`、既有 `docs/*` 一律未读未改。

## 2. 三包契约

### 2.1 包 A · 页码滑条状态机（pageslider）

公开签名：
- `data class SliderState(value: Int, min: Int, max: Int, step: Int, dragging: Boolean)`（Model.kt:17）
- `sealed interface PageSliderEvent`：`SetRange(min, max, step)` / `Seek(value)` / `Nudge(dir)` / `BeginDrag` / `EndDrag` / `Reset`（Model.kt:26）
- `enum class PageSliderMark { PLAIN, INVALID, CLAMPED, SNAPPED, REJECTED }`（Model.kt:51）
- `enum class PageSliderStage { Ready, Degraded, Empty, Failed }`（Model.kt:60）
- `class PageSliderHost`：`dispatch(event): SliderState`；可读 `slider / stage / reason / lastMark / lastHint / stats`（Host.kt:21、25、29、33、37、41）
- `data class PageSliderStats(eventTotal, rejectedCount, invalidCount, clampedCount, snappedCount)`：`snapshot(): Map<String, Int>`；`companion object { val Empty }`（Stats.kt:10、19、29）

判据编号 ↔ 落点 `文件:行`：
- 判据①（min 必须 ≥0 且 max > min，否则回落 0..1 计 invalid）：Host.kt:63 `rangeInvalid = min < 0 || max <= min`；Host.kt:65-67 检出即 `invalidCount+1`；Host.kt:71-72 回落 `DEFAULT_MIN/DEFAULT_MAX`。
- 判据②（step 最小 1，≤0 回落 1 计 invalid）：Host.kt:64 `stepInvalid = step <= 0`；Host.kt:68-70 检出即 `invalidCount+1`；Host.kt:73 回落 `DEFAULT_STEP`。
- 判据③（Seek 先钳到 [min,max] 再向下对齐 step 倍数；钳制计 clamped、对齐计 snapped）：Host.kt:91-92 `onSeek` 调 `alignToStep`；Host.kt:171-181 先 `coerceIn` 出区间（`clampedFlag`），再以 min 为基准整除取整（`snappedFlag`）；Host.kt:101-102 分别累计 `clampedCount / snappedCount`。
- 判据④（Nudge 在边界不动且计 rejected）：Host.kt:116-121 下边界 `value <= min`、上边界 `value >= max` 命中即 `reject()`，状态不变、`rejectedCount+1`。
- 判据⑤（拖动中 Seek 允许、Nudge 被拒计 rejected）：Host.kt:108-111 `slider.dragging` 为真时 Nudge 直接 `reject()`；Seek 支路 Host.kt:91 不设拖拽门槛，拖拽中照常取值。
- 判据⑥（三态 Ready / Degraded(有 invalid/snapped/clamped) / Empty(未设范围) / Failed）：Host.kt:183-189 `deriveStage`（Failed 优先 → Empty → Degraded → Ready）；Model.kt:61 `PageSliderStage`。本包事件集合内无独立失败入口，Failed 分支为契约对称预留，当前不可达。

### 2.2 包 B · 阅读字体向导状态机（readingfontwizard）

公开签名：
- `enum class WizardStep { PICK_FAMILY, PICK_SIZE, PICK_WEIGHT, CONFIRM }`（Model.kt:9）
- `data class WizardState(step, family: String?, sizeSp: Float, weight: Int, confirmed: Boolean)`（Model.kt:25）
- `sealed interface ReadingFontWizardEvent`：`PickFamily(family)` / `PickSize(sizeSp)` / `PickWeight(weight)` / `Back` / `Confirm` / `Reset`（Model.kt:34）
- `enum class ReadingFontWizardMark { PLAIN, REJECTED, INVALID, KEPT, CONFIRMED }`（Model.kt:59）
- `enum class ReadingFontWizardStage { Ready, Degraded, Empty, Failed }`（Model.kt:68）
- `class ReadingFontWizardHost`：`dispatch(event): WizardState`；可读 `state / stage / reason / lastMark / lastHint / stats`（Host.kt:23、33、37、41、45、49）
- `data class ReadingFontWizardStats(eventTotal, rejectedCount, invalidCount, keptCount)`：`snapshot(): Map<String, Int>`；`companion object { val Empty }`（Stats.kt:10、18、27）

判据编号 ↔ 落点 `文件:行`：
- 判据①（步骤顺序推进，跳步被拒计 rejected）：Host.kt:96 `PickSize` 要求 `family != null && step == PICK_SIZE`，否则 `reject()`；Host.kt:108 `PickWeight` 要求 `family != null && step == PICK_WEIGHT`，否则 `reject()`。
- 判据②（sizeSp 钳到 [10,32]；weight 只允许 300/400/500/600/700，其他回落 400 计 invalid）：Host.kt:100 字号 `coerceIn(SIZE_MIN, SIZE_MAX)`（静默归一）；Host.kt:112 `weight in VALID_WEIGHTS`；Host.kt:113 非法回落 `DEFAULT_WEIGHT`；Host.kt:119 `invalidCount+1`、`INVALID`。
- 判据③（Back 退一步；CONFIRM 退回 PICK_WEIGHT 并清 confirmed）：Host.kt:126-135 `nextStep` 逐级映射；Host.kt:136-137 CONFIRM 回退时 `confirmed = false`；PICK_FAMILY 步 Back 命中 Host.kt:128-130 `reject()`。
- 判据④（Confirm 只在 CONFIRM 步且前序非空时生效，否则 rejected）：Host.kt:144 `step != CONFIRM || family == null` 即 `reject()`；Host.kt:147-150 通过则 `confirmed = true`、`CONFIRMED`。
- 判据⑤（重选 family 后 size/weight 保留，计 kept）：Host.kt:85-92 家族非空且与旧值不同 → 只更新 `family`，`sizeSp / weight` 原样带入；Host.kt:91 `keptCount+1`、`KEPT`。
- 判据⑥（三态 Ready / Degraded(有 invalid/kept) / Empty(未开始) / Failed）：Host.kt:176-182 `deriveStage`（Failed 优先 → Empty → Degraded → Ready）；Model.kt:72 `ReadingFontWizardStage`。本包事件集合内无独立失败入口，Failed 分支为契约对称预留，当前不可达。

### 2.3 包 C · 词条卡片状态机（dictwordcard）

公开签名：
- `data class WordSense(pos: String, meaning: String)`（Model.kt:14）
- `data class WordCard(word: String, phonetic: String?, senses: List<WordSense>, source: String)`（Model.kt:27）
- `data class WordCardState(card: WordCard?, expanded: Boolean, star: Boolean)`（Model.kt:41）
- `sealed interface DictWordCardEvent`：`Load(card)` / `ToggleExpand` / `ToggleStar` / `Clear` / `Reset`（Model.kt:48）
- `enum class DictWordCardMark { PLAIN, REJECTED, NOOP, DROPPED, NULL_PHONETIC, ORDERED }`（Model.kt:70）
- `enum class DictWordCardStage { Ready, Degraded, Empty, Failed }`（Model.kt:80）
- `class DictWordCardHost`：`dispatch(event): WordCardState`；`phoneticDisplay(): String`；可读 `state / stage / reason / lastMark / lastHint / stats`（Host.kt:23、27、31、35、39、43；Host.kt:128）
- `data class DictWordCardStats(eventTotal, rejectedCount, droppedCount, nullPhoneticCount, noopCount, orderedCount)`：`snapshot(): Map<String, Int>`；`companion object { val Empty }`（Stats.kt:10、20、31）

判据编号 ↔ 落点 `文件:行`：
- 判据①（phonetic 为 null 显示空串不占位斜杠，计 nullPhonetic）：Host.kt:65 `nullPhonetic = card.phonetic == null`；Host.kt:77 `nullPhoneticCount+1`；Host.kt:128 `phoneticDisplay()` 回落 `""`。
- 判据②（senses 按 pos 稳定排序，同 pos 保持原序，计 ordered）：Host.kt:63 `sortedBy { it.pos }`（stdlib 稳定排序）；Host.kt:64 `reordered = kept != sorted`；Host.kt:78 `orderedCount+1`。
- 判据③（ToggleStar 在 card 为 null 时被拒计 rejected）：Host.kt:84-87 `state.card == null` 即 `reject()`，收藏态不变。
- 判据④（ToggleExpand 在 senses ≤2 时无效，计 noop）：Host.kt:100 `card.senses.size <= EXPAND_THRESHOLD`；Host.kt:101-105 `noopCount+1`、`NOOP`，展开态不变。
- 判据⑤（meaning 为空的义项被过滤，计 dropped）：Host.kt:61 `count { it.meaning.isBlank() }`；Host.kt:62 `filter { it.meaning.isNotBlank() }`；Host.kt:76 `droppedCount+dropped`。
- 判据⑥（三态 Ready / Degraded(有 dropped/nullPhonetic) / Empty(无卡片) / Failed）：Host.kt:136-142 `deriveStage`（Failed 优先 → Empty → Degraded → Ready）；Model.kt:85 `DictWordCardStage`。本包事件集合内无独立失败入口，Failed 分支为契约对称预留，当前不可达。

## 3. 查重记录（五层）

### 3.1 目录层

命令：
```
find core app -type d | grep -iE 'pageslider|readingfontwizard|dictwordcard'
```
输出（本单新建 6 个目录）：
```
core/src/main/java/io/legado/app/core/host/dictwordcard
core/src/main/java/io/legado/app/core/host/pageslider
core/src/main/java/io/legado/app/core/host/readingfontwizard
core/src/test/java/io/legado/app/core/host/dictwordcard
core/src/test/java/io/legado/app/core/host/pageslider
core/src/test/java/io/legado/app/core/host/readingfontwizard
```
仓内无其他同名目录；`core/host/` 下既有子目录未触碰。

### 3.2 类名层

命令：
```
grep -rnE '(class|data class|enum class|sealed interface|object)\s+(SliderState|PageSliderEvent|PageSliderMark|PageSliderStage|PageSliderHost|PageSliderStats|WizardStep|WizardState|ReadingFontWizardEvent|ReadingFontWizardMark|ReadingFontWizardStage|ReadingFontWizardHost|ReadingFontWizardStats|WordSense|WordCard|WordCardState|DictWordCardEvent|DictWordCardMark|DictWordCardStage|DictWordCardHost|DictWordCardStats)\b' core/src app/src | grep -vE '/host/(pageslider|readingfontwizard|dictwordcard)/'
```
输出一处简单名撞车：
- `core/src/main/java/io/legado/app/core/host/dynastyslider/DynastySliderModel.kt:31`：`data class SliderState(...)`（包 `host.dynastyslider`，字段 offset / snappedIndex / dragging / velocity，与本包 `host.pageslider.SliderState(value, min, max, step, dragging)` 字段集合不同）。两包互不 import，接线侧须按全限定名区分。

### 3.3 符号层

命令（逐个新公开符号，core/src + app/src，排除本单三包 host 目录）：
```
grep -rnE '\b(SliderState|PageSliderEvent|PageSliderMark|PageSliderStage|PageSliderHost|PageSliderStats|WizardStep|WizardState|ReadingFontWizardEvent|ReadingFontWizardMark|ReadingFontWizardStage|ReadingFontWizardHost|ReadingFontWizardStats|WordSense|WordCard|WordCardState|DictWordCardEvent|DictWordCardMark|DictWordCardStage|DictWordCardHost|DictWordCardStats)\b' core/src app/src | grep -vE '/host/(pageslider|readingfontwizard|dictwordcard)/'
```
输出结论：
- `SliderState` 外部命中全部归 `host.dynastyslider` 既有状态机（`DynastySliderModel.kt:31`、`DynastySliderHost.kt:7/34/61/73/80/94/137/163/177/184`），与本包字段语义无交集。
- 本包其余新符号（Host / Stats / Event / Mark / Stage / State / 数据类等）在三包目录之外零引用，属新层未接线预期（见 §7）。

### 3.4 已入库层（HEAD，host 路径限定）

命令：
```
git ls-tree -r --name-only HEAD | grep -E 'core/host/(pageslider|readingfontwizard|dictwordcard)'
```
输出：0 行（exit 1）。本单三包 host 路径在 HEAD 基线中不存在。

### 3.5 远支层（origin/green，host 路径限定）

命令：
```
git ls-tree -r --name-only origin/green | grep -E 'core/host/(pageslider|readingfontwizard|dictwordcard)'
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

3. 孤儿入口清单：
```
python3 data_scripts/check-orphan-entries.py --list
```
末行原文（默认根摸底）：
```
扫描声明 19 个；无外部引用 0 个：
```
补充：以本单三包 main 目录为根、`--globs Page Reading Dict` 复扫，扫描声明 18 个、无外部引用 18 个——18 个新公开符号暂无生产调用方，属新层未接线预期，待壳层接线单收口（见 §7）。

4. 行数预算：
```
python3 data_scripts/check-line-budget.py <12 个文件>
```
末行原文：
```
LINE-BUDGET: DONE（12 件，超档 0；只报不拦，档位以派单 R 为准）
```
12 件全部 IN-BAND：Model 有效行 29–37、Host 有效行 113–163、Stats 有效行 17–21、Test 有效行 155–166。

## 5. 三节自检

### 5.1 二阶三阶影响

- 直接效果：三包各自产出不可变状态快照（`SliderState` / `WizardState` / `WordCardState`）与事件封闭集合，Host 是纯函数迁移器；视觉侧只消费快照、把操作翻译成事件，不能就地改状态。
- 谁将来消费：正文翻页控件接包 A，阅读设置里的字体选择向导接包 B，词典弹层的词条卡片接包 C；`Stats.snapshot(): Map<String, Int>` 供后续接线观测打点。
- 二阶后果：三包物理隔离、互不 import，单包改坏不会经引用链把另外两包带红；不可变快照让接线侧无需担心并发改状态。三阶后果：`Mark / Stage / Stats` 三件套在三包同构，后续若出现第四个宿主状态机可照此模板，但按 siblingFree 口径不预先抽公共基类；简单名 `SliderState` 与 `host.dynastyslider.SliderState` 重名，接线单须按全限定名区分，避免裸 import 串包。

### 5.2 反例与边界（逐条写兜底）

1. 空数据 / 无源：包 A 未设范围时落 Empty，Seek / Nudge 在默认 0..1 上仍可动作、不抛异常；包 B 未选家族时落 Empty，跳步 PickSize / PickWeight 一律驳回；包 C 无卡片时落 Empty，ToggleStar / ToggleExpand 被拒。全程不留空白态。
2. 越界与非法输入：包 A 负下界、上界不大于下界、非正步长各自回落默认值并计 invalid；Seek 越界先钳再对齐；包 B 字号越界静默钳到 [10,32]，字重非法回落 400 计 invalid；包 C 空白释义义项入表即过滤，不进可见清单。
3. 时序与幂等：包 A 拖拽中禁止 Nudge 但放行 Seek；同一边界重复 Nudge 只累计 rejected、不改动值；包 B 同一家庭重复 PickFamily 为幂等 PLAIN，不重复计 kept；包 C 同一卡片重复 Load 重走过滤排序，收藏 / 展开态每次载入复位。
4. 快照回退：三包 `Reset`（包 C 另有 `Clear`）均回到初始快照；累计统计不清零，避免复位后观测打点丢失。包 C `Clear` 与 `Reset` 语义一致（清卡片、留统计），区别仅在 Reset 额外清 reason 标记位，为后续失败支路预留。
5. 时钟边界：本单三包状态迁移不依赖任何墙钟；回放测试可构造任意事件序列，Host 内部不读取系统时间。
6. 排序稳定边界：包C 同词性义项保持输入原序；不同词性按字母序重排，仅在顺序实际改变时计 ordered；音标缺省不输出占位斜杠，展示侧取空串即可。

### 5.3 认知成本

- 本单延续既有 HostState / HostAction 口径，每包再加 `Mark`（事件处置标记）、`Stage`（宿主显式状态）、`Stats`（只读累计）三件套；三包枚举各自独立声明，前缀区分（PageSlider* / ReadingFontWizard* / DictWordCard*）。
- 命名澄清：`Stats` 中各包只取自己的统计子集——包 A 记 invalid / clamped / snapped / rejected，包 B 记 invalid / kept / rejected，包 C 记 dropped / nullPhonetic / noop / ordered / rejected；包 B 无钳制支路、包 A/C 无保留支路，对应字段不设，不是漏实现。接线读 Stats 时勿误读为「应有非零值」。
- 概念数量可控：每包一个 Host 迁移器、一份 Model 数据契约、一份 Stats，上手只需理解「事件进、快照出」这一条主线；包 C 的 `phoneticDisplay()` 是事件封闭集合之外的只读辅助入口，不属于 `DictWordCardEvent`。

## 6. 未验证项

- 编译：未验证，待云端 CI（green-next）。本地未跑 `gradlew` / `gradle` / `javac` / `kotlinc`，未污染工作区与缓存。
- 单测运行：46 条 `@Test` 未在本地执行通过，待云端 CI 跑全量单测后确认；本报告不采信自评，验收代理将独立重算每条判据。
- 壳层接线：三包公开状态机暂无生产调用方，待后续接线单。
- 未执行任何 git 写操作：未 add / commit / push / restore。
- 契约偏差记录：派单事件简写为 `SetRange(min, max)`，判据②要求 step 可配置且 ≤0 回落 1，故落地为 `SetRange(min, max, step)` 三参；step 经此事件进入 `SliderState`，无第二个步长入口。若验收口径要求双参，需回传调度层裁定。

## 7. 交接

- 待壳层接线：`PageSliderHost` / `ReadingFontWizardHost` / `DictWordCardHost` 及各自 State / Stats 公开符号暂无外部引用，建议接线单点名为正文翻页滑条约、阅读字体向导语、词典词条卡片域；接线单应给 `check-orphan-entries.py` 补 `--roots core/src/main/java/io/legado/app/core/host` 复扫，避免重蹈 `enterSky` 零调用三绿事故。
- 同名类型口径：既有 `host.dynastyslider.SliderState`（字段 offset / snappedIndex / dragging / velocity）与本包 `host.pageslider.SliderState`（字段 value / min / max / step / dragging）重名，后续若两路口径需要合并，应派给对应域核对全限定名与默认集语义；本单未改既有件。
- 观察项（非本单缺陷）：`check-orphan-entries.py` 默认根不含 `core/host` 新子目录，新层写码期间孤儿闸对本层天然失明，建议主控在闸配置里补 host 根目录。

## 8. 回执

域: core/host/{pageslider,readingfontwizard,dictwordcard}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W416 | 新建 12 | 测试 46 条 | 判废 0 | 对照组 0
