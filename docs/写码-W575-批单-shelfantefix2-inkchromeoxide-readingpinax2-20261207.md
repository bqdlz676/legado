# 写码 W575 · 批单三包（瓦当 / 铬绿 / 版牍架）20261207

## 1 范围

- 仓库根 `legado/`，分支 `wip/q549-q553-20261129`；本单只写纯 JVM 状态机 + 单测，不接壳层 / UI / 数据源。
- 三包互不 import，仅用 kotlin 标准库 + org.junit；禁 android/androidx/java.io/java.nio/系统时钟（12 文件 import 行 0 命中，自写 `/tmp/w575_check.py` 目录级口径）。
- 新建 12 件：每包 Model / Host / Stats 三件 main + 一件 test；测试合计 42 条（A 13 / B 16 / C 13），无 `@Ignore`、无占位断言。
- 物理行合计 1471（A 479 / B 513 / C 479）；本地禁编译、禁 git 写命令；未跑全仓 lint 主脚本 / orphan 闸；四闸按目录级口径自写脚本只扫本单 12/3 目录，全仓口径留 CI。
- 命名避让：`shelfantefix`、`readingpinax` 既有占用，本包类型名一律带 2（Antefix2Spec / Pinax2Spec 等）；未 import core/host 其他子包。

## 2 契约（判据 ↔ 文件:行）

### 包 A · shelfantefix2（瓦当 antefix）
- 判据① tileMm 钳 [60,320]：Model `Shelfantefix2Model.kt:15`；Host 钳制 `Shelfantefix2Host.kt:110`，常量 `:26/:29`。
- 判据② fixed 为布尔、无前置依赖：未设瓦宽前 SetFixed 不判 rejected，`Shelfantefix2Host.kt:136-137`；rejected 口径仅保留 Failed 态挡回（`:200-204`）。
- 判据③ seal = 压紧时 min(1, 瓦宽/320) 再钳 [0,1]，未压紧恒 0：`Shelfantefix2Host.kt:159-165`，基准 `:32`。
- 判据④ leaking = 未压紧 或 瓦宽 <100（100 不判）：`Shelfantefix2Host.kt:168-172`，阈值 `:41`；Empty 态不预判渗漏。
- 判据⑤ 同瓦宽 / 同压紧态重复下发幂等：tile `:103-108`，fixed `:137-142`。
- 判据⑥ 四态 Ready/Degraded/Empty/Failed；Empty=未设瓦宽：`refreshStage :189-197`。
- 断言基准（复算）：320/true→1.0 `Shelfantefix2HostTest.kt:27`；160/true→0.5 `:37`；320/false→0.0 且渗漏 `:46`；80/true→0.25 且渗漏 `:56`；100 不漏 / 99 漏 `:112`。

### 包 B · inkchromeoxide（铬绿 chrome oxide）
- 判据① greenParts 钳 [0,14]：Model `InkchromeoxideModel.kt:15`；Host 钳制 `InkchromeoxideHost.kt:117`，常量 `:26/:29`。
- 判据② alkaliRatio 钳 [0,1]，非有限浮点落 Failed 计 invalid：Host 钳制 `:149`，NaN/Inf 校验 `:138-141`，未设绿份前置拒收 `:135-137`，常量 `:35/:38`。
- 判据③ vividness = 绿份/14×0.7 + (1−碱比)×0.3，min(1) 后钳 [0,1]：`InkchromeoxideHost.kt:172-177`，权重 `:44/:47`。
- 判据④ alkaliRatio >0.7f 判 dull（0.7 不判）：`InkchromeoxideHost.kt:180`，阈值 `:41`。
- 判据⑤ 同绿份 / 同碱比重复下发幂等；判据⑥ Empty=未设绿份，alkali 先于 green 判 rejected（`:135`）。
- 断言基准（复算）：14/0→1.0 `InkchromeoxideHostTest.kt:27`；0/1→0.0 `:37`；7/0.5→0.5±1e-4 `:45`；碱比 0.75 暗 `:53` / 0.7 不暗 `:64`；NaN `:104`、+Inf `:115`、−Inf `:124` 各一条 Failed 专测。

### 包 C · readingpinax2（版牍架 pinax）
- 判据① tablets 钳 [1,10]：Model `Readingpinax2Model.kt:15`；Host 钳制 `Readingpinax2Host.kt:120`，常量 `:26/:29`。
- 判据② railMm 钳 [500,2000]：Host 钳制 `:148`，常量 `:35/:38`；未设版数时架宽上报被拒 `:138`。
- 判据③ reach = 架宽/2000×0.6 + (10−版数)/9×0.4，min(1) 后钳 [0,1]：`Readingpinax2Host.kt:171-176`，权重 `:47/:50`。
- 判据④ railMm <700 判 cramped（700 不判）：`Readingpinax2Host.kt:179`，阈值 `:44`。
- 判据⑤ 同版数 / 同架宽重复下发幂等；判据⑥ Empty=未设版数，rail 先于 tablets 判 rejected（`:138`）。
- 断言基准（复算）：2000/1→1.0 `Readingpinax2HostTest.kt:27`；500/10→0.15±1e-3 `:37`；1250/5→0.5972±1e-3 `:46`；架宽 600 挤 `:55` / 700 不挤 `:66`。

## 3 查重五层

- L1 目录名：`find core/src app/src -type d \( -iname '*shelfantefix2*' -o -iname '*inkchromeoxide*' -o -iname '*readingpinax2*' \)` → 仅命中本单 main/test 六个新目录，无其他同名目录。
- L2 Host 类声明：`git grep -nE 'class (Shelfantefix2Host|InkchromeoxideHost|Readingpinax2Host)' -- core/src app/src` → rc=1，0 命中。
- L3 公开符号：组合 `git grep -nE 'Shelfantefix2Host|InkchromeoxideHost|Readingpinax2Host|Antefix2Spec|ChromeoxideSpec|Pinax2Spec|Antefix2State|ChromeoxideState|Pinax2State|Shelfantefix2Event|InkchromeoxideEvent|Readingpinax2Event|Shelfantefix2Stats|InkchromeoxideStats|Readingpinax2Stats' -- core/src app/src` → rc=1，0 命中（本单新文件未入索引，远端 / 既有代码无同名符号）。
- L4 HEAD 树：`git ls-tree -r --name-only HEAD | grep -iE 'shelfantefix2|inkchromeoxide|readingpinax2'` → rc=1，0 命中。
- L5 origin/green 远端树：按提速令不扫远端分支，未跑。

## 4 四闸末行（目录级口径，全仓口径留 CI）

- 闸 1 `kotlin-syntax-lint.py`（12 文件）：`timeout 90` 后 rc=124，脚本在本机并发下未退出，无末行；括号配平另由自写 `/tmp/w575_balance.py` 兜底，末行 `BALANCE: DONE bad= 0`，语法配平仍待云端 CI 复核。
- 闸 2 `check-core-purity.py <包 main 目录>`：三包各跑一次，rc=0，末行原文均为 `✓ core 纯净：3 个 .kt 无平台/androidx 与 ui 反向依赖`。
- 闸 3 `check-orphan-entries.py`：按提速令删除环节，未跑。
- 闸 4 `check-line-budget.py <12 文件>`：rc=0，末行 `LINE-BUDGET: DONE（12 件，超档 0；只报不拦，档位以派单 R 为准）`。

## 5 二阶三阶影响 + 反例边界 + 认知成本

### 反例边界（≥3，逐条兜底）
1. 空态先到副参数事件：B 的 alkali、C 的 rail 在主参数（green/tablets）未设时抵达 → REJECTED 计 rejected，不写状态、不派生数值；兜住主参数缺失时派生量被半成品输入污染的二阶风险。A 反向特例：fixed 为布尔无前置依赖，先到不判 rejected，但 Empty 态不预判渗漏，避免空数据误报 leaking。
2. 越界钳回而非拒收：tile=30→60、green=15→14、rail=400→500 之类；钳制只在成功路径记一次 clamped，幂等路径不重复计，避免钳制计数随重复下发膨胀（三阶：观测层把计数误读成压力指标）。
3. 阈值严格不等号：leaking 瓦宽 <100、dull 碱比 >0.7、cramped 架宽 <700，等于阈值均不触发；边界值（100、0.7、700）各有专测守住「等于不触发」。
4. B 非有限浮点：NaN、±Inf 落 Failed 计 invalid；Failed 后后续事件一律 REJECTED，状态不被半非法输入改写；A/C 入参全 Int，无此分支。
5. Reset 清状态不清累计统计：二次进入 Empty，eventTotal/clampedCount 残留可供观测层对账；降级标志 degraded 一并复位。

### 二阶三阶影响
- Host 状态字段全 `private set`，接线侧只能发事件取快照；若未来接线方绕开发事件直写状态，封装即破——后续接线评审需守住这条。
- 三包同构但键集合不对称：B 为 7 键（多 invalidCount），A/C 为 6 键；观测打点须按包取子集，不能假设六键全等。
- Stats 为 data class，`copy` 逐字段复制；未来加键必须同步 `snapshot()` 键表与 `Empty` 基线，漏键会造成快照与字段漂移。
- 阈值 / 权重常量集中在各 Host companion，改阈值只改一处；三包之间不联动，A/C 无 Float 分支属刻意设计。
- A 的 leaking 由两字段合成、B 的 dull 与 C 的 cramped 由副参数入口计数；若后续把判定搬到主参数 setter 内联，需保持两条 setter 同一口径，避免单边漏计。

### 认知成本
- 三包结构同构（Spec/State/Event/Mark/Stage/Host/Stats），接手者读懂一套模板即可迁移；前缀分层：Host/Stats/Mark/Stage 用包前缀（Shelfantefix2Host），数据模型用语义前缀（Antefix2Spec），KDoc 已注明。
- 不对称点需点明：B 有独立 NaN/Inf 分支与 invalidCount；A/C 的 INVALID 枚举与私有 `fail()` 不可达，仅为枚举收口 / 同族体例对称保留，避免误读为存在非法输入路径。

## 6 未验证项

- 编译 + 单测未跑：本地禁编译、禁跑 CI 主脚本；待 green-next 云端 CI 出绿。
- 断言基准值按派单公式手算复核（160/320=0.5、80/320=0.25、7/14×0.7+0.5×0.3=0.5、1250/2000×0.6+5/9×0.4≈0.5972 等），未由执行期断言确认。
- 语法配平未由官方 lint 脚本复核（闸 1 超时 rc=124），仅自写脚本 bad=0。

## 7 交接

- 本单产出纯状态机：接线方按 `dispatch(event)` 消费 `state` 快照；Stats 经 `snapshot(): Map<String,Int>` 打点。
- 未触碰白名单外文件；无 git 写操作；备份在 `/home/user/host-backup/{shelfantefix2,inkchromeoxide,readingpinax2}/{main,test}/`，报告同份备份于 `/home/user/host-backup/`。

## 8 新发现问题

- `- 待云端兜底：`kotlin-syntax-lint.py` 本机 90s 超时未退出（rc=124），括号配平未由官方脚本复核，仅自写脚本 bad=0。`
- `- 保留待删评估：A/C 入参全 Int，Failed/INVALID 路径不可达；Host 保留私有 `fail()` 方法仅为与同族体例对称，当前无调用点，后续可评估是否移除。`
- `- 待接线对齐：B 的 Stats 为 7 键（多 invalidCount），A/C 为 6 键；观测打点若按统一六键假设将取不到 invalidCount。`
- `- 观察项：A 的 leaking 计数在「已渗漏态再次成功下发」时按事件各计一次 leakingCount，与同族 flag 计数口径一致；若观测层把 leakingCount 当「渗漏时长」解读会偏差，需在打点文档注明这是事件命中次数。`
- `- 命名避让待续：`shelfantefix` / `readingpinax` 既有包与本单 2 号包并存，后续若再出第三套同主题包，需先查 HEAD 树避免 2/3 号后缀互撞。`

域: core/host/{shelfantefix2,inkchromeoxide,readingpinax2}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W575 | 新建 12 | 测试 42 条 | 判废 0 | 对照组 0
