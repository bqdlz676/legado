# 写码 W557 · 批单 涡卷 / 靛蓝 / 环柱廊院 纯计算三包

## §范围
- 新建 12 .kt：main 9（三包各 Model / Host / Stats），test 3；测试 48 条（16 / 16 / 16），每包 ≥11；判废 0；对照组 0。
- 三主目录：core/src/main/java/io/legado/app/core/host/{shelftrochilus,inkindigotine,readingperistylium}/；三测试目录：core/src/test/java/io/legado/app/core/host/同名/。
- 纯 JVM：仅 kotlin 标准库（kotlin.math.min）+ org.junit；无 android / androidx / java.io / java.nio / java.time / kotlinx / 系统时钟 / 随机数 / 日志打印。
- 未触碰：app/src/main、app/src/test、core/a2、core/text/layout、core/bubble、core/chronicle、既有 core/host 子包、data_scripts、assets、.gitignore；未跑任何 git 写命令，未本地编译。
- 物理行合计 1632（main 1072 / test 560）；有效行合计 1131（main 643 / test 488）；逐件行预算见 G4 输出，12 件全部 IN-BAND。

## §契约（判据 ↔ 文件:行）
### A · shelftrochilus（涡卷：圈数 + 内旋半径 → 紧密度 / 是否散卷）
- 判据① coilTurns 钳到 [1, 7]，越界计 clamped：ShelftrochilusHost.kt:130-131（计数 L139）
- 判据② innerRadiusMm 钳到 [2, 40]，越界计 clamped：ShelftrochilusHost.kt:171-172（计数 L180）
- 判据③ tightness = min(1, 圈数/7×0.55 + (40−半径)/38×0.45)，钳到 [0,1]：ShelftrochilusHost.kt:196-200
- 判据④ innerRadiusMm > 30mm 时 uncoiled=true，计 uncoiled：ShelftrochilusHost.kt:176（计数 L185）；圈数事件回读 L136
- 判据⑤ 同圈数同半径重复下发幂等，计 idempotent：ShelftrochilusHost.kt:123、164（计数 L125、166）
- 判据⑥ 四态 Ready / Degraded（clamped / uncoiled）/ Empty（未设圈数）/ Failed：ShelftrochilusHost.kt:223-225（Empty L224）
- Model：ShelftrochilusModel.kt（TrochilusSpec L15 / TrochilusState L27 / ShelftrochilusEvent L34 / ShelftrochilusMark L47 / ShelftrochilusStage L68）；Stats：ShelftrochilusStats.kt（snapshot L22-29，companion Empty L33）

### B · inkindigotine（靛蓝：色素含量 + 还原浴酸碱度 → 深沉度 / 是否泛灰）
- 判据① pigmentRatio 钳到 [0, 1]，越界计 clamped：InkindigotineHost.kt:128-129（计数 L137）
- 判据② vatAlkalinity 钳到 [0, 1]，越界计 clamped：InkindigotineHost.kt:169-170（计数 L178）
- 判据③ depth = min(1, 色素×0.7 + 酸碱度×0.3)，钳到 [0,1]：InkindigotineHost.kt:194-198
- 判据④ vatAlkalinity < 0.25 时 greyed=true，计 greyed：InkindigotineHost.kt:174（计数 L183）；色素事件回读 L134
- 判据⑤ 同色素同酸碱度重复下发幂等，计 idempotent：InkindigotineHost.kt:121、162（计数 L123、164）
- 判据⑥ 四态 Ready / Degraded（clamped / greyed）/ Empty（未设色素）/ Failed：InkindigotineHost.kt:221-223（Empty L222）
- Model：InkindigotineModel.kt（IndigotineSpec L15 / IndigotineState L27 / InkindigotineEvent L34 / InkindigotineMark L47 / InkindigotineStage L68）；Stats：InkindigotineStats.kt（snapshot L22-29，companion Empty L33）

### C · readingperistylium（环柱廊院：柱列数 + 院心宽 → 通畅度 / 是否遮光）
- 判据① columns 钳到 [4, 96]，越界计 clamped：ReadingperistyliumHost.kt:127-128（计数 L136）
- 判据② courtWidthM 钳到 [2, 30]，越界计 clamped：ReadingperistyliumHost.kt:168-169（计数 L177）
- 判据③ circulation = min(1, 柱列/96×0.4 + 院宽/30×0.6)，钳到 [0,1]：ReadingperistyliumHost.kt:193-197
- 判据④ courtWidthM < 4m 时 shaded=true，计 shaded：ReadingperistyliumHost.kt:173（计数 L182）；柱列事件回读 L133
- 判据⑤ 同柱列同院宽重复下发幂等，计 idempotent：ReadingperistyliumHost.kt:120、161（计数 L122、163）
- 判据⑥ 四态 Ready / Degraded（clamped / shaded）/ Empty（未设柱列）/ Failed：ReadingperistyliumHost.kt:220-222（Empty L221）
- Model：ReadingperistyliumModel.kt（PeristyliumSpec L15 / PeristyliumState L27 / ReadingperistyliumEvent L34 / ReadingperistyliumMark L47 / ReadingperistyliumStage L68）；Stats：ReadingperistyliumStats.kt（snapshot L22-29，companion Empty L33）

## §查重五层
- L1 目录层：命令 `git ls-files | grep -iE "shelftrochilus|inkindigotine|readingperistylium"` → 三包零跟踪，均为本单新目录；既有近名包 shelf* / ink* / reading* 词干不同，未改动。
- L2 文件名层：命令逐基名 `git ls-files | grep -c "/<基名>.kt"` → 12 个基名（ShelftrochilusHost/Model/Stats/HostTest、InkindigotineHost/Model/Stats/HostTest、ReadingperistyliumHost/Model/Stats/HostTest）全仓无撞车，各 0 命中。
- L3 符号层：`git grep -l <符号> -- '*.kt'` 排除三包目录后，TrochilusSpec / TrochilusState / ShelftrochilusEvent、IndigotineSpec / IndigotineState / InkindigotineEvent、PeristyliumSpec / PeristyliumState / ReadingperistyliumEvent 外部引用均为 0，无既有符号占用。
- L4 import 层：12 件 import 仅 `kotlin.math.min`（3 件 main）+ `org.junit.Assert.assertEquals/assertFalse/assertTrue` 与 `org.junit.Test`（3 件 test）；同包符号不另 import，无跨 core/host 子包引用，满足 siblingFree。
- L5 统计件字段层：三包 Stats 副计数字段按本包语义命名（uncoiledCount / greyedCount / shadedCount 各异），事件总数 / 拒数 / 钳制数 / 幂等数 / 成功数骨架对齐兄弟包，无整段复制粘贴。

## §四闸末行（目录级口径，全仓口径留 CI）
- G1 结构闸（自写 S1 括号配平 / S2 尾逗号 / S4 裸 Double 字面量 · 超长行 · 900 行封顶，脚本 /tmp/w557_lint.py，只扫本单 12 件）：12 件逐件 `[OK] …：干净`；脚本末行 `W557-LINT: PASS（12 文件 · FAIL 0）`。
- G2 core 纯净闸（禁平台依赖 import，逐包扫三主目录）：三包各 `✓ core 纯净：3 个 .kt 无平台/androidx 与 ui 反向依赖`（共 9 个 main 文件，rc=0）；补充扫描 androidx / java.io / java.nio / java.time / System 时钟 / kotlinx / Random 零命中。
- G3 孤儿闸（`--roots` 指三主目录、`--globs '*.kt'`）：`ORPHAN-ENTRIES: FAIL（扫描声明 18 个，孤儿 18 个）` —— 该闸引用语料仅遍历 app/src/main，core 新包尚待壳层接线，故 core 符号在本闸无外部引用；对照已上线兄弟包在同一闸、同口径下同样 FAIL，属语料范围 artifact，非死链路；测试侧引用见各 *HostTest.kt。
- G4 行预算闸（只传 12 文件）：`LINE-BUDGET: DONE（12 件，超档 0；只报不拦，档位以派单 R 为准）`；12 件逐件 IN-BAND，物理行合计 1632，有效行合计 1131。
- 附闸：`check-float-double-mix.py` 三包各 `FLOAT-DOUBLE-MIX: PASS（契约层 0 个文件无 Float/Double 混算返回）`，rc=0。

## §二阶三阶影响 · 反例边界 · 认知成本
### 二阶影响
- Host 出不可变快照、累计统计与状态判定分离；后续壳层只能 dispatch 事件，不能就地改 state，避免 UI 层绕过钳制 / 阈值规则。
- degraded 锁存（一旦 clamped / uncoiled / greyed / shaded 即保持到 Reset）与状态布尔量（每拍按当前值重算）分开：布尔量随新值翻转，降级态只增不清，与兄弟包口径一致；后续若要「恢复 Ready」须显式 Reset。
- 幂等事件不计 successCount，只计 idempotentCount，避免重放事件虚增成功数、污染紧密度 / 深沉度 / 通畅度类观测。

### 三阶影响
- 三包事件集同构（SetA / SetB / Reset），后续若抽公共规约，字段名差异（uncoiled / greyed / shaded）须在适配层映射，不在 core 层引入公共依赖，守住包间互不 import。
- Stats snapshot 键名稳定，接线打点可长期依赖；后续新增计数字段只能追加、不能改既有键名。

### 反例边界（≥3）
1. 阈值等号：散卷严格 > 30mm、泛灰严格 < 0.25、遮光严格 < 4m；等于 30 / 等于 0.25 / 等于 4 均不触发，测试已钉住（半径=30 不散卷；酸碱度=0.25 不泛灰；院宽=4 不遮光）。
2. 钳制与幂等先后：先判幂等（同已存值直接返回），再判钳制；首次越界值被钳回后重发原值会再次计 clamped，不会被误判幂等。
3. 非有限浮点：Float 字段（半径 / 酸碱度 / 院宽）在 NaN / Infinite 输入下落 Failed，其后所有事件一律 REJECTED；Int 主字段（圈数 / 柱列）无非有限输入支路。
4. Empty 判定只认主字段（圈数 / 色素 / 柱列）是否设过；副字段（半径 / 酸碱度 / 院宽）先下发不改变 Empty 态。
5. 浮点确定性：全部字面量 f 后缀，Float 单链运算，无 Double 混算；同输入同输出，状态可重放。
6. 钳制与副标记同时命中时，标记与计数优先记 clamped，副标记只回读快照不重复计数（如半径越界钳到 40 同时落入散卷区间，uncoiledCount 不双计）。

### 认知成本
- 三包同构：读一包即通三包。Model 收口规格 / 快照 / 事件 / 标记 / 四态，Host 收口迁移规则，Stats 收口计数，职责与既有 540+ host 包一致，未新增抽象层。
- 规格 / 快照用短名（Trochilus / Indigotine / Peristylium），Host / Stats / Mark / Stage 带包前缀，避免同包重名；后续接手者按 Model → Host → Stats → Test 顺序读即可。

## §未验证项
- 未本地编译（禁 gradlew / gradle / javac / kotlinc）；单测未实跑，待云端 CI green-next。
- A、C 包各有一个 Int 主字段，无非有限值支路；其 Failed 态与 INVALID 标记为四态 / 标记枚举结构对齐防御保留，本包 Int 事件无可达该支路的输入。
- 孤儿闸语料范围 artifact 未在全仓口径复核；壳层接线引用待后续单。

## §交接
- 三包主件 / 测试已就位；本机备份在 /home/user/host-backup/{shelftrochilus,inkindigotine,readingperistylium}/，报告同份备份于 /home/user/host-backup/。
- 后续接线单：壳层按 dispatch 事件消费 state / stage / stats，无新契约改动。
- 若 CI 报红，优先核对 Float 权重与阈值等号方向，对照本报告 §契约 锚点行。

## §新发现问题
- [状态:待观察] 孤儿闸 corpus 只覆盖 app/src/main，core 层新包在该闸必显 FAIL；建议后续主控把 core/src/main 纳入引用语料，或在闸出口按层豁免，否则每单都要人工解释一次。
- [状态:待观察] 仓库既有近名包 shelf*、ink*、reading*（已跟踪）与本单三包仅前缀 / 词干相近，后续检索 / 合并时注意勿误并。
- [状态:待观察] 当前 clamped 与副标记（散卷 / 泛灰 / 遮光）同帧命中只记 clamped 一因；若后续观测需要「双因降级」明细，须扩 Stats 字段并同步 snapshot 键名。
- [状态:待观察] 三包副字段未设时 Host 以区间下限默认值参与首拍折算（半径默认 2、酸碱度默认 0、院宽默认 2），快照数值可能早于用户显式下发；若壳层要求「未设即不折算」，需在下一轮把默认参与度改为空值占位。
- [状态:待观察] A、C 包双字段含一个 Int 一个 Float，与 B 包双 Float 在 fail() 收口上不完全对称；若后续 Int 字段接入浮点派生量，须补非有限值判定。

---
域: core/host/{shelftrochilus,inkindigotine,readingperistylium}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W557 | 新建 12 | 测试 48 条 | 判废 0 | 对照组 0
