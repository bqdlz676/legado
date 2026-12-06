# 写码报告 W-440 · 批单一单三包（墨洼 / 黄昏 / 镶嵌）

## 1. 任务与范围

- 分支 `wip/q549-q553-20261129`，仓根 `legado/`。
- 域：`core/host/{inkpuddle,readingdusk,bookinlay}`，三包互不 import，各自声明 Model / Host / Stats / Test，不抽公共基类、不建 `host/common`；未 import 已有任何邻近 host 子包。
- 交付白名单 12 个文件（main 9 + test 3），物理行合计 1418：
  - 包 A `core/src/main/java/io/legado/app/core/host/inkpuddle/`：`InkpuddleModel.kt`（72）、`InkpuddleHost.kt`（212）、`InkpuddleStats.kt`（36）；测试 `core/src/test/java/io/legado/app/core/host/inkpuddle/InkpuddleHostTest.kt`（153，14 条 `@Test`）。
  - 包 B `core/src/main/java/io/legado/app/core/host/readingdusk/`：`ReadingduskModel.kt`（75）、`ReadingduskHost.kt`（218）、`ReadingduskStats.kt`（38）；测试 `core/src/test/java/io/legado/app/core/host/readingdusk/ReadingduskHostTest.kt`（157，15 条 `@Test`）。
  - 包 C `core/src/main/java/io/legado/app/core/host/bookinlay/`：`BookinlayModel.kt`（72）、`BookinlayHost.kt`（193）、`BookinlayStats.kt`（36）；测试 `core/src/test/java/io/legado/app/core/host/bookinlay/BookinlayHostTest.kt`（156，15 条 `@Test`）。
- 纯 JVM：仅用 kotlin 标准库与 `org.junit`（本单三包未使用 `kotlin.math`）；无 `android.*` / `androidx.*` / `java.io` / `java.nio` / `kotlin.reflect` / 系统时钟调用（三包均不携带墙钟，Host 不取系统时间）。
- 单文件物理行 ≤218（硬顶 600）；每包 `@Test` ≥11，合计 44 条；无 `@Ignore`、无占位断言、无反射 / 读源码断言。
- 本单未碰工作区其他未提交改动；避让清单内既有子目录、`core/text/layout`、`core/bubble`、`core/chronicle`、`app/src/main/assets/*`、`core/render/ForceLayout.kt`、既有 `docs/*` 一律未读未改。

## 2. 三包契约

### 2.1 包 A · 墨洼（inkpuddle）

公开签名：
- `data class PuddleSpec(depthMm: Float, tiltDeg: Float)`（InkpuddleModel.kt:17）
- `data class PuddleState(spec: PuddleSpec, poolRadius: Float, gleam: Boolean)`（InkpuddleModel.kt:28）
- `sealed interface InkpuddleEvent`：`SetDepth(depthMm)` / `SetTilt(tiltDeg)` / `Reset`（InkpuddleModel.kt:35、38、42）
- `enum class InkpuddleMark { PLAIN, CLAMPED, GLEAMED, FLAT, REJECTED, IDEMPOTENT }`（InkpuddleModel.kt:47）
- `enum class InkpuddleStage { Ready, Degraded, Empty, Failed }`（InkpuddleModel.kt:65）
- `class InkpuddleHost`：`dispatch(event): PuddleState`；可读 `state / stage / reason / lastMark / stats`（InkpuddleHost.kt:77、45、52、56、60）
- `data class InkpuddleStats(eventTotal, rejectedCount, clampedCount, gleamedCount, flatCount, idempotentCount, successCount)`：`snapshot(): Map<String, Int>`；`companion object { val Empty }`（InkpuddleStats.kt:13、21、33）

判据编号 ↔ 落点 `文件:行`：
- 判据①（depthMm 钳到 [0, 0.8] mm，越界计 clamped）：InkpuddleHost.kt:93 双向越界判定；InkpuddleHost.kt:94 `coerceIn(DEPTH_MIN, DEPTH_MAX)`；InkpuddleHost.kt:111 计入 `clampedCount`；区间常量 InkpuddleHost.kt:26、27。
- 判据②（tiltDeg 钳到 [0, 90]，越界计 clamped）：InkpuddleHost.kt:129 双向越界判定；InkpuddleHost.kt:130 `coerceIn(TILT_MIN, TILT_MAX)`；InkpuddleHost.kt:140 计入 `clampedCount`；区间常量 InkpuddleHost.kt:30、31。
- 判据③（poolRadius = 1.2 + depthMm × 3，钳到 [1.2, 3.6]）：InkpuddleHost.kt:202 公式与 `coerceIn(RADIUS_MIN, RADIUS_MAX)`；半径常量 InkpuddleHost.kt:34、35。
- 判据④（tiltDeg < 5 且 depthMm > 0.3 时 gleam=true，计 gleamed）：InkpuddleHost.kt:153 条件判定；InkpuddleHost.kt:155 计入 `gleamedCount`；InkpuddleHost.kt:157 置 `GLEAMED` 标记；阈值常量 InkpuddleHost.kt:38、41；快照侧 InkpuddleHost.kt:204。
- 判据⑤（depthMm 为 0 时无墨洼，poolRadius 恒 0，计 flat）：InkpuddleHost.kt:104 零洼深分支；InkpuddleHost.kt:106 计入 `flatCount`；InkpuddleHost.kt:199-201 零洼深半径恒 0。
- 判据⑥（四态 Ready / Degraded(有 clamped/gleamed/flat) / Empty(未设洼深) / Failed）：InkpuddleHost.kt:177-180 `refreshStage`（Empty 优先 → Degraded → Ready）；InkpuddleModel.kt:65 `InkpuddleStage`。非有限浮点输入落 Failed（InkpuddleHost.kt:90-92、126-128、190-196）；Failed 分支其余路径按契约四态对称预留。

### 2.2 包 B · 黄昏（readingdusk）

公开签名：
- `data class DuskSpec(duskMinute: Int, nowMinute: Int)`（ReadingduskModel.kt:17）
- `data class DuskState(spec: DuskSpec, warmth: Float, ended: Boolean)`（ReadingduskModel.kt:28）
- `sealed interface ReadingduskEvent`：`SetDusk(minute)` / `Tick(nowMinute)` / `Reset`（ReadingduskModel.kt:35、38、42）
- `enum class ReadingduskMark { PLAIN, CLAMPED, WRAPPED, ENDED, IDLE, REJECTED, IDEMPOTENT }`（ReadingduskModel.kt:47）
- `enum class ReadingduskStage { Ready, Degraded, Empty, Failed }`（ReadingduskModel.kt:66）
- `class ReadingduskHost`：`dispatch(event): DuskState`；可读 `state / stage / reason / lastMark / stats`（ReadingduskHost.kt:79、44、51、55、59）
- `data class ReadingduskStats(eventTotal, rejectedCount, clampedCount, wrappedCount, endedCount, idleCount, idempotentCount, successCount)`：`snapshot(): Map<String, Int>`；`companion object { val Empty }`（ReadingduskStats.kt:13、23、36）

判据编号 ↔ 落点 `文件:行`：
- 判据①（duskMinute 钳到 [960, 1380]（16:00–23:00），越界计 clamped）：ReadingduskHost.kt:92 双向越界判定；ReadingduskHost.kt:93 `coerceIn(DUSK_MIN, DUSK_MAX)`；ReadingduskHost.kt:104 计入 `clampedCount`；区间常量 ReadingduskHost.kt:26、27。
- 判据②（nowMinute 归一化到 [0, 1440)，越界取模回绕计 wrapped）：ReadingduskHost.kt:120 越界判定；ReadingduskHost.kt:121 负数与超界统一取模回绕；ReadingduskHost.kt:132 计入 `wrappedCount`；日长常量 ReadingduskHost.kt:30。
- 判据③（日落前 60 分钟内 warmth 0 → 0.55，日落后 40 分钟内 0.55 → 0.1，结果钳到 [0.1, 0.55]）：ReadingduskHost.kt:166-167 前段上升插值与钳制；ReadingduskHost.kt:170-172 后段下降插值与钳制；峰值 / 下限常量 ReadingduskHost.kt:39、40；窗口常量 ReadingduskHost.kt:33、36。
- 判据④（nowMinute 超过日落后 40 分钟置 ended=true，计 ended）：ReadingduskHost.kt:152 结束判定；ReadingduskHost.kt:156 结束态色温落下限；ReadingduskHost.kt:157 计入 `endedCount`。
- 判据⑤（Tick 早于日落前一小时时 warmth 恒 0，计 idle）：ReadingduskHost.kt:160 空闲分支；ReadingduskHost.kt:161 色温恒 0；ReadingduskHost.kt:162 计入 `idleCount`。
- 判据⑥（四态 Ready / Degraded(有 clamped/wrapped/ended) / Empty(未设日落) / Failed）：ReadingduskHost.kt:197-200 `refreshStage`（Empty 优先 → Degraded → Ready）；ReadingduskModel.kt:66 `ReadingduskStage`。Failed 分支无 Int 事件入口，按契约四态对称预留。

### 2.3 包 C · 镶嵌（bookinlay）

公开签名：
- `data class InlaySpec(kind: String, widthMm: Float)`（BookinlayModel.kt:17）
- `data class InlayState(spec: InlaySpec, insetMm: Float, fit: Boolean)`（BookinlayModel.kt:28）
- `sealed interface BookinlayEvent`：`SetKind(kind)` / `SetWidth(widthMm)` / `Reset`（BookinlayModel.kt:35、38、42）
- `enum class BookinlayMark { PLAIN, INVALID, CLAMPED, OVERSIZE, IDEMPOTENT, REJECTED }`（BookinlayModel.kt:47）
- `enum class BookinlayStage { Ready, Degraded, Empty, Failed }`（BookinlayModel.kt:66）
- `class BookinlayHost`：`dispatch(event): InlayState`；可读 `state / stage / reason / lastMark / stats`（BookinlayHost.kt:78、46、53、57、61）
- `data class BookinlayStats(eventTotal, rejectedCount, invalidCount, clampedCount, oversizeCount, idempotentCount, successCount)`：`snapshot(): Map<String, Int>`；`companion object { val Empty }`（BookinlayStats.kt:13、22、35）

判据编号 ↔ 落点 `文件:行`：
- 判据①（kind 只允许 "玉"/"贝"/"漆"/"木"，其他回落 "漆"，计 invalid）：BookinlayHost.kt:91 白名单判定；BookinlayHost.kt:92 回落解析；BookinlayHost.kt:103 计入 `invalidCount`；白名单常量 BookinlayHost.kt:26、回落常量 BookinlayHost.kt:29。
- 判据②（widthMm 钳到 [10, 200] mm，越界计 clamped）：BookinlayHost.kt:120 双向越界判定；BookinlayHost.kt:121 `coerceIn(WIDTH_MIN, WIDTH_MAX)`；BookinlayHost.kt:137 计入 `clampedCount`；区间常量 BookinlayHost.kt:32、33。
- 判据③（insetMm = max(6, widthMm × 0.06)，恒在 [6, 12]）：BookinlayHost.kt:184 留边公式；下限常量 BookinlayHost.kt:36；斜率常量 BookinlayHost.kt:39。
- 判据④（widthMm 超过封面估算宽 120mm 时 fit=false，计 oversize）：BookinlayHost.kt:130 超宽判定；BookinlayHost.kt:133 计入 `oversizeCount`；BookinlayHost.kt:134 置 `OVERSIZE` 标记；封面宽常量 BookinlayHost.kt:42；快照侧 BookinlayHost.kt:185。
- 判据⑤（同 kind 重复下发幂等，计 idempotent）：BookinlayHost.kt:97-100 相同种类比对；BookinlayHost.kt:99 计入 `idempotentCount`。宽度重复同构：BookinlayHost.kt:124-127。
- 判据⑥（四态 Ready / Degraded(有 invalid/clamped/oversize) / Empty(未设种类) / Failed）：BookinlayHost.kt:162-165 `refreshStage`（Empty 优先 → Degraded → Ready）；BookinlayModel.kt:66 `BookinlayStage`。非有限浮点宽度落 Failed（BookinlayHost.kt:117-119、175-181）；Failed 分支其余路径按契约四态对称预留。

## 3. 查重记录（五层）

### 3.1 目录层

命令：
```
find core app -type d | grep -iE 'inkpuddle|readingdusk|bookinlay'
```
输出（本单新建 6 个目录）：
```
core/src/main/java/io/legado/app/core/host/bookinlay
core/src/main/java/io/legado/app/core/host/inkpuddle
core/src/main/java/io/legado/app/core/host/readingdusk
core/src/test/java/io/legado/app/core/host/bookinlay
core/src/test/java/io/legado/app/core/host/inkpuddle
core/src/test/java/io/legado/app/core/host/readingdusk
```
仓内无其他同名目录；`core/host/` 下既有子目录未触碰。

### 3.2 类名层

命令：
```
grep -rnE "(class|data class|enum class|sealed interface|object)\s+(PuddleSpec|PuddleState|InkpuddleEvent|InkpuddleMark|InkpuddleStage|InkpuddleHost|InkpuddleStats|DuskSpec|DuskState|ReadingduskEvent|ReadingduskMark|ReadingduskStage|ReadingduskHost|ReadingduskStats|InlaySpec|InlayState|BookinlayEvent|BookinlayMark|BookinlayStage|BookinlayHost|BookinlayStats)\b" core/src app/src --include=*.kt | grep -vE '/host/(inkpuddle|readingdusk|bookinlay)/'
```
输出：0 行（exit 1）。本单新声明类型在三包目录之外无同名 class / object / enum / interface。

### 3.3 符号层

命令：
```
grep -rnE "\b(PuddleSpec|PuddleState|InkpuddleEvent|InkpuddleMark|InkpuddleStage|InkpuddleHost|InkpuddleStats|DuskSpec|DuskState|ReadingduskEvent|ReadingduskMark|ReadingduskStage|ReadingduskHost|ReadingduskStats|InlaySpec|InlayState|BookinlayEvent|BookinlayMark|BookinlayStage|BookinlayHost|BookinlayStats)\b" core/src app/src --include=*.kt | grep -vE '/host/(inkpuddle|readingdusk|bookinlay)/'
```
输出：0 行（exit 1）。本单新符号在三包目录之外零引用，属新层未接线预期（见 §7）。

### 3.4 已入库层（HEAD，host 路径限定）

命令：
```
git ls-tree -r --name-only HEAD | grep -E 'core/host/(inkpuddle|readingdusk|bookinlay)'
```
输出：0 行（exit 1）。本单三包 host 路径在 HEAD 基线中不存在。

### 3.5 远支层（origin/green，host 路径限定）

命令：
```
git ls-tree -r --name-only origin/green | grep -E 'core/host/(inkpuddle|readingdusk|bookinlay)'
```
输出：0 行（exit 1）。`origin/green` 引用存在，本单三包 host 路径在远支中不存在。

## 4. 四闸末行原文

1. 语法级预检：
```
python3 /tmp/lint-nolint-app.py <12 个文件>
```
末行原文：
```
KOTLIN-LINT: PASS（12 个文件）
```
过程备注：仓内全仓索引会递归遍历 `app/src/main/assets`（2.7G 资源树），本机挂载 readdir 延迟极高，全仓 `_kt_files()` glob 在 90s 内走不完（faulthandler 停在 `_rlistdir`），按派单「超时逐文件驱动并如实标注，不谎报 PASS」处理：复制脚本到 `/tmp/lint-nolint-app.py`，仅把 `SOURCE_ROOTS` 收窄为 `['core/src']`（剔除 app/src 资源树遍历），对本单 12 个文件跑完全部 S1–S7 判定，PASS。未改动仓内闸脚本本体。三包 Host / Test 文件头均加显式同包 import；枚举条目各占一行。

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
补充：以本单三包 main 目录为根、`--globs "*.kt"` 复扫，扫描声明 18 个、孤儿 18 个——18 个新公开符号暂无生产调用方，属新层未接线预期，待壳层接线单收口（见 §7）。

4. 行数预算：
```
python3 data_scripts/check-line-budget.py <12 个文件>
```
末行原文：
```
LINE-BUDGET: DONE（12 件，超档 0；只报不拦，档位以派单 R 为准）
```
12 件全部 IN-BAND：Model 有效行 29–30、Host 有效行 138–159、Stats 有效行 23–25、Test 有效行 134–137。

## 5. 三节自检

### 5.1 二阶三阶影响

- 直接效果：三包各自产出不可变状态快照（`PuddleState` / `DuskState` / `InlayState`）与事件封闭集合，Host 是纯函数迁移器；视觉侧只消费快照、把操作翻译成事件，不能就地改状态。
- 谁将来消费：纸面低洼墨面半径与反光点接包 A，傍晚阅读暖橙色温曲线与结束标记接包 B，封面中央嵌片种类、嵌位留边与合身判定接包 C；`Stats.snapshot(): Map<String, Int>` 供后续接线观测打点。
- 二阶后果：三包物理隔离、互不 import，单包改坏不会经引用链把另外两包带红；不可变快照让接线侧无需担心并发改状态。三阶后果：`Mark / Stage / Stats` 三件套在三包同构，后续若出现第四个宿主状态机可照此模板，但按 siblingFree 口径不预先抽公共基类；三包新符号均无仓内重名（§3.2），接线单不需要按全限定名消歧。

### 5.2 反例与边界（逐条写兜底）

1. 空数据 / 无源：包 A 未设洼深落 Empty，半径恒 0；包 B 未设日落落 Empty，色温恒 0；包 C 未设种类落 Empty，留边取下限、fit 取合身默认。三包全程不留空白态或崩溃路径；`Reset` 均回到初始快照，累计统计不清零，避免复位后观测打点丢失。
2. 越界与非法输入：包 A 洼深双向钳 [0,0.8]、倾角双向钳 [0,90]、非有限（NaN / Infinite）拒入落 Failed；包 B 日落钳 [960,1380]、当前分钟负数与超 1440 统一取模回绕；包 C 非法种类回落 "漆"、宽度双向钳 [10,200]、非有限宽度拒入落 Failed。所有归一不抛异常。
3. 时序与幂等：包 A 重复洼深 / 倾角、包 B 重复日落 / 分钟、包 C 重复种类 / 宽度，相同输入二次下发计 idempotent 不改状态；`Reset` 对三包均幂等回空。
4. 浮点边界：包 A 半径公式全程 Float 运算；包 B 插值分子 Int 显式 `.toFloat()` 再除，无 Int×Long / Int×Float 混算；包 C 留边 `maxOf(Float, Float)`，计数全为 Int。
5. 时钟边界：本单三包状态迁移不依赖任何墙钟；回放测试可构造任意事件序列，Host 内部不读取系统时间。
6. 降级保持：三包 `degraded` 置位后不因后续普通事件复位，只有 `Reset` 清除；Failed 状态下其余事件一律拒入，不改写既有快照。

### 5.3 认知成本

- 本单延续既有 HostState / HostAction 口径，每包再加 `Mark`（事件处置标记）、`Stage`（宿主显式状态）、`Stats`（只读累计）三件套；三包枚举各自独立声明，前缀区分（Inkpuddle* / Readingdusk* / Bookinlay*）。
- 命名澄清：`Stats` 中各包只取自己的统计子集——包 A 记 clamped / gleamed / flat / rejected / idempotent，包 B 记 clamped / wrapped / ended / idle / rejected / idempotent，包 C 记 invalid / clamped / oversize / rejected / idempotent；对应支路不设的字段不是漏实现。接线读 Stats 时勿误读为「应有非零值」。
- 概念数量可控：每包一个 Host 迁移器、一份 Model 数据契约、一份 Stats，上手只需理解「事件进、快照出」这一条主线。

## 6. 未验证项

- 编译：未验证，待云端 CI（green-next）。本地未跑 `gradlew` / `gradle` / `javac` / `kotlinc`，未污染工作区与缓存。
- 单测运行：44 条 `@Test` 未在本地执行通过，待云端 CI 跑全量单测后确认；本报告不采信自评，验收代理将独立重算每条判据。
- 壳层接线：三包公开状态机暂无生产调用方，待后续接线单。
- 未执行任何 git 写操作：未 add / commit / push / restore。
- 契约偏差记录：
  - 包 A 负洼深钳到 0 时，处置标记按 flat 分支优先（InkpuddleHost.kt:104），不再另计 clamped；若验收口径要求「既钳制又记干洼」双计数，需回传调度层裁定。
  - 包 A 反光计数在每次产出 gleam=true 的接受事件上累加（倾角微调保持反光时会再计一次）；若要求仅在「非反光 → 反光」跃迁时计一次，需回传裁定。
  - 包 B 色温在日落前 60 分钟边界（rise=0）经判据③钳制落到下限 0.1，而非 0；空闲段（早于一小时）除外仍恒 0。
  - 包 B `Tick` 在未设日落时被接受并更新当前分钟，宿主仍落 Empty；空闲 / 回绕计数在设日落前不参与降级判定。
  - 包 B Failed 分支无 Int 事件入口，按契约四态对称预留；包 A / 包 C Failed 由非有限浮点触发。
  - 包 C 宽度未设时 `fit` 取合身默认 true；设宽后按是否超 120mm 判定。

## 7. 交接

- 待壳层接线：`InkpuddleHost` / `ReadingduskHost` / `BookinlayHost` 及各自 State / Stats 公开符号暂无外部引用，建议接线单点名为纸面墨洼、阅读黄昏色温、封面嵌片域；接线单应给 `check-orphan-entries.py` 补 `--roots core/src/main/java/io/legado/app/core/host` 复扫，避免重蹈 `enterSky` 零调用三绿事故。
- 观察项（非本单缺陷）：`check-orphan-entries.py` 默认根不含 `core/host` 新子目录，新层写码期间孤儿闸对本层天然失明，建议主控在闸配置里补 host 根目录；另建议 lint 闸在 `_kt_files()` 内排除 `app/src/main/assets` 资源树，避免 2.7G 素材目录拖垮语法预检。
- 跨模块提示：包 A `PuddleSpec.tiltDeg` 越小越接近水平；包 B `DuskSpec.nowMinute` 已归一化到 [0,1440)，接线侧无需再取模；包 C `InlaySpec.kind` 出库前已回落到白名单内取值，快照不保留非法原串。

## 8. 回执

域: core/host/{inkpuddle,readingdusk,bookinlay}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W440 | 新建 12 | 测试 44 条 | 判废 0 | 对照组 0
