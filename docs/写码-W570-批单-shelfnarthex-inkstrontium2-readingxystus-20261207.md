# 写码 W570 · 批单三包（前廊 / 锶黄 / 林荫廊）20261207

## 1 范围

- 仓库根 `legado/`，分支 `wip/q549-q553-20261129`；本单只写纯 JVM 状态机 + 单测，不接壳层 / UI / 数据源。
- 三包互不 import，仅用 kotlin 标准库 + org.junit；禁 android/androidx/java.io/java.nio/系统时钟（已限定 12 文件 grep 0 命中）。
- 新建 12 件：每包 Model / Host / Stats 三件 main + 一件 test；测试合计 45 条（A 14 / B 17 / C 14），无 `@Ignore`、无占位断言。
- 本地禁编译、禁 git 写命令；未跑全仓 lint / orphan 闸。

## 2 契约（判据 ↔ 文件:行）

### 包 A · shelfnarthex（前廊 narthex）
- 判据① doors 钳 [1,6]：Model `ShelfnarthexModel.kt:14`；Host 钳制 `ShelfnarthexHost.kt:113-114`，常量 `:26/:29`。
- 判据② porchMm 钳 [600,3000]：Host `ShelfnarthexHost.kt:139-140`，常量 `:32/:35`。
- 判据③ throughput=门数/6×0.5+廊宽/3000×0.5，min(1) 后钳 [0,1]：`ShelfnarthexHost.kt:173-181`，权重 `:41/:44`。
- 判据④ porchMm<900 判 congested（900 不判）：`ShelfnarthexHost.kt:184`，阈值 `:38`。
- 判据⑤ 同值幂等：doors `:107-110`，porch `:133-136`。
- 判据⑥ 四态 Ready/Degraded/Empty/Failed；Empty=未设门数；porch 先于 doors 判 rejected（`!doorsSet` 挡回 `:130`）：`refreshStage` `:186-193`。
- 断言基准：6/3000→1 `ShelfnarthexHostTest.kt:39`；1/600→0.1833±1e-3 `:48`；3/1800→0.55 `:56`；800 拥挤 / 900 不拥挤。

### 包 B · inkstrontium2（锶黄，类型名一律带 2）
- 判据① yellowParts 钳 [0,12]：Model `Inkstrontium2Model.kt:16`；Host `Inkstrontium2Host.kt:110-111`，常量 `:26/:29`。
- 判据② varnishRatio 钳 [0,1]，非有限浮点落 Failed：Host `:141-142`，NaN/Inf 校验 `:127-130`，常量 `:32/:35`。
- 判据③ brightness=锶黄份/12×0.7+清漆比×0.3，min(1) 后钳 [0,1]：`:175-182`，权重 `:41/:44`。
- 判据④ varnish<0.12f 判 chalking（0.12 不判）：`:186`，阈值 `:38`。
- 判据⑤ 同值幂等：yellow / varnish 两路径；判据⑥ Empty=未设锶黄份；varnish 先于 yellow 判 rejected（`!yellowSet` `:132`）。
- 断言基准：12/0→0.7 `Inkstrontium2HostTest.kt:39`；0/1→0.3 `:47`；6/0.5→0.5±1e-4 `:55`；0.1 粉化 / 0.12 不粉化；NaN、Inf 各一条 Failed 专测。

### 包 C · readingxystus（林荫廊 xystus）
- 判据① lengthMm 钳 [800,6000]：Model `ReadingxystusModel.kt:14`；Host `ReadingxystusHost.kt:113-114`，常量 `:26/:29`。
- 判据② trees 钳 [0,20]：Host `:139-140`，常量 `:32/:35`。
- 判据③ calm=廊长/6000×0.45+树数/20×0.55，min(1) 后钳 [0,1]：`:173-181`，权重 `:41/:44`。
- 判据④ trees<3 判 bare（3 不判）：`:184`，阈值 `:38`。
- 判据⑤ 同值幂等；判据⑥ Empty=未设廊长；trees 先于 length 判 rejected（`!lengthSet` `:130`）。
- 断言基准：6000/20→1 `ReadingxystusHostTest.kt:39`；800/0→0.06±1e-4 `:47`；3000/10→0.5 `:55`；trees2 光秃 / 3 不光秃。

## 3 查重五层

- L1 目录名：`find core/src -type d \( -iname '*shelfnarthex*' -o -iname '*inkstrontium*' -o -iname '*readingxystus*' \)` → 仅命中本单 main/test 六个新目录，无其他同名目录。
- L2 Host 类声明：`git grep -nE 'class (ShelfnarthexHost|Inkstrontium2Host|ReadingxystusHost)' -- core/src app/src` → rc=1，0 命中。
- L3 公开符号：组合 `git grep -nE 'ShelfnarthexHost|Inkstrontium2Host|ReadingxystusHost|NarthexSpec|Inkstrontium2Spec|XystusSpec|NarthexEvent|Inkstrontium2Event|XystusEvent|ShelfnarthexStats|Inkstrontium2Stats|ReadingxystusStats' -- core/src app/src` → 仅命中既有 `readingnarthex` 包内 `NarthexSpec`（异包同名，见新发现问题）；三个 Host / Stats / Event 符号 0 命中。
- L4 HEAD 树：`git ls-tree -r --name-only HEAD | grep -iE 'shelfnarthex|inkstrontium|readingxystus'` → rc=1，0 命中。
- L5 origin/green 远端树：按提速令不扫远端分支，未跑。

## 4 四闸末行

- 闸 1 `kotlin-syntax-lint.py`：未跑完；`timeout 60` 后 rc=124（脚本在本机并发下未退出，按提速令不建全仓索引），无末行，括号配平待云端 CI 兜底。
- 闸 2 `check-core-purity.py <包 main 目录>`：三包各跑一次，rc=0，末行原文均为 `✓ core 纯净：3 个 .kt 无平台/androidx 与 ui 反向依赖`。
- 闸 3 `check-orphan-entries.py`：按提速令删除环节，未跑。
- 闸 4 `check-line-budget.py <12 文件>`：rc=0，末行 `LINE-BUDGET: DONE（12 件，超档 0；只报不拦，档位以派单 R 为准）`。

## 5 二阶三阶影响 + 反例边界 + 认知成本

### 反例边界（≥3，逐条兜底）
1. 空态先到副参数事件：porch/varnish/trees 在主参数未设时抵达 → REJECTED 计 rejected，不写状态、不派生数值；兜住主参数缺失时派生量被半成品输入污染的二阶风险。
2. 越界钳回而非拒收： doors=0→1、doors=12→6 之类；钳制只在成功路径记一次 clamped，幂等路径不重复计，避免钳制计数随重复下发膨胀（三阶：观测层把计数误读成压力指标）。
3. 阈值严格不等号：congested <900、chalking <0.12、bare <3，等于阈值均不触发；边界值各有专测守住「等于不触发」。
4. B 非有限浮点：NaN、±Inf 落 Failed 计 invalid；Failed 后后续事件一律 REJECTED，状态不被半非法输入改写。
5. Reset 清状态不清累计统计：二次进入 Empty，eventTotal/clampedCount 残留可供观测层对账。

### 二阶三阶影响
- Host 状态字段全 `private set`，接线侧只能发事件取快照；若未来接线方绕开发事件直写状态，封装即破——后续接线评审需守住这条。
- 三包同构但键集合不对称：B 多 `invalidCount`（7 键），A/C 为 6 键；观测打点须按包取子集，不能假设六键全等。
- Stats 为 data class，`copy` 逐字段复制；未来加键必须同步 `snapshot()` 键表与 `Empty` 基线，漏键会造成快照与字段漂移。
- 阈值常量集中在各 Host companion，改阈值只改一处；三包之间不联动，A/C 无 Float 分支属刻意设计。

### 认知成本
- 三包结构同构（Spec/State/Event/Mark/Stage/Host/Stats），接手者读懂一套模板即可迁移；前缀分层：Host 用包前缀（ShelfnarthexHost），数据模型用语义前缀（NarthexSpec），KDoc 已注明。
- 不对称点需点明：B 有独立 NaN/Inf 分支与 invalidCount；A/C 的 INVALID 枚举不可达，仅为枚举收口保留，避免误读为存在非法输入路径。

## 6 未验证项

- 编译 + 单测未跑：本地禁编译、禁跑 CI 主脚本；待 green-next 云端 CI 出绿。
- 断言基准值按派单公式手算复核（1/600≈0.1833、800/0=0.06、3000/10=0.5 等），未由执行期断言确认。
- 语法配平未由 lint 脚本复核（闸 1 超时未跑）。

## 7 交接

- 本单产出纯状态机：接线方按 `dispatch(event)` 消费 `state` 快照；Stats 经 `snapshot(): Map<String,Int>` 打点。
- 未触碰白名单外文件；无 git 写操作；备份在 `/home/user/host-backup/{shelfnarthex,inkstrontium2,readingxystus}/{main,test}/`，报告同份备份于 `/home/user/host-backup/`。

## 8 新发现问题

- `- 观察待接线确认：既有 `readingnarthex` 包内已有同名 `NarthexSpec`（字段 columnCount/portalWidthMm）；本包 `shelfnarthex` 的 `NarthexSpec` 异包同名，Kotlin 编译不冲突，但跨包引用时需消歧。`
- `- 待云端兜底：`kotlin-syntax-lint.py` 本机 60s 超时未退出（rc=124），括号配平未由脚本复核。`
- `- 保留待删评估：A/C 入参全 Int，Failed/INVALID 路径不可达；Host 保留 `fail()` 私有方法仅为与同族体例对称，当前无调用点。`
- `- 待接线对齐：B 的 Stats 为 7 键（多 invalidCount），A/C 为 6 键；观测打点若按统一六键假设将取不到 invalidCount。`

域: core/host/{shelfnarthex,inkstrontium2,readingxystus}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W570 | 新建 12 | 测试 45 条 | 判废 0 | 对照组 0
