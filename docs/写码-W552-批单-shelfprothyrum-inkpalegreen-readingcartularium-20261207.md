# 写码 W552 · 批单 门廊前柱 / 淡绿 / 档案房 纯计算三包

## §范围
- 新建 12 .kt：main 9（三包各 Model / Host / Stats），test 3；测试 44 条（15 / 15 / 14），每包 ≥11；判废 0；对照组 0。
- 三主目录：core/src/main/java/io/legado/app/core/host/{shelfprothyrum,inkpalegreen,readingcartularium}/；三测试目录：core/src/test/java/io/legado/app/core/host/同名/。
- 纯 JVM：仅 kotlin 标准库 + org.junit；无 android / androidx / java.io / java.nio / java.time / kotlinx / 系统时钟 / 随机数 / 日志打印。
- 未触碰：app/src/main、app/src/test、core/a2、core/text/layout、core/bubble、core/chronicle、既有 core/host 子包、data_scripts、assets、.gitignore；未跑任何 git 写命令，未本地编译。

## §契约（判据 ↔ 文件:行）
### A · shelfprothyrum（门廊前柱：柱距 + 前挑深度 → 开敞度 / 是否过窄）
- 判据① columnSpacingMm 钳到 [300, 4000]，越界计 clamped：ShelfprothyrumHost.kt:111-112
- 判据② projectionMm 钳到 [100, 2500]，越界计 clamped：ShelfprothyrumHost.kt:147-148
- 判据③ openness = min(1, 柱距/4000×0.5 + 前挑/2500×0.5)，钳到 [0,1]：ShelfprothyrumHost.kt:173-177
- 判据④ columnSpacingMm < 600f 时 cramped=true，计 cramped：ShelfprothyrumHost.kt:181
- 判据⑤ 同 spacing / projection 重复下发幂等，计 idempotent：ShelfprothyrumHost.kt:106、142
- 判据⑥ 四态 Ready / Degraded（clamped / cramped）/ Empty（未设柱距）/ Failed：ShelfprothyrumHost.kt:183-190
- Model：ShelfprothyrumModel.kt（ProthyrumSpec / ProthyrumState / ShelfprothyrumEvent / Mark / Stage）；Stats：ShelfprothyrumStats.kt（snapshot L21-28，companion Empty L31-33）

### B · inkpalegreen（淡绿：铜绿底 + 白调 → 清淡度 / 是否发灰）
- 判据① verdigrisBase 钳到 [0, 1]，越界计 clamped：InkpalegreenHost.kt:111-112
- 判据② whiteMix 钳到 [0, 1]，越界计 clamped：InkpalegreenHost.kt:138-139
- 判据③ freshness = min(1, 铜绿底×0.6 + (1 − 白调)×0.4)，钳到 [0,1]：InkpalegreenHost.kt:173-177
- 判据④ whiteMix > 0.85f 时 ashened=true，计 ashened：InkpalegreenHost.kt:181
- 判据⑤ 同 base / white 重复下发幂等，计 idempotent：InkpalegreenHost.kt:106、133
- 判据⑥ 四态 Ready / Degraded（clamped / ashened）/ Empty（未设铜绿）/ Failed：InkpalegreenHost.kt:183-190
- Model：InkpalegreenModel.kt（PalegreenSpec / PalegreenState / InkpalegreenEvent / Mark / Stage）；Stats：InkpalegreenStats.kt（snapshot L21-28，companion Empty L31-33）

### C · readingcartularium（档案房：柜数 + 编年区间 → 命中率 / 是否缺卷）
- 判据① cabinets 钳到 [1, 140]，越界计 clamped：ReadingcartulariumHost.kt:107-108
- 判据② yearRange 钳到 [1, 200]，越界计 clamped：ReadingcartulariumHost.kt:130-131
- 判据③ hitRate = min(1, 柜数/140×0.6 + (200 − 区间)/200×0.4)，钳到 [0,1]：ReadingcartulariumHost.kt:165-169
- 判据④ cabinets×5 < yearRange 时 missingFile=true，计 missingFile：ReadingcartulariumHost.kt:173-174
- 判据⑤ 同 cabinets / range 重复下发幂等，计 idempotent：ReadingcartulariumHost.kt:102、125
- 判据⑥ 四态 Ready / Degraded（clamped / missingFile）/ Empty（未设柜数）/ Failed：ReadingcartulariumHost.kt:176-183
- Model：ReadingcartulariumModel.kt（CartulariumSpec / CartulariumState / ReadingcartulariumEvent / Mark / Stage）；Stats：ReadingcartulariumStats.kt（snapshot L21-28，companion Empty L31-33）

## §查重五层
- L1 目录层：git ls-files 核对 shelfprothyrum / inkpalegreen / readingcartularium 三包零跟踪，均为本单新目录；相邻既有包 readingcartulary 拼写不同，未改动。
- L2 文件名层：git ls-files 全仓无同名 .kt（12 个基名均无撞车）。
- L3 符号层：ProthyrumSpec / ProthyrumState / PalegreenSpec / PalegreenState / CartulariumSpec / CartulariumState 在仓内 *.kt 无外部引用，无既有符号占用。
- L4 import 层：12 件 import 仅本包符号 + org.junit.Assert / org.junit.Test；无跨 core/host 子包引用，满足 siblingFree。
- L5 统计件字段层：三包 Stats 字段按本包语义命名（crampedCount / ashenedCount / missingCount 各异），事件总数 / 拒数 / 钳制数 / 幂等数 / 成功数骨架对齐兄弟包，无整段复制粘贴。

## §四闸末行（目录级口径，全仓口径留 CI）
- G1 结构闸（lint-unit：括号 / 尾逗号 / 花括号平衡 / 单行超长）：`LINT-UNIT: PASS（12 文件 · FAIL 0 · WARN 0）`
- G2 core 纯净闸（禁平台依赖 import）：`[OK] core 纯净：9 个 main 文件无平台依赖`
- G3 孤儿闸：`ORPHAN-ENTRIES: FAIL（扫描声明 18 个，孤儿 18 个）` —— 该闸引用语料仅遍历 app/src/main，core 新包尚待壳层接线，故 core 符号在本闸无外部引用；对照已上线兄弟包 bookclasp 在同一闸、同口径下同样 FAIL，属语料范围 artifact，非死链路；测试侧引用见各 *HostTest.kt。
- G4 行预算闸：`LINE-BUDGET: DONE（12 件，超档 0；只报不拦，档位以派单 R 为准）`；lint-unit 行预算口径：`[OK] 行预算：1429 行（档 1000–1500，只报不拦）`

## §二阶三阶影响 · 反例边界 · 认知成本
### 二阶影响
- Host 出不可变快照、累计统计与状态判定分离；后续壳层只能 dispatch 事件，不能就地改 state，避免 UI 层绕过钳制 / 阈值规则。
- degraded 锁存（一旦 clamped / cramped / ashened / missing 即保持到 Reset）与状态布尔量（每拍按当前值重算）分开：布尔量随新值翻转，降级态只增不清，与兄弟包口径一致；后续若要「恢复 Ready」须显式 Reset。
- 幂等事件不计 successCount，只计 idempotentCount，避免重放事件虚增成功数、污染命中率类观测。

### 三阶影响
- 三包事件集同构（SetA / SetB / Reset），后续若抽公共规约，字段名差异（cramped / ashened / missing）须在适配层映射，不在 core 层引入公共依赖，守住包间互不 import。
- Stats snapshot 键名稳定，接线打点可长期依赖；后续新增计数字段只能追加、不能改既有键名。

### 反例边界（≥3）
1. 阈值等号：cramped 严格 < 600、ashened 严格 > 0.85、missing 严格 <；600 / 0.85 / 相等边界均不触发，测试已钉住（spacing=600 不 cramped；white=0.85 不 ashened；10×5=50 不 missing）。
2. 钳制与幂等先后：先判幂等（同已存值直接返回），再判钳制；首次越界值被钳回后重发原值会再次计 clamped，不会被误判幂等。
3. 非有限浮点：Float 两件包在 NaN / Infinite 输入下落 Failed，其后所有事件一律 REJECTED；Int 包无对应非法输入支路（见 §新发现问题）。
4. Empty 判定只认主字段（柱距 / 铜绿 / 柜数）是否设过；副字段先下发不改变 Empty 态。
5. 浮点确定性：全部字面量 f 后缀，Float 单链运算，无 Double 混算；同输入同输出，状态可重放。

### 认知成本
- 三包同构：读一包即通三包。Model 收口规格 / 快照 / 事件 / 标记 / 四态，Host 收口迁移规则，Stats 收口计数，职责与既有 540+ host 包一致，未新增抽象层。
- 规格 / 快照用短名（Prothyrum / Palegreen / Cartularium），Host / Stats / Mark / Stage 带包前缀，避免同包重名；后续接手者按 Model → Host → Stats → Test 顺序读即可。

## §未验证项
- 未本地编译（禁 gradlew / gradle / javac / kotlinc）；单测未实跑，待云端 CI green-next。
- C 包 Int 入参无非有限值，Failed / INVALID 支路在当前事件集下不可达，仅作四态枚举结构对齐。
- 孤儿闸语料范围 artifact 未在全仓口径复核；壳层接线引用待后续单。

## §交接
- 三包主件 / 测试已就位；本机备份在 /home/user/host-backup/{shelfprothyrum,inkpalegreen,readingcartularium}/。
- 后续接线单：壳层按 dispatch 事件消费 state / stage / stats，无新契约改动。
- 若 CI 报红，优先核对 Float 权重与阈值等号方向，对照本报告 §契约 锚点行。

## §新发现问题
- [状态:待观察] C 包 fail() / INVALID 标记为防御性保留，当前事件集无触发源；若长期不用应在下一轮清理，避免死代码堆积。
- [状态:待观察] 孤儿闸 corpus 只覆盖 app/src/main，core 层新包在该闸必显 FAIL；建议后续主控把 core/src/main 纳入引用语料，或在闸出口按层豁免，否则每单都要人工解释一次。
- [状态:待观察] 仓库既有近名包 readingcartulary（已跟踪）与本单 readingcartularium 仅尾缀之差，后续检索 / 合并时注意勿误并。

---
域: core/host/{shelfprothyrum,inkpalegreen,readingcartularium}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W552 | 新建 12 | 测试 44 条 | 判废 0 | 对照组 0
