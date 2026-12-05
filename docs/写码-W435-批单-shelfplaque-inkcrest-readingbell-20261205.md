# 写码-W435-批单-shelfplaque-inkcrest-readingbell-20261205

## 1. 范围

`core/src/main/java/io/legado/app/core/host/` 下新建三包纯 JVM 状态机：`shelfplaque`（书架铭牌）、`inkcrest`（墨纹冠饰）、`readingbell`（阅读铃）；每包 Model / Host / Stats 三件生产件 + 一件 Test，共 12 个文件。

- 依赖面：仅 Kotlin 标准库 + kotlin.math（仅 shelfplaque 用 `min`）+ org.junit；未 import android / androidx / java.io / java.nio，未取系统时钟，三包互不 import，也未 import core/host 其他子包。
- 避让：未触碰 core/host 其他子目录、core/text/layout、core/bubble、core/chronicle、app/src/main/java/io/legado/app/help/artifact、.gitignore、app/src/main/assets、core/render/ForceLayout.kt、既有 docs。
- 未本地编译（未跑 gradlew / gradle / javac / kotlinc），未做任何 git 写操作（未 add / commit / push / restore）。

### 1.1 件清单与物理行数

生产件：

1. `shelfplaque/ShelfplaqueModel.kt`（69 行）：`PlaqueSpec(group, bookCount)`、`PlaqueState(spec, plateWidthDp, overflow)`、`ShelfplaqueEvent`（DataReady / Reset）、`ShelfplaqueMark`、`ShelfplaqueStage`。
2. `shelfplaque/ShelfplaqueHost.kt`（194 行）：`dispatch(event): PlaqueState`；可读字段 `state / stage / reason / lastMark / stats`。
3. `shelfplaque/ShelfplaqueStats.kt`（36 行）：事件总数、拒数、dropped / clamped / truncated / deduped、成功数；`snapshot(): Map<String, Int>`；`companion object { val Empty }`。
4. `inkcrest/InkcrestModel.kt`（69 行）：`CrestSpec(level, titleLength)`、`CrestState(spec, arcCount, wide)`、`InkcrestEvent`（SetLevel / SetTitleLength / Reset）、`InkcrestMark`、`InkcrestStage`。
5. `inkcrest/InkcrestHost.kt`（168 行）：`dispatch(event): CrestState`；可读字段同上。
6. `inkcrest/InkcrestStats.kt`（34 行）：事件总数、拒数、clamped / wide / idempotent、成功数；快照 + Empty。
7. `readingbell/ReadingbellModel.kt`（75 行）：`BellSpec(intervalMin, muted)`、`BellState(spec, rings, nextAtMin)`、`ReadingbellEvent`（SetInterval / SetMuted / Ring / Reset）、`ReadingbellMark`、`ReadingbellStage`。
8. `readingbell/ReadingbellHost.kt`（210 行）：`dispatch(event): BellState`；可读字段同上。
9. `readingbell/ReadingbellStats.kt`（36 行）：事件总数、拒数、clamped / wrapped / remapped / idempotent、成功数；快照 + Empty。

测试件：

10. `shelfplaque/ShelfplaqueHostTest.kt`（151 行，13 条 `@Test`）。
11. `inkcrest/InkcrestHostTest.kt`（148 行，14 条 `@Test`）。
12. `readingbell/ReadingbellHostTest.kt`（148 行，13 条 `@Test`）。

物理行合计 1338；测试合计 40 条 `@Test`；无 `@Ignore`，无占位断言。

## 2. 契约（判据编号 ↔ 文件:行）

### 2.1 包 A shelfplaque

- 判据①（分组名空白整条跳过，计 dropped）：`ShelfplaqueHost.kt:97-100`（`isBlank` → `dropped += 1` → `continue`）；计数归集 `133-135`。
- 判据②（bookCount 钳到 [0, 500]，越界计 clamped）：`ShelfplaqueHost.kt:103-106`；常量 `BOOK_MIN/BOOK_MAX` 见 `27-30`。
- 判据③（牌宽 = 64 + min(120, bookCount × 0.8)，钳到 [64, 184]）：`ShelfplaqueHost.kt:126-127`；常量 `WIDTH_BASE/WIDTH_EXTRA_MAX/WIDTH_PER_BOOK/WIDTH_MIN/WIDTH_MAX` 见 `33-41`。
- 判据④（分组名超 8 字 overflow=true，牌面只留前 8 字，计 truncated）：`ShelfplaqueHost.kt:122-125`（溢出判定与计数）、`128`（`take(NAME_MAX_CHARS)`）；阈值 `NAME_MAX_CHARS = 8` 见 `44`。
- 判据⑤（同名分组折叠，保留书数多者，计 deduped）：`ShelfplaqueHost.kt:108-116`（命中既有键 `deduped += 1`，仅当新书数更大才覆盖）。
- 判据⑥（Ready / Degraded(有 dropped/clamped/truncated/deduped) / Empty(无分组) / Failed）：`refreshStage` `172-180`；降级置位 `145-147`；Empty 分支 `177`。

### 2.2 包 B inkcrest

- 判据①（level 钳到 [1, 4]，越界计 clamped）：`InkcrestHost.kt:81-82`；常量 `LEVEL_MIN/LEVEL_MAX` 见 `29-31`。
- 判据②（arcCount = level × 2 + 1，恒在 [3, 9]）：`InkcrestHost.kt:160`（`level * 2 + 1`）；level ∈ [1,4] 故段数 ∈ [3,9]。
- 判据③（titleLength > 20 时 wide=true，计 wide）：`InkcrestHost.kt:118`（宽幅判定）、`121-123`（计数与降级）；阈值 `WIDE_THRESHOLD = 20` 见 `32`；发布态宽幅 `164`。
- 判据④（titleLength ≤ 0 冠饰不绘制，计 rejected）：`InkcrestHost.kt:107-108`；统一拒入 `153-156`。
- 判据⑤（连续相同 level 与 titleLength 幂等，计 idempotent）：SetLevel 路径 `84-87`；SetTitleLength 路径 `111-114`；重复事件不改状态、不计 success。
- 判据⑥（Ready / Degraded(有 clamped/wide) / Empty(未设标题) / Failed）：`refreshStage` `142-150`；Empty 分支 `147`。

### 2.3 包 C readingbell

- 判据①（intervalMin 钳到 [5, 120]，越界计 clamped）：`ReadingbellHost.kt:92`；常量 `INTERVAL_MIN/INTERVAL_MAX` 见 `28-30`；计数 `112-115`。
- 判据②（静音时 Ring 被拒，计 rejected）：`ReadingbellHost.kt:144-145`；未设间隔拒入 `140-141`；统一拒入 `196-199`。
- 判据③（Ring 成功 rings+1、nextAtMin = rings × intervalMin，超 24×60 回绕计 wrapped）：`ReadingbellHost.kt:154-161`；日长常量 `DAY_MINUTES = 24 * 60` 见 `32`。
- 判据④（intervalMin 变化时 nextAtMin 按比例重算，计 remapped）：`ReadingbellHost.kt:97-106`（rings > 0 时按新间隔重算并复判回绕）。
- 判据⑤（同一时刻重复 Ring，rings 未变，幂等计 idempotent）：`ReadingbellHost.kt:148-151`；去抖标记 `ringPending` 声明 `71`、置位 `165`、被其他事件清掉 `94/128/177`。
- 判据⑥（Ready / Degraded(有 clamped/wrapped/remapped) / Empty(未设间隔) / Failed）：`refreshStage` `185-193`；Empty 分支 `190`。

## 3. 查重记录（五层）

### 3.1 目录层

命令：
```
find core/src -type d \( -name shelfplaque -o -name inkcrest -o -name readingbell \)
```
输出：
```
core/src/main/java/io/legado/app/core/host/inkcrest
core/src/main/java/io/legado/app/core/host/readingbell
core/src/main/java/io/legado/app/core/host/shelfplaque
core/src/test/java/io/legado/app/core/host/inkcrest
core/src/test/java/io/legado/app/core/host/readingbell
core/src/test/java/io/legado/app/core/host/shelfplaque
```
仅命中本单新建的三个 main 目录 + 三个 test 目录；开工前已实测三 main 目录不存在。

### 3.2 类名层

命令：
```
grep -rnE 'class (ShelfplaqueHost|ShelfplaqueStats|InkcrestHost|InkcrestStats|ReadingbellHost|ReadingbellStats)\b|(data )?class (PlaqueSpec|PlaqueState|CrestSpec|CrestState|BellSpec|BellState)\b|enum class (ShelfplaqueMark|ShelfplaqueStage|InkcrestMark|InkcrestStage|ReadingbellMark|ReadingbellStage)\b' core/src app/src | grep -vE '/(shelfplaque|inkcrest|readingbell)/'
```
输出：空（grep 退出码 1）；无既有同名 Host / Stats / Spec / State / Mark / Stage。

### 3.3 符号层

命令（逐个新公开符号，core/src + app/src，排除本单三包目录）：
```
grep -rnE '\b(PlaqueSpec|PlaqueState|ShelfplaqueEvent|ShelfplaqueMark|ShelfplaqueStage|ShelfplaqueHost|ShelfplaqueStats|CrestSpec|CrestState|InkcrestEvent|InkcrestMark|InkcrestStage|InkcrestHost|InkcrestStats|BellSpec|BellState|ReadingbellEvent|ReadingbellMark|ReadingbellStage|ReadingbellHost|ReadingbellStats)\b' core/src app/src | grep -vE '/(shelfplaque|inkcrest|readingbell)/'
```
输出：空（grep 退出码 1）；全部新符号在本单三包之外无命中。

### 3.4 已入库层（HEAD）

命令：
```
git ls-tree -r --name-only HEAD | grep -E 'shelfplaque|inkcrest|readingbell'
```
输出：空（0 行，grep 退出码 1）；本单 12 个文件在 HEAD 中不存在。

### 3.5 远支层（origin/green）

命令：
```
git ls-tree -r --name-only origin/green | grep -E 'shelfplaque|inkcrest|readingbell'
```
输出：空（0 行，grep 退出码 1）；本单三包路径在 `origin/green` 不存在。

## 4. 四闸末行原文

### 4.1 语法级预检

命令：
```
python3 data_scripts/kotlin-syntax-lint.py <12 个文件>
```
末行原文：
```
KOTLIN-LINT: PASS（12 个文件）
```
过程备注：Host / Test 文件头已加显式同包 import；枚举条目各占一行；`when` 分支为单表达式分发；未 import 不存在的顶层函数；无 `minByOrNull` / `maxByOrNull`；Stats 全部为 data class，未手写 `copy/equals/hashCode/toString`；无 Int×Long、Int/Float 混算（书数折算处显式 `toFloat()`）；命名参数与 data class 字段逐字一致；`data object` 事件在测试中写作 `XxxEvent.Reset` / `XxxEvent.Ring`，不带括号。

### 4.2 core 纯净度（六个目录分包各跑一次）

命令：
```
python3 data_scripts/check-core-purity.py core/src/main/java/io/legado/app/core/host/shelfplaque
python3 data_scripts/check-core-purity.py core/src/main/java/io/legado/app/core/host/inkcrest
python3 data_scripts/check-core-purity.py core/src/main/java/io/legado/app/core/host/readingbell
python3 data_scripts/check-core-purity.py core/src/test/java/io/legado/app/core/host/shelfplaque
python3 data_scripts/check-core-purity.py core/src/test/java/io/legado/app/core/host/inkcrest
python3 data_scripts/check-core-purity.py core/src/test/java/io/legado/app/core/host/readingbell
```
末行原文（main 三包 + test 三包）：
```
✓ core 纯净：3 个 .kt 无平台/androidx 与 ui 反向依赖
✓ core 纯净：1 个 .kt 无平台/androidx 与 ui 反向依赖
✓ core 纯净：3 个 .kt 无平台/androidx 与 ui 反向依赖
✓ core 纯净：1 个 .kt 无平台/androidx 与 ui 反向依赖
✓ core 纯净：3 个 .kt 无平台/androidx 与 ui 反向依赖
✓ core 纯净：1 个 .kt 无平台/androidx 与 ui 反向依赖
```

### 4.3 孤儿入口

默认根口径（基线，对齐既有报告）：
```
python3 data_scripts/check-orphan-entries.py --list
```
末行原文：
```
扫描声明 19 个；无外部引用 0 个：
```
补充复扫（`--roots` 指向本单三个 main 目录、`--globs *.kt`，list 模式只列不拦）：
```
扫描声明 18 个；无外部引用 18 个：
```
备注：孤儿闸语料只扫 `app/src/main`，本层纯 JVM 契约尚未接壳层，测试引用不在其语料内；18 个待接线符号均为新层契约，非死链路，待接线单补 `--roots core/src/main/java/io/legado/app/core/host` 复扫。

### 4.4 行数预算

命令：
```
python3 data_scripts/check-line-budget.py <12 个文件>
```
末行原文：
```
LINE-BUDGET: DONE（12 件，超档 0；只报不拦，档位以派单 R 为准）
```
12 件全部 IN-BAND：Model 有效行 21-30、Host 有效行 119-150、Test 有效行 129-133；物理行均远低于 600 行单文件上限。

## 5. 三节自检

### 5.1 二阶三阶影响

- 直接效果：三包各自产出不可变状态快照（`PlaqueState` / `CrestState` / `BellState`）与事件封闭集合，Host 是纯迁移器；视觉 / 壳层只消费快照、把动作翻译成事件，不能就地改状态。
- 谁将来消费：书架分组视图接包 A（分组铜牌宽与截断提示），章节标题排版接包 B（冠饰曲线段数与宽幅），阅读提醒调度接包 C（敲铃时刻、静音与跨日回绕）；`Stats.snapshot(): Map<String, Int>` 供后续接线观测打点。
- 二阶后果：三包物理隔离、互不 import，单包改坏不会经引用链把另外两包带红；不可变快照让接线侧无需担心并发改状态。三阶后果：`Mark / Stage / Stats` 三件套在三包同构，后续第四个宿主状态机可照此模板，但按既有 siblingFree 口径不预先抽公共基类；三包公开简单名（`PlaqueSpec` / `CrestSpec` / `BellSpec` 等）与仓内其他宿主包无同名冲突（见 §3.2），接线时仍应按全限定名引用。
- 回收面：三包条目 / 冠饰 / 铃次都在 Host 内内存持有，不落盘；后续若要跨会话保留，应另起持久化件，不要在本 Host 内引入 IO。包 A 的 [0,500] 书数、[64,184] 牌宽、8 字截断，包 B 的 [1,4] 层级、20 字宽幅阈值，包 C 的 [5,120] 间隔、1440 分钟回绕，都是 companion 常量，接线侧不应在外部复刻一份数值口径。

### 5.2 反例与边界

1. 空数据：包 A 载入空列表或全空白分组落 Empty，不计 rejected、不留空白态；包 B 未设标题落 Empty，先设层级不落 Ready；包 C 未设间隔落 Empty，`Ring` 计 rejected 不抛异常。
2. 越界与非法入参：包 A 书数双向钳到 [0,500]，牌宽双向钳到 [64,184]；包 B 层级双向钳到 [1,4]，字数 ≤0 拒入；包 C 间隔双向钳到 [5,120]，静音 Ring 拒入。三包输入均为 Int / String / Boolean，无浮点通道，故本批未设 NaN / Infinite 落 Failed 路径；`Stage.Failed` 枚举保留供后续扩展。
3. 重复与一次性：包 A 同名分组保留书数多者，重复 `DataReady` 整体替换既有铭牌序列；包 B 同层级或同字数重复事件幂等，不改状态、不计 success；包 C 同一时刻连续重复 `Ring` 幂等，rings 不变，被 SetInterval / SetMuted / Reset 打断后才允许下一次敲铃。
4. 模式迁移死路：三包 Failed 态不响应任何业务事件（当前无内部触发路径）；`Reset` 只清状态与降级标记，累计统计（eventTotal / rejected 等）保留，跨 Reset 可对账。
5. 能力回落：包 A 截断按 UTF-16 码元取前 8，未计代理对 / 附加符，真实字宽归属排版单复核；包 B 段数由层级线性派生，不承担标题字数到视觉长度的精算；包 C 回绕按 1440 分钟取模，跨日只保留分钟偏移，不携带日期与时区，接线侧不要把 `nextAtMin` 当绝对时刻。

### 5.3 认知成本

- 本单延续既有 HostState/HostAction 口径，每包再加 `Mark`（事件处置标记）、`Stage`（宿主显式状态）、`Stats`（只读累计）三件套；三包枚举各自独立声明，前缀区分。
- 命名澄清：`Stats` 各包只取自己的统计子集——包 A 无 wide / wrapped / remapped / idempotent 键位，包 B 无 dropped / truncated / deduped / wrapped / remapped 键位，包 C 无 dropped / truncated / deduped / wide 键位；缺省键位恒为 0 不是漏实现，接线读 Stats 时勿误读为「应有非零值」。
- 概念数量可控：每包一个 Host 迁移器、一份 Model 数据契约、一份 Stats，上手只需理解「事件进、快照出」一条主线。各包 `degraded` 是一次性置位的降级标记，复位只走 Reset 或重建 Host，不在常规事件里清零。
- 保留位说明：三包 `Stage.Failed` 当前内部触发路径有限（输入通道无浮点 / 无外部非法类型），枚举保留供后续扩展；验收勿把「Failed 不可达」误读为缺迁移分支。

## 6. 未验证项

- 编译：未验证，待云端 CI（green-next）。本地未跑 `gradlew` / `gradle` / `javac` / `kotlinc`，未污染工作区与缓存。
- 单测运行：40 条 `@Test` 未在本地执行通过，待云端 CI 跑全量单测后确认；本报告不采信自评，验收代理将独立重算每条判据。
- 壳层接线：三包公开状态机暂无生产调用方，待后续接线单。
- 未执行任何 git 写操作：未 add / commit / push / restore。

## 7. 交接

- 待壳层接线：`ShelfplaqueHost` / `InkcrestHost` / `ReadingbellHost` 及各自 State/Stats 公开符号暂无外部引用，建议接线单点名为书架分组铜牌域、章节冠饰排版域、阅读提醒铃域；接线单应给 `check-orphan-entries.py` 补 `--roots core/src/main/java/io/legado/app/core/host` 复扫，避免重蹈「写完没人调」三绿事故。
- 观察项（非本单缺陷）：`check-orphan-entries.py` 默认根不含 `core/host` 新子目录，新层写码期间孤儿闸对本层天然失明，建议主控在闸配置里补 host 根目录。
- 跨模块问题记录：包 A 的分组名与书数由壳层书架数据注入，Host 不自取书架；包 B 的层级 / 字数口径、包 C 的间隔 / 静音口径都是本包内收口，壳层不要再另立一套钳制或回绕算法。
- 同名提示：本批 `PlaqueSpec` / `CrestSpec` / `BellSpec` 简单名与仓内其他包无冲突（§3.2 已核），后续若新增同名类型，接线单按全限定名区分。

## 8. 回执

域: core/host/{shelfplaque,inkcrest,readingbell}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W435 | 新建 12 | 测试 40 条 | 判废 0 | 对照组 0
