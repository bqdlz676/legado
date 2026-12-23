# 写码-W431-批单-pagestack-inkvein-titleplate-20261205

## 1. 范围

`core/src/main/java/io/legado/app/core/host/` 下新建三包纯 JVM 状态机：`pagestack`（页堆）、`inkvein`（墨脉）、`titleplate`（卷首题牌）；每包 Model / Host / Stats 三件生产件 + 一件 Test，共 12 个文件。

- 依赖面：仅 Kotlin 标准库 + kotlin.math 未直接用到 + org.junit；未 import android / androidx / java.io / java.nio，未取系统时钟，三包互不 import，也未 import core/host 其他子包。
- 避让：未触碰 core/host 其他子目录、core/text/layout、core/bubble、core/chronicle、.gitignore、app/src/main/assets、core/render/ForceLayout.kt、既有 docs。
- 未本地编译（未跑 gradlew / gradle / javac / kotlinc），未做任何 git 写操作（未 add / commit / push / restore）。

### 1.1 件清单与物理行数

生产件：

1. `pagestack/PagestackModel.kt`（73 行）：`StackPage(slot, title)`、`PagestackState(pages, depth)`、`PagestackEvent`（DataReady / Push / Pop / Reset）、`PagestackMark`、`PagestackStage`。
2. `pagestack/PagestackHost.kt`（240 行）：`dispatch(event): PagestackState`；可读字段 `state / stage / reason / lastMark / stats`。
3. `pagestack/PagestackStats.kt`（38 行）：事件总数、拒数、overwrite / filled / evicted / clamped、成功数；`snapshot(): Map<String, Int>`；`companion object { val Empty }`。
4. `inkvein/InkveinModel.kt`（69 行）：`Vein(branch, length, seed)`、`InkveinState(veins, seed)`、`InkveinEvent`（SetSeed / SetDensity / Reset）、`InkveinMark`、`InkveinStage`。
5. `inkvein/InkveinHost.kt`（217 行）：`dispatch(event): InkveinState`；可读字段同上。
6. `inkvein/InkveinStats.kt`（35 行）：事件总数、拒数、wrapped / invalid / clamped、成功数；快照 + Empty。
7. `titleplate/TitleplateModel.kt`（69 行）：`PlateSpec(title, charSpacing)`、`PlateState(spec, columns, overflow)`、`TitleplateEvent`（SetTitle / SetSpacing / Reset）、`TitleplateMark`、`TitleplateStage`。
8. `titleplate/TitleplateHost.kt`（196 行）：`dispatch(event): PlateState`；可读字段同上。
9. `titleplate/TitleplateStats.kt`（35 行）：事件总数、拒数、clamped / overflow / kept、成功数；快照 + Empty。

测试件：

10. `pagestack/PagestackHostTest.kt`（151 行，13 条 `@Test`）。
11. `inkvein/InkveinHostTest.kt`（138 行，13 条 `@Test`）。
12. `titleplate/TitleplateHostTest.kt`（141 行，13 条 `@Test`）。

物理行合计 1402；测试合计 39 条 `@Test`；无 `@Ignore`，无占位断言。

## 2. 契约（判据编号 ↔ 文件:行）

### 2.1 包 A pagestack

- 判据①（同 slot 重复保留后到者，计 overwrite）：`PagestackHost.kt:93-96`（`bySlot.containsKey` 命中即 `overwrite += 1`，后到条目覆盖先到）；计数 `PagestackHost.kt:112-115`。
- 判据②（title 空白兜底「未命名页」，计 filled）：DataReady 路径 `PagestackHost.kt:86-90`、计数 `116-119`；Push 路径 `144-145`、计数 `163-166`。
- 判据③（栈上限 6 页，最老被挤出，计 evicted）：DataReady `PagestackHost.kt:101-105`、计数 `120-123`；Push `152-156`、计数 `167-170`；常量 `MAX_PAGES = 6` 见 `31`。
- 判据④（depth 钳到 [0,6]，越界计 clamped）：DataReady `108-111`；Push `159-161`；Pop `198-200`；常量 `DEPTH_MIN/DEPTH_MAX` 见 `34-38`。
- 判据⑤（Pop 空栈被拒，计 rejected）：`PagestackHost.kt:188-190`；统一拒入 `230-233`。
- 判据⑥（Ready / Degraded(有 overwrite/filled/evicted) / Empty(无页) / Failed）：`refreshStage` `219-224`；降级置位 `64`。

### 2.2 包 B inkvein

- 判据①（seed<0 取绝对值计 wrapped；seed=0 按 1 处理计 invalid）：`InkveinHost.kt:105-115`（`when` 三分支）；计数 `119-126`；回落常量 `SEED_UNSET/SEED_FALLBACK` 见 `48-51`。
- 判据②（density 钳到 [1,12]，越界计 clamped）：`InkveinHost.kt:142-144`；常量 `DENSITY_MIN/MAX` 见 `31-35`。
- 判据③（branch 从 0 递增、恒小于 density）：`InkveinHost.kt:162-170`（`for (branch in 0 until density)`，`Vein(branch = branch, ...)`）。
- 判据④（length 钳到 [0.1,1]，越界计 clamped）：`InkveinHost.kt:164-169`；常量 `LENGTH_MIN/MAX` 见 `38-41`。
- 判据⑤（同 seed + density 重复生成幂等）：`InkveinHost.kt:179-182`（`rawLength` 仅由 seed/branch 经确定性整数哈希派生，无时钟、无随机源）。
- 判据⑥（Ready / Degraded(有 wrapped/invalid/clamped) / Empty(未设种子) / Failed）：`refreshStage` `196-202`。

### 2.3 包 C titleplate

- 判据①（title 空白题牌不可用，计 rejected）：`TitleplateHost.kt:100-101`；统一拒入 `178-181`。
- 判据②（charSpacing 钳到 [0,8] dp，越界计 clamped）：`TitleplateHost.kt:130-135`；常量 `SPACING_MIN/MAX` 见 `31-35`。
- 判据③（columns = ceil(title.length / 8)，恒在 [1,8]）：`TitleplateHost.kt:146-147`；常量 `CHARS_PER_COLUMN/COLUMNS_MIN/MAX` 见 `38-45`。
- 判据④（columns > 4 时 overflow=true，计 overflow）：`TitleplateHost.kt:148-151`；阈值 `OVERFLOW_COLUMNS = 4` 见 `48`。
- 判据⑤（SetTitle 后 charSpacing 保留，计 kept）：`TitleplateHost.kt:104`（`kept = title.isNotEmpty()`）、`107-109`（`keptCount + 1`）；字距在换题路径不被改写。
- 判据⑥（Ready / Degraded(有 clamped/overflow) / Empty(无题) / Failed）：`refreshStage` `167-173`；非有限字距落 Failed `125-128`。

## 3. 查重记录（五层）

### 3.1 目录层

命令：
```
find core/src -type d \( -name pagestack -o -name inkvein -o -name titleplate \)
```
输出：
```
core/src/main/java/io/legado/app/core/host/inkvein
core/src/main/java/io/legado/app/core/host/pagestack
core/src/main/java/io/legado/app/core/host/titleplate
core/src/test/java/io/legado/app/core/host/inkvein
core/src/test/java/io/legado/app/core/host/pagestack
core/src/test/java/io/legado/app/core/host/titleplate
```
仅命中本单新建的三个 main 目录 + 三个 test 目录；开工前已实测三 main 目录不存在。

### 3.2 类名层

命令：
```
grep -rnE 'class (PagestackHost|PagestackStats|InkveinHost|InkveinStats|TitleplateHost|TitleplateStats)\b|(data )?class (StackPage|PagestackState|Vein|InkveinState|PlateSpec|PlateState)\b|enum class (PagestackMark|PagestackStage|InkveinMark|InkveinStage|TitleplateMark|TitleplateStage)\b' core/src app/src | grep -vE '/(pagestack|inkvein|titleplate)/'
```
输出：仅两处既有同名简单类型，FQN 不同、本单未 import：
- `core/src/main/java/io/legado/app/core/compute/PlateTextFlowArbiter.kt:578`：`data class PlateSpec`，包 `...core.compute`；本单 `PlateSpec` 在 `...core.host.titleplate`。
- `core/src/main/java/io/legado/app/core/host/fontsizeplate/FontSizePlateModel.kt:25`：`data class PlateState`，包 `...core.host.fontsizeplate`；本单 `PlateState` 在 `...core.host.titleplate`。

无既有同名 Host / Stats / Mark / Stage，无 main/test 同名冲突。

### 3.3 符号层

命令（逐个新公开符号，core/src + app/src，排除本单三包目录）：
```
grep -rnE '\b(StackPage|PagestackState|PagestackEvent|PagestackMark|PagestackStage|PagestackHost|PagestackStats|Vein|InkveinState|InkveinEvent|InkveinMark|InkveinStage|InkveinHost|InkveinStats|PlateSpec|PlateState|TitleplateEvent|TitleplateMark|TitleplateStage|TitleplateHost|TitleplateStats)\b' core/src app/src | grep -vE '/(pagestack|inkvein|titleplate)/'
```
输出：`Pagestack*` / `Inkvein*` / `Titleplate*` 全仓无外部代码命中；`PlateSpec` / `PlateState` 命中即 §3.2 两处既有不同包类型；`Vein` 仅命中 `app/src/main/assets/dict/en_dict.tsv` 英文词条文本（Deep Vein / Saphenous Vein）与二进制 `en_dict.bin`，非 Kotlin 符号，未触碰。

### 3.4 已入库层（HEAD）

命令：
```
git ls-tree -r --name-only HEAD | grep -E 'pagestack|inkvein|titleplate'
```
输出：空（0 行，grep 退出码 1）；本单 12 个文件在 HEAD 中不存在。

### 3.5 远支层（origin/green）

命令：
```
git ls-tree -r --name-only origin/green | grep -E 'pagestack|inkvein|titleplate'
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
过程备注：Host / Test 文件头已加显式同包 import；枚举条目各占一行；`when` 多语句分支全部用 `{ }` 包裹；未 import 不存在的顶层函数；有限值判定用 `!x.isNaN() && !x.isInfinite()` 的反向写法；无 `minByOrNull` / `maxByOrNull`；Stats 全部为 data class，未手写 `copy/equals/hashCode/toString`。

### 4.2 core 纯净度（六个目录分包各跑一次）

命令：
```
python3 data_scripts/check-core-purity.py core/src/main/java/io/legado/app/core/host/pagestack
python3 data_scripts/check-core-purity.py core/src/main/java/io/legado/app/core/host/inkvein
python3 data_scripts/check-core-purity.py core/src/main/java/io/legado/app/core/host/titleplate
python3 data_scripts/check-core-purity.py core/src/test/java/io/legado/app/core/host/pagestack
python3 data_scripts/check-core-purity.py core/src/test/java/io/legado/app/core/host/inkvein
python3 data_scripts/check-core-purity.py core/src/test/java/io/legado/app/core/host/titleplate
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
12 件全部 IN-BAND：Model 有效行 21-29、Host 有效行 134-182、Test 有效行 119-132；物理行均远低于 600 行单文件上限。

## 5. 三节自检

### 5.1 二阶三阶影响

- 直接效果：三包各自产出不可变状态快照（`PagestackState` / `InkveinState` / `PlateState`）与事件封闭集合，Host 是纯迁移器；视觉 / 壳层只消费快照、把动作翻译成事件，不能就地改状态。
- 谁将来消费：多标签阅读视图接包 A（栈位透视与遮挡层级），纸张纹理渲染接包 B（墨脉走向供线条采样），卷首题签排版接包 C（竖排分列与溢出提示）；`Stats.snapshot(): Map<String, Int>` 供后续接线观测打点。
- 二阶后果：三包物理隔离、互不 import，单包改坏不会经引用链把另外两包带红；不可变快照让接线侧无需担心并发改状态。三阶后果：`Mark / Stage / Stats` 三件套在三包同构，后续第四个宿主状态机可照此模板，但按既有 siblingFree 口径不预先抽公共基类；`PlateSpec` / `PlateState` 与 `core.compute.PlateTextFlowArbiter`、`core.host.fontsizeplate` 既有简单同名类型需在接线单按全限定名区分。
- 回收面：三包条目 / 脉线 / 题签都在 Host 内内存持有，不落盘；后续若要跨会话保留，应另起持久化件，不要在本 Host 内引入 IO。包 A 的 6 页上限、包 B 的 [1,12] 密度与 [0.1,1] 脉长、包 C 的 [0,8] 字距与 4 列溢出阈值都是 companion 常量，接线侧不应在外部复刻一份数值口径。

### 5.2 反例与边界

1. 空数据：包 A 未载入页落 Empty，空栈 `Pop` 计 rejected 不抛；包 B 未设种子落 Empty，先设密度不生成脉线；包 C 无题落 Empty，空白 `SetTitle` 计 rejected 不改写既有标题。全程不抛异常、不留空白态。
2. 越界与非法入参：包 A 纵深双向越界钳到 [0,6]；包 B 负种子取绝对值、零种子回落 1、密度越界钳到 [1,12]、脉长越界钳到 [0.1,1]；包 C 字距越界钳到 [0,8]，非有限浮点（NaN / Infinite）直接落 Failed，不钳成默认值掩盖输入错误。
3. 重复与一次性：包 A 同 slot 后到覆盖先到，重复 `DataReady` 整体替换栈；包 B 同 seed + density 重复生成结果逐脉相等（幂等），换种子或换密度才重算；包 C 换题保留原字距，重复 `SetTitle` 只保留一次 kept 计数。
4. 模式迁移死路：包 A Failed 态不响应 Push / Pop；包 B Failed 态不响应 SetSeed / SetDensity；包 C Failed 态不响应 SetTitle / SetSpacing。`Reset` 只清状态与降级标记，累计统计保留。
5. 能力回落：包 A 超 6 页按 FIFO 挤出最老页，接线侧不应期待被挤出页可恢复；包 B 脉长由整数哈希确定性派生，同输入同输出，但不保证均匀分布，接线侧不要把脉长当加密随机数；包 C 分列按字符长度估算，未计入代理对 / 附加符 / 竖排折行，真实字宽归属排版单复核。

### 5.3 认知成本

- 本单延续既有 HostState/HostAction 口径，每包再加 `Mark`（事件处置标记）、`Stage`（宿主显式状态）、`Stats`（只读累计）三件套；三包枚举各自独立声明，前缀区分。
- 命名澄清：`Stats` 各包只取自己的统计子集——包 A 无 wrapped / invalid / overflow / kept 键位，包 B 无 overwrite / filled / evicted / kept 键位，包 C 无 overwrite / filled / evicted / wrapped / invalid 键位；缺省键位恒为 0 不是漏实现，接线读 Stats 时勿误读为「应有非零值」。
- 概念数量可控：每包一个 Host 迁移器、一份 Model 数据契约、一份 Stats，上手只需理解「事件进、快照出」一条主线。各包 `degraded` 是一次性置位的降级标记，复位只走 Reset 或重建 Host，不在常规事件里清零。
- 保留位说明：包 A / 包 B 的 `Stage.Failed` 当前内部触发路径有限（包 C 有非有限字距触发路径），枚举保留供后续扩展；验收勿把「Failed 不可达」误读为缺迁移分支。

## 6. 未验证项

- 编译：未验证，待云端 CI（green-next）。本地未跑 `gradlew` / `gradle` / `javac` / `kotlinc`，未污染工作区与缓存。
- 单测运行：39 条 `@Test` 未在本地执行通过，待云端 CI 跑全量单测后确认；本报告不采信自评，验收代理将独立重算每条判据。
- 壳层接线：三包公开状态机暂无生产调用方，待后续接线单。
- 未执行任何 git 写操作：未 add / commit / push / restore。

## 7. 交接

- 待壳层接线：`PagestackHost` / `InkveinHost` / `TitleplateHost` 及各自 State/Stats 公开符号暂无外部引用，建议接线单点名为多标签栈透视域、纸张墨脉纹理域、卷首题签排版域；接线单应给 `check-orphan-entries.py` 补 `--roots core/src/main/java/io/legado/app/core/host` 复扫，避免重蹈「写完没人调」三绿事故。
- 同名类型口径：`core.compute.PlateTextFlowArbiter.PlateSpec`、`core.host.fontsizeplate.PlateState` 与本单简单名相近，后续若口径需要合并，应按全限定名核对，本单未改既有件。
- 观察项（非本单缺陷）：`check-orphan-entries.py` 默认根不含 `core/host` 新子目录，新层写码期间孤儿闸对本层天然失明，建议主控在闸配置里补 host 根目录。
- 跨模块问题记录：包 A 的页序由壳层打开行为注入，Host 不自取阅读位置；包 B 的脉线长度口径（确定性整数哈希）与包 C 的分列口径（ceil(len/8)）都是本包内收口，壳层不要再另立一套排序或分列算法。

## 8. 回执

域: core/host/{pagestack,inkvein,titleplate}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W431 | 新建 12 | 测试 39 条 | 判废 0 | 对照组 0
