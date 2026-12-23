# 写码 W573 · 批单三包（束带 / 天青 / 晒台）20261207

## 1 范围

- 仓库根 `legado/`，分支 `wip/q549-q553-20261129`；本单只写纯 JVM 状态机 + 单测，不接壳层 / UI / 数据源。
- 三包互不 import，仅用 kotlin 标准库 + org.junit；禁 android/androidx/java.io/java.nio/系统时钟（12 文件 import 行 0 命中）。
- 新建 12 件：每包 Model / Host / Stats 三件 main + 一件 test；测试合计 41 条（A 13 / B 16 / C 12），无 `@Ignore`、无占位断言。
- 本地禁编译、禁 git 写命令；未跑全仓 lint 主脚本 / orphan 闸；四闸按目录级口径自写脚本只扫本单 12/3 目录，全仓口径留 CI。

## 2 契约（判据 ↔ 文件:行）

### 包 A · shelfvitta（束带 vitta）
- 判据① bandMm 钳 [20,200]：Model `ShelfvittaModel.kt:14`；Host 钳制 `ShelfvittaHost.kt:107-108`，常量 `:26/:29`。
- 判据② ties 钳 [1,8]：Host `ShelfvittaHost.kt:142-143`，常量 `:32/:35`。
- 判据③ binding=带宽/200×0.45+系结数/8×0.55，min(1) 后钳 [0,1]：`ShelfvittaHost.kt:168-174`，权重 `:41/:44`。
- 判据④ bandMm<40 判 fraying（40 不判）：`ShelfvittaHost.kt:176`，阈值 `:38`。
- 判据⑤ 同 band/ties 重复下发幂等：band `:105-109`，ties `:137-141`。
- 判据⑥ 四态 Ready/Degraded/Empty/Failed；Empty=未设带宽；ties 先于 band 判 rejected（`!bandSet` 挡回 `:133`）：`refreshStage` `:178-186`。
- 断言基准（复算）：200/8→1.0 `ShelfvittaHostTest.kt:31`；20/1→0.1138±1e-3 `:40`；100/4→0.5 `:48`；band30 散 / 40 不散。

### 包 B · inkcerulean（天青 cerulean）
- 判据① cobaltParts 钳 [0,12]：Model `InkceruleanModel.kt:16`；Host 钳制 `InkceruleanHost.kt:107-108`，常量 `:26/:29`。
- 判据② waxRatio 钳 [0,1]，非有限浮点落 Failed 计 invalid：Host `:137-138`，NaN/Inf 校验 `:127-130`，常量 `:32/:35`。
- 判据③ sky=钴蓝份/12×0.7+(1−蜡比)×0.3，min(1) 后钳 [0,1]：`InkceruleanHost.kt:172-178`，权重 `:41/:44`。
- 判据④ wax>0.75f 判 flat（0.75 不判）：`InkceruleanHost.kt:180`，阈值 `:38`。
- 判据⑤ 同 cobalt/wax 重复下发幂等；判据⑥ Empty=未设钴蓝份；wax 先于 cobalt 判 rejected（`!cobaltSet` `:124`）。
- 断言基准（复算）：12/0→1.0 `InkceruleanHostTest.kt:31`；0/1→0.0 `:40`；6/0.5→0.5 `:48`；wax0.8 闷 / 0.75 不闷；NaN、±Inf 各一条 Failed 专测。

### 包 C · readingsolarium（晒台 solarium）
- 判据① terraceMm 钳 [1200,6000]：Model `ReadingsolariumModel.kt:14`；Host 钳制 `ReadingsolariumHost.kt:107-108`，常量 `:26/:29`。
- 判据② awnings 钳 [0,8]：Host `ReadingsolariumHost.kt:138-139`，常量 `:32/:35`。
- 判据③ glare=晒台宽/6000×0.6+(8−遮篷数)/8×0.4，min(1) 后钳 [0,1]：`ReadingsolariumHost.kt:169-175`，权重 `:41/:44`。
- 判据④ glare>0.8f 判 harsh：`ReadingsolariumHost.kt:177`，阈值 `:38`。
- 判据⑤ 同 terrace/awnings 重复下发幂等；判据⑥ Empty=未设晒台宽；awnings 先于 terrace 判 rejected（`!terraceSet` `:129`）。
- 断言基准（复算）：6000/0→1.0 `ReadingsolariumHostTest.kt:31`；1200/8→0.12±1e-3 `:43`；3600/4→0.56 `:52`；awning0/terrace6000→1.0 刺眼；awnings8/terrace1200→0.12 不刺眼。

## 3 查重五层

- L1 目录名：`find core/src app/src -type d \( -iname '*shelfvitta*' -o -iname '*inkcerulean*' -o -iname '*readingsolarium*' \)` → 仅命中本单 main/test 六个新目录，无其他同名目录。
- L2 Host 类声明：`git grep -nE 'class (ShelfvittaHost|InkceruleanHost|ReadingsolariumHost)' -- core/src app/src` → rc=1，0 命中。
- L3 公开符号：组合 `git grep -nE 'ShelfvittaHost|InkceruleanHost|ReadingsolariumHost|VittaSpec|CeruleanSpec|SolariumSpec|VittaEvent|InkceruleanEvent|ReadingsolariumEvent|ShelfvittaStats|InkceruleanStats|ReadingsolariumStats' -- core/src app/src` → rc=1，0 命中（本单新文件未入索引，远端 / 既有代码无同名符号）。
- L4 HEAD 树：`git ls-tree -r --name-only HEAD | grep -iE 'shelfvitta|inkcerulean|readingsolarium'` → rc=1，0 命中。
- L5 origin/green 远端树：按提速令不扫远端分支，未跑。

## 4 四闸末行（目录级口径，全仓口径留 CI）

- 闸 1 `kotlin-syntax-lint.py`（12 文件）：`timeout 90` 后 rc=124，脚本在本机并发下未退出，无末行；括号配平另由自写 `/tmp/w573_balance.py` 兜底，末行 `BALANCE: DONE bad= 0`，语法配平仍待云端 CI 复核。
- 闸 2 `check-core-purity.py <包 main 目录>`：三包各跑一次，rc=0，末行原文均为 `✓ core 纯净：3 个 .kt 无平台/androidx 与 ui 反向依赖`。
- 闸 3 `check-orphan-entries.py`：按提速令删除环节，未跑。
- 闸 4 `check-line-budget.py <12 文件>`：rc=0，末行 `LINE-BUDGET: DONE（12 件，超档 0；只报不拦，档位以派单 R 为准）`。

## 5 二阶三阶影响 + 反例边界 + 认知成本

### 反例边界（≥3，逐条兜底）
1. 空态先到副参数事件：ties/wax/awnings 在主参数（band/cobalt/terrace）未设时抵达 → REJECTED 计 rejected，不写状态、不派生数值；兜住主参数缺失时派生量被半成品输入污染的二阶风险。
2. 越界钳回而非拒收：band=10→20、band=260→200 之类；钳制只在成功路径记一次 clamped，幂等路径不重复计，避免钳制计数随重复下发膨胀（三阶：观测层把计数误读成压力指标）。
3. 阈值严格不等号：fraying <40、flat >0.75、harsh >0.8，等于阈值均不触发；边界值（40、0.75）各有专测守住「等于不触发」。
4. B 非有限浮点：NaN、±Inf 落 Failed 计 invalid；Failed 后后续事件一律 REJECTED，状态不被半非法输入改写；A/C 入参全 Int，无此分支。
5. Reset 清状态不清累计统计：二次进入 Empty，eventTotal/clampedCount 残留可供观测层对账；降级标志 degraded 一并复位。

### 二阶三阶影响
- Host 状态字段全 `private set`，接线侧只能发事件取快照；若未来接线方绕开发事件直写状态，封装即破——后续接线评审需守住这条。
- 三包同构但键集合不对称：B 为 7 键（多 invalidCount），A/C 为 6 键；观测打点须按包取子集，不能假设六键全等。
- Stats 为 data class，`copy` 逐字段复制；未来加键必须同步 `snapshot()` 键表与 `Empty` 基线，漏键会造成快照与字段漂移。
- 阈值 / 权重常量集中在各 Host companion，改阈值只改一处；三包之间不联动，A/C 无 Float 分支属刻意设计。
- C 的 harsh 由两字段合成，派生判定收口在 `applyDerived()`；若后续把刺眼阈值搬到 setter 内联，需保持两条 setter 同一口径，避免单边漏计。

### 认知成本
- 三包结构同构（Spec/State/Event/Mark/Stage/Host/Stats），接手者读懂一套模板即可迁移；前缀分层：Host/Stats/Mark/Stage 用包前缀（ShelfvittaHost），数据模型用语义前缀（VittaSpec），KDoc 已注明。
- 不对称点需点明：B 有独立 NaN/Inf 分支与 invalidCount；A/C 的 INVALID 枚举不可达，仅为枚举收口保留，避免误读为存在非法输入路径。

## 6 未验证项

- 编译 + 单测未跑：本地禁编译、禁跑 CI 主脚本；待 green-next 云端 CI 出绿。
- 断言基准值按派单公式手算复核（20/1≈0.11375、1200/8=0.12、3600/4=0.56 等），未由执行期断言确认。
- 语法配平未由官方 lint 脚本复核（闸 1 超时 rc=124），仅自写括号配平脚本通过。

## 7 交接

- 本单产出纯状态机：接线方按 `dispatch(event)` 消费 `state` 快照；Stats 经 `snapshot(): Map<String,Int>` 打点。
- 未触碰白名单外文件；无 git 写操作；备份在 `/home/user/host-backup/{shelfvitta,inkcerulean,readingsolarium}/{main,test}/`，报告同份备份于 `/home/user/host-backup/`。

## 8 新发现问题

- `- 待云端兜底：`kotlin-syntax-lint.py` 本机 90s 超时未退出（rc=124），括号配平未由官方脚本复核，仅自写脚本 bad=0。`
- `- 保留待删评估：A/C 入参全 Int，Failed/INVALID 路径不可达；Host 保留私有 `fail()` 方法仅为与同族体例对称，当前无调用点，后续可评估是否移除。`
- `- 待接线对齐：B 的 Stats 为 7 键（多 invalidCount），A/C 为 6 键；观测打点若按统一六键假设将取不到 invalidCount。`
- `- 观察项：C 的 harsh 计数在「已刺眼态再次成功下发」时按事件各计一次 harshCount，与同族 flag 计数口径一致；若观测层把 harshCount 当「刺眼时长」解读会偏差，需在打点文档注明这是事件命中次数。`

域: core/host/{shelfvitta,inkcerulean,readingsolarium}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W573 | 新建 12 | 测试 41 条 | 判废 0 | 对照组 0
