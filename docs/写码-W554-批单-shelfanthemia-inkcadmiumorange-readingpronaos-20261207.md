# 写码 W554 · 批单 花叶饰 / 镉橙 / 前殿 纯计算三包

## §范围
- 新建 12 .kt：main 9（三包各 Model / Host / Stats），test 3；测试 47 条（16 / 15 / 16），每包 ≥11；判废 0；对照组 0。
- 三主目录：core/src/main/java/io/legado/app/core/host/{shelfanthemia,inkcadmiumorange,readingpronaos}/；三测试目录：core/src/test/java/io/legado/app/core/host/同名/。
- 纯 JVM：仅 kotlin 标准库 + org.junit；无 android / androidx / java.io / java.nio / java.time / kotlinx / 系统时钟 / 随机数 / 日志打印。
- 未触碰：app/src/main、app/src/test、core/a2、core/text/layout、core/bubble、core/chronicle、既有 core/host 子包、data_scripts、assets、.gitignore；未跑任何 git 写命令，未本地编译。
- 物理行合计 1609（main 1063 / test 546）；逐件行预算见 G4 输出，12 件全部 IN-BAND。

## §契约（判据 ↔ 文件:行）
### A · shelfanthemia（花叶饰：花瓣数 + 卷须节距 → 繁密度 / 是否缠结）
- 判据① petals 钳到 [3, 32]，越界计 clamped：ShelfanthemiaHost.kt:129-130（计数 L138）
- 判据② tendrilPitchMm 钳到 [2, 60]，越界计 clamped：ShelfanthemiaHost.kt:170-171（计数 L179）
- 判据③ density = min(1, 花瓣/32×0.55 + (60 − 节距)/58×0.45)，钳到 [0,1]：ShelfanthemiaHost.kt:195-199
- 判据④ tendrilPitchMm < 8mm 时 tangled=true，计 tangled：ShelfanthemiaHost.kt:175（计数 L184）
- 判据⑤ 同花瓣同节距重复下发幂等，计 idempotent：ShelfanthemiaHost.kt:122、163（计数 L124、165）
- 判据⑥ 四态 Ready / Degraded（clamped / tangled）/ Empty（未设花瓣）/ Failed：ShelfanthemiaHost.kt:218-226（Empty L223）
- Model：ShelfanthemiaModel.kt（AnthemiaSpec / AnthemiaState / AnthemiaEvent / AnthemiaMark / AnthemiaStage）；Stats：ShelfanthemiaStats.kt（snapshot L22-29，companion Empty L31-33）

### B · inkcadmiumorange（镉橙：镉红 + 镉黄配比 → 橙艳热度 / 是否发浊）
- 判据① redShare 钳到 [0, 1]，越界计 clamped：InkcadmiumorangeHost.kt:121-122（计数 L130）
- 判据② yellowShare 钳到 [0, 1]，越界计 clamped：InkcadmiumorangeHost.kt:162-163（计数 L171）
- 判据③ heat = min(1, 红×0.5 + 黄×0.5)，钳到 [0,1]：InkcadmiumorangeHost.kt:187-191
- 判据④ yellowShare > redShare×2 时 muddy=true，计 muddy：InkcadmiumorangeHost.kt:167（计数 L176）
- 判据⑤ 同红同黄重复下发幂等，计 idempotent：InkcadmiumorangeHost.kt:114、155（计数 L116、157）
- 判据⑥ 四态 Ready / Degraded（clamped / muddy）/ Empty（未设镉红）/ Failed：InkcadmiumorangeHost.kt:210-216（Empty L215）
- Model：InkcadmiumorangeModel.kt（CadmiumorangeSpec / CadmiumorangeState / CadmiumorangeEvent / CadmiumorangeMark / CadmiumorangeStage）；Stats：InkcadmiumorangeStats.kt（snapshot L22-29，companion Empty L31-33）

### C · readingpronaos（前殿：门数 + 前庭进深 → 通行力 / 是否拥堵）
- 判据① doorways 钳到 [1, 12]，越界计 clamped：ReadingpronaosHost.kt:129-130（计数 L138）
- 判据② forecourtDepthM 钳到 [1, 20]，越界计 clamped：ReadingpronaosHost.kt:175-176（计数 L184）
- 判据③ throughput = min(1, 门数/12×0.55 + 进深/20×0.45)，钳到 [0,1]：ReadingpronaosHost.kt:195-199
- 判据④ doorways < 2 时 congested=true，计 congested：ReadingpronaosHost.kt:134（计数 L143）
- 判据⑤ 同门同进深重复下发幂等，计 idempotent：ReadingpronaosHost.kt:122、168（计数 L124、170）
- 判据⑥ 四态 Ready / Degraded（clamped / congested）/ Empty（未设门数）/ Failed：ReadingpronaosHost.kt:218-226（Empty L223）
- Model：ReadingpronaosModel.kt（PronaosSpec / PronaosState / PronaosEvent / PronaosMark / PronaosStage）；Stats：ReadingpronaosStats.kt（snapshot L22-29，companion Empty L31-33）

## §查重五层
- L1 目录层：命令 `git ls-files | grep -iE "shelfanthemia|inkcadmiumorange|readingpronaos"` → 三包零跟踪，均为本单新目录；既有近名包 shelfantefix、inkpalecadmium 拼写不同，未改动。
- L2 文件名层：命令逐基名 `git ls-files | grep -q "/<基名>.kt"` → 12 个基名（ShelfanthemiaHost/Model/Stats/HostTest、InkcadmiumorangeHost/Model/Stats/HostTest、ReadingpronaosHost/Model/Stats/HostTest）全仓无撞车。
- L3 符号层：命令 `git grep -l <符号> -- '*.kt'` 排除三包目录后，AnthemiaSpec / AnthemiaState / AnthemiaEvent、CadmiumorangeSpec / CadmiumorangeState / CadmiumorangeEvent、PronaosSpec / PronaosState / PronaosEvent 外部引用均为 0，无既有符号占用。
- L4 import 层：12 件 import 仅 `kotlin.math.min`（3 件 main）+ `org.junit.Assert.assertEquals/assertFalse/assertTrue` 与 `org.junit.Test`（3 件 test）；同包符号不另 import，无跨 core/host 子包引用，满足 siblingFree。
- L5 统计件字段层：三包 Stats 副计数字段按本包语义命名（tangledCount / muddyCount / congestedCount 各异），事件总数 / 拒数 / 钳制数 / 幂等数 / 成功数骨架对齐兄弟包，无整段复制粘贴。

## §四闸末行（目录级口径，全仓口径留 CI）
- G1 结构闸（自写 S1 括号配平 / S2 条件尾逗号 / S4 模板粘连汉字 · 裸 Double 字面量 · 900 行封顶，脚本 /tmp/w554_lint.py）：`LINT-UNIT: PASS（12 文件 · FAIL 0 · WARN 0）`；脚本末行 `W554-LINT: PASS`。
- G2 core 纯净闸（禁平台依赖 import，逐包扫三主目录）：`[OK] core 纯净：9 个 main 文件无平台依赖`（三包各 3 件，rc=0）。
- G3 孤儿闸（`--roots` 指三主目录、`--globs '*.kt'`）：`ORPHAN-ENTRIES: FAIL（扫描声明 18 个，孤儿 18 个）` —— 该闸引用语料仅遍历 app/src/main，core 新包尚待壳层接线，故 core 符号在本闸无外部引用；对照已上线兄弟包在同一闸、同口径下同样 FAIL，属语料范围 artifact，非死链路；测试侧引用见各 *HostTest.kt。
- G4 行预算闸（只传 12 文件）：`LINE-BUDGET: DONE（12 件，超档 0；只报不拦，档位以派单 R 为准）`；12 件逐件 IN-BAND，物理行合计 1609，有效行合计 1117。

## §二阶三阶影响 · 反例边界 · 认知成本
### 二阶影响
- Host 出不可变快照、累计统计与状态判定分离；后续壳层只能 dispatch 事件，不能就地改 state，避免 UI 层绕过钳制 / 阈值规则。
- degraded 锁存（一旦 clamped / tangled / muddy / congested 即保持到 Reset）与状态布尔量（每拍按当前值重算）分开：布尔量随新值翻转，降级态只增不清，与兄弟包口径一致；后续若要「恢复 Ready」须显式 Reset。
- 幂等事件不计 successCount，只计 idempotentCount，避免重放事件虚增成功数、污染通行力 / 热度类观测。

### 三阶影响
- 三包事件集同构（SetA / SetB / Reset），后续若抽公共规约，字段名差异（tangled / muddy / congested）须在适配层映射，不在 core 层引入公共依赖，守住包间互不 import。
- Stats snapshot 键名稳定，接线打点可长期依赖；后续新增计数字段只能追加、不能改既有键名。

### 反例边界（≥3）
1. 阈值等号：tangled 严格 < 8、muddy 严格 > 红×2、congested 严格 < 2；等于 8 / 等于两倍 / 等于 2 均不触发，测试已钉住（节距=8 不缠；黄=红×2 不浊；门数=2 不堵）。
2. 钳制与幂等先后：先判幂等（同已存值直接返回），再判钳制；首次越界值被钳回后重发原值会再次计 clamped，不会被误判幂等。
3. 非有限浮点：Float 两件字段在 NaN / Infinite 输入下落 Failed，其后所有事件一律 REJECTED；Int 主字段（花瓣数 / 门数）无对应非法输入支路。
4. Empty 判定只认主字段（花瓣 / 镉红 / 门数）是否设过；副字段（节距 / 镉黄 / 进深）先下发不改变 Empty 态。
5. 浮点确定性：全部字面量 f 后缀，Float 单链运算，无 Double 混算；同输入同输出，状态可重放。
6. 钳制与副标记同时命中时，标记与计数优先记 clamped，副标记只回读快照不重复计数（如门数越界钳到 1 同时落入拥堵区间，congestedCount 不双计）。

### 认知成本
- 三包同构：读一包即通三包。Model 收口规格 / 快照 / 事件 / 标记 / 四态，Host 收口迁移规则，Stats 收口计数，职责与既有 540+ host 包一致，未新增抽象层。
- 规格 / 快照用短名（Anthemia / Cadmiumorange / Pronaos），Host / Stats / Mark / Stage 带包前缀，避免同包重名；后续接手者按 Model → Host → Stats → Test 顺序读即可。

## §未验证项
- 未本地编译（禁 gradlew / gradle / javac / kotlinc）；单测未实跑，待云端 CI green-next。
- C 包 Int 门数入参无非有限值，该支路 Failed / INVALID 仅由 Float 进深事件可达；门数支路的 INVALID 标记为防御性保留，四态枚举结构对齐。
- 孤儿闸语料范围 artifact 未在全仓口径复核；壳层接线引用待后续单。

## §交接
- 三包主件 / 测试已就位；本机备份在 /home/user/host-backup/{shelfanthemia,inkcadmiumorange,readingpronaos}/，报告同份备份于 /home/user/host-backup/。
- 后续接线单：壳层按 dispatch 事件消费 state / stage / stats，无新契约改动。
- 若 CI 报红，优先核对 Float 权重与阈值等号方向，对照本报告 §契约 锚点行。

## §新发现问题
- [状态:待观察] 孤儿闸 corpus 只覆盖 app/src/main，core 层新包在该闸必显 FAIL；建议后续主控把 core/src/main 纳入引用语料，或在闸出口按层豁免，否则每单都要人工解释一次。
- [状态:待观察] 仓库既有近名包 shelfantefix、inkpalecadmium（已跟踪）与本单三包仅前缀 / 词干相近，后续检索 / 合并时注意勿误并。
- [状态:待观察] 当前 clamped 与副标记（缠结 / 发浊 / 拥堵）同帧命中只记 clamped 一因；若后续观测需要「双因降级」明细，须扩 Stats 字段并同步 snapshot 键名。
- [状态:待观察] 三包副字段未设时 Host 以区间下限默认值参与首拍折算（如节距默认 2、进深默认 1），快照数值可能早于用户显式下发；若壳层要求「未设即不折算」，需在下一轮把默认参与度改为空值占位。

---
域: core/host/{shelfanthemia,inkcadmiumorange,readingpronaos}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W554 | 新建 12 | 测试 47 条 | 判废 0 | 对照组 0
