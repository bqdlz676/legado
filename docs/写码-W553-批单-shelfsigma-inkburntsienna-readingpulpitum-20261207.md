# 写码 W553 · 批单 半月形榻 / 焦赭 / 读经台 纯计算三包

## §范围
- 新建 12 .kt：main 9（三包各 Model / Host / Stats），test 3；测试 43 条（15 / 14 / 14），每包 ≥11；判废 0；对照组 0。
- 三主目录：core/src/main/java/io/legado/app/core/host/{shelfsigma,inkburntsienna,readingpulpitum}/；三测试目录：core/src/test/java/io/legado/app/core/host/同名/。
- 纯 JVM：仅 kotlin 标准库 + org.junit；无 android / androidx / java.io / java.nio / java.time / kotlinx / 系统时钟 / 随机数 / 日志打印。
- 未触碰：app/src/main、app/src/test、core/a2、core/text/layout、core/bubble、core/chronicle、既有 core/host 子包、data_scripts、assets、.gitignore；未跑任何 git 写命令，未本地编译。

## §契约（判据 ↔ 文件:行）
### A · shelfsigma（半月形榻：榻长 + 弧形凸度 → 倚卧贴合度 / 是否塌腰）
- 判据① couchLengthMm 钳到 [600, 2400]，越界计 clamped：ShelfsigmaHost.kt:111-112
- 判据② arcBulge 钳到 [0, 1]，越界计 clamped：ShelfsigmaHost.kt:138-139
- 判据③ fit = 榻长/2400×0.4 + 凸度×0.6，取 min(1) 后钳到 [0,1]：ShelfsigmaHost.kt:173-177
- 判据④ arcBulge < 0.2f 时 sagged=true，计 sagged：ShelfsigmaHost.kt:181
- 判据⑤ 同 length / bulge 重复下发幂等，计 idempotent：ShelfsigmaHost.kt:106、133
- 判据⑥ 四态 Ready / Degraded（clamped / sagged）/ Empty（未设榻长）/ Failed：ShelfsigmaHost.kt:187-191
- Model：ShelfsigmaModel.kt（SigmaSpec / SigmaState / ShelfsigmaEvent / Mark / Stage）；Stats：ShelfsigmaStats.kt（snapshot L22-29，companion Empty L33）

### B · inkburntsienna（焦赭：焙烧度 + 含油量 → 暖赭沉稳度 / 是否发黑）
- 判据① roastLevel 钳到 [0, 1]，越界计 clamped：InkburntsiennaHost.kt:111-112
- 判据② oilRatio 钳到 [0, 1]，越界计 clamped：InkburntsiennaHost.kt:147-148
- 判据③ warmth = 焙烧度×0.6 + (1 − 含油量)×0.4，取 min(1) 后钳到 [0,1]：InkburntsiennaHost.kt:173-177
- 判据④ roastLevel > 0.85f 时 blackened=true，计 blackened：InkburntsiennaHost.kt:181
- 判据⑤ 同 roast / oil 重复下发幂等，计 idempotent：InkburntsiennaHost.kt:106、142
- 判据⑥ 四态 Ready / Degraded（clamped / blackened）/ Empty（未设焙烧）/ Failed：InkburntsiennaHost.kt:187-191
- Model：InkburntsiennaModel.kt（BurntsiennaSpec / BurntsiennaState / InkburntsiennaEvent / Mark / Stage）；Stats：InkburntsiennaStats.kt（snapshot L22-29，companion Empty L33）

### C · readingpulpitum（读经台：台面坡度 + 斗拱托数 → 展卷舒适度 / 是否滑页）
- 判据① slopeDeg 钳到 [0, 45]，越界计 clamped：ReadingpulpitumHost.kt:107-108
- 判据② bracketCount 钳到 [1, 10]，越界计 clamped：ReadingpulpitumHost.kt:139-140
- 判据③ comfort = (45 − 坡度)/45×0.55 + 托数/10×0.45，取 min(1) 后钳到 [0,1]：ReadingpulpitumHost.kt:165-169
- 判据④ slopeDeg > 35 时 slipping=true，计 slipping：ReadingpulpitumHost.kt:173
- 判据⑤ 同 slope / brackets 重复下发幂等，计 idempotent：ReadingpulpitumHost.kt:102、134
- 判据⑥ 四态 Ready / Degraded（clamped / slipping）/ Empty（未设坡度）/ Failed：ReadingpulpitumHost.kt:179-183
- Model：ReadingpulpitumModel.kt（PulpitumSpec / PulpitumState / ReadingpulpitumEvent / Mark / Stage）；Stats：ReadingpulpitumStats.kt（snapshot L22-29，companion Empty L33）

## §查重五层
- L1 目录层：git ls-files 核对 shelfsigma / inkburntsienna / readingpulpitum 三包零跟踪，均为本单新目录；相邻既有包 inkburntumber 拼写不同，未改动。
- L2 文件名层：git ls-files 全仓无同名 .kt（12 个基名均无撞车）。
- L3 符号层：SigmaSpec / SigmaState / BurntsiennaSpec / BurntsiennaState / PulpitumSpec / PulpitumState 及三个 Host 类名在仓内 *.kt 无外部引用，无既有符号占用。
- L4 import 层：12 件 import 仅本包符号 + org.junit.Assert / org.junit.Test；无跨 core/host 子包引用，满足 siblingFree。
- L5 统计件字段层：三包 Stats 字段按本包语义命名（saggedCount / blackenedCount / slippingCount 各异），事件总数 / 拒数 / 钳制数 / 幂等数 / 成功数骨架对齐兄弟包，无整段复制粘贴。

## §四闸末行（目录级口径，全仓口径留 CI）
- G1 结构闸（自写 /tmp/w553_gate.py：S1 花括号平衡 / S2 尾逗号与单行超长 200 / S4 平台依赖）：`LINT-UNIT: PASS（12 文件 · FAIL 0 · WARN 0）`
- G2 core 纯净闸（禁平台依赖 import）：`[OK] core 纯净：9 个 main 文件无平台依赖`
- G3 孤儿闸：`ORPHAN-ENTRIES: FAIL（扫描声明 18 个，孤儿 18 个）` —— 该闸引用语料仅遍历 app/src/main，core 新包尚待壳层接线，故 core 符号在本闸无外部引用；对照已上线兄弟包在同一闸、同口径下同样 FAIL，属语料范围 artifact，非死链路；测试侧引用见各 *HostTest.kt。
- G4 行预算闸：`LINE-BUDGET: DONE（12 件，超档 0；只报不拦，档位以派单 R 为准）`；12 件物理行合计 1413 行（档 1000–1500，只报不拦）。

## §二阶三阶影响 · 反例边界 · 认知成本
### 二阶影响
- Host 出不可变快照、累计统计与状态判定分离；后续壳层只能 dispatch 事件，不能就地改 state，避免 UI 层绕过钳制 / 阈值规则。
- degraded 锁存（一旦 clamped / sagged / blackened / slipping 即保持到 Reset）与状态布尔量（每拍按当前值重算）分开：布尔量随新值翻转，降级态只增不清，与兄弟包口径一致；后续若要「恢复 Ready」须显式 Reset。
- 幂等事件不计 successCount，只计 idempotentCount，避免重放事件虚增成功数、污染命中率类观测。

### 三阶影响
- 三包事件集同构（SetA / SetB / Reset），后续若抽公共规约，字段名差异（sagged / blackened / slipping）须在适配层映射，不在 core 层引入公共依赖，守住包间互不 import。
- Stats snapshot 键名稳定，接线打点可长期依赖；后续新增计数字段只能追加、不能改既有键名。

### 反例边界（≥3）
1. 阈值等号：sagged 严格 < 0.2、blackened 严格 > 0.85、slipping 严格 > 35；0.2 / 0.85 / 35 边界均不触发，测试已钉住（bulge=0.2 不 sagged；roast=0.85 不 blackened；slope=35 不 slipping）。
2. 钳制与幂等先后：先判幂等（同已存值直接返回），再判钳制；首次越界值被钳回后重发原值会再次计 clamped，不会被误判幂等。
3. 非有限浮点：Float 两件包在 NaN / Infinite 输入下落 Failed，其后所有事件一律 REJECTED；Int 包无对应非法输入支路（见 §新发现问题）。
4. Empty 判定只认主字段（榻长 / 焙烧 / 坡度）是否设过；副字段先下发不改变 Empty 态，C 包测试钉住「先设托数仍落 Empty」。
5. 浮点确定性：全部字面量 f 后缀，Float 单链运算，无 Double 混算；Int 包折算显式 toFloat()，同输入同输出，状态可重放。

### 认知成本
- 三包同构：读一包即通三包。Model 收口规格 / 快照 / 事件 / 标记 / 四态，Host 收口迁移规则，Stats 收口计数，职责与既有 540+ host 包一致，未新增抽象层。
- 规格 / 快照用短名（Sigma / Burntsienna / Pulpitum），Host / Stats / Mark / Stage 带包前缀，避免同包重名；后续接手者按 Model → Host → Stats → Test 顺序读即可。

## §未验证项
- 未本地编译（禁 gradlew / gradle / javac / kotlinc）；单测未实跑，待云端 CI green-next。
- C 包 Int 入参无非有限值，Failed / INVALID 支路在当前事件集下不可达，仅作四态枚举结构对齐。
- 孤儿闸语料范围 artifact 未在全仓口径复核；壳层接线引用待后续单。

## §交接
- 三包主件 / 测试已就位；本机备份在 /home/user/host-backup/{shelfsigma,inkburntsienna,readingpulpitum}/。
- 后续接线单：壳层按 dispatch 事件消费 state / stage / stats，无新契约改动。
- 若 CI 报红，优先核对 Float 权重与阈值等号方向，对照本报告 §契约 锚点行。

## §新发现问题
- [状态:待观察] C 包 fail() / INVALID 标记为防御性保留，当前事件集无触发源；若长期不用应在下一轮清理，避免死代码堆积。
- [状态:待观察] 孤儿闸 corpus 只覆盖 app/src/main，core 层新包在该闸必显 FAIL；建议后续主控把 core/src/main 纳入引用语料，或在闸出口按层豁免，否则每单都要人工解释一次。
- [状态:待观察] 仓库既有近名包 inkburntumber（已跟踪）与本单 inkburntsienna 仅中段之差，后续检索 / 合并时注意勿误并。
- [状态:待观察] 同号 W553 已有另一批单（shelfconsole / inkgamboge / readingscriptorium，20261206），本单为同号第二条，归档检索时按目录后缀区分，勿按单号并单。

---
域: core/host/{shelfsigma,inkburntsienna,readingpulpitum}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W553 | 新建 12 | 测试 43 条 | 判废 0 | 对照组 0
