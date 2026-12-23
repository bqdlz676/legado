# 写码 W596 · 批单 shelfproscaenium3 / inkbonewhite2 / readingdiaeta3：台口 · 骨白 · 起居套间纯计算

## §范围
- 单号 W596（纯 JVM）｜2026-12-07｜仓库根 legado，分支 wip/q549-q553-20261129。
- 新建 12 个 .kt：三包各 main 3（Model/Host/Stats）+ test 1；测试 56 条（A 18 / B 20 / C 18），每包 ≥14；判废 0，对照组 0。
- 总行数 1712：A 565（Host 253 / Model 75 / Stats 36 / Test 201），B 582（Host 250 / Model 75 / Stats 36 / Test 221），C 565（Host 253 / Model 75 / Stats 36 / Test 201）。
- 只落地 core/host 下三个新目录；未碰 app/src/main、app/src/test、core/a2、core/text/layout、core/bubble、core/chronicle、既有 host 子目录、.gitignore、其他 docs。
- 三包互不 import；依赖仅限 Kotlin 标准库 + org.junit；无 android/androidx/java.io/java.nio/系统时钟/随机/日志/线程。
- 未做任何 git 写命令；未本地编译（禁 gradlew/gradle/javac/kotlinc）；全仓口径留 CI，本单自查为目录级口径。

## §契约（判据 ↔ 文件:行）

### A 包 `core/src/main/java/io/legado/app/core/host/shelfproscaenium3/`
- Spec `Proscaenium3Spec(columns: Int, stageMm: Int)`；State `Proscaenium3State(spec, frontage: Float, narrow: Boolean)`；事件 `Shelfproscaenium3Event.SetColumns(n:Int)/SetStage(mm:Int)/Reset`；Host `ShelfProscaenium3Host`；Stats `Shelfproscaenium3Stats`（键 eventTotal/rejectedCount/clampedCount/narrowCount/idempotentCount/successCount）。
- 判据① columns 钳 [3,15]：ShelfProscaenium3Host.kt:30-33，落地 onSetColumns:115，钳制 :121-122。
- 判据② stageMm 钳 [1500,6000]：ShelfProscaenium3Host.kt:36-39，落地 onSetStage:149，钳制 :157-158。
- 判据③ frontage = min(1, 柱数/15×0.45 + 台深/6000×0.55)，coerceIn [0,1]：recompute:188，折算 :200-203。
- 判据④ stageMm < 2200 判 narrow（2200 不判）：ShelfProscaenium3Host.kt:42，判定 :204。
- 判据⑤ 归一后同规格幂等，计 idempotent：onSetColumns:123-126、onSetStage:159-162。
- 判据⑥ Empty=未设柱数；未设柱数时 SetStage 被拒：onSetStage:154；四态 Ready/Degraded/Empty/Failed：refreshStage:221，Empty:226。
- 断言基准：15/6000→1.0；3/1500→0.09+0.1375=0.2275（±1e-3）；8/3500→0.24+0.3208=0.5608（±1e-3）；stage2000 窄、2200 不窄。复算：1.0 / 0.2275 / 0.560833，与公式一致，无差异。

### B 包 `core/src/main/java/io/legado/app/core/host/inkbonewhite2/`
- Spec `Bonewhite2Spec(ash: Int, limeRatio: Float)`；State `Bonewhite2State(spec, ivory: Float, chalky: Boolean)`；事件 `Inkbonewhite2Event.SetAsh(n:Int)/SetLime(v:Float)/Reset`；Host `Inkbonewhite2Host`；Stats `Inkbonewhite2Stats`（键 eventTotal/rejectedCount/clampedCount/chalkyCount/idempotentCount/successCount）。
- 判据① ash 钳 [0,20]：Inkbonewhite2Host.kt:27-30，落地 onSetAsh:109，钳制 :113-114。
- 判据② limeRatio 钳 [0,1]；NaN/±Inf 落 Failed 计 INVALID：Inkbonewhite2Host.kt:33-36，onSetLime:143，非有限校验 :147-150，钳制 :155-156。
- 判据③ ivory = min(1, 灰份/20×0.6 + 石灰比×0.4)，coerceIn [0,1]：recompute:186，折算 :199-201。
- 判据④ limeRatio > 0.86f 判 chalky（0.86 不判）：Inkbonewhite2Host.kt:39，判定 :202。
- 判据⑤ 归一后同规格幂等：onSetAsh:115-118、onSetLime:158-161。
- 判据⑥ Empty=未设灰份；未设灰份时 SetLime 被拒：onSetLime:152；四态：refreshStage:219，Empty:224；fail:236。
- 断言基准：20/1→1.0；0/0→0.0；10/0.5→0.5（0.3+0.2）；lime0.9 粉、0.86 不粉。复算：1.0 / 0.0 / 0.5，与公式一致，无差异。

### C 包 `core/src/main/java/io/legado/app/core/host/readingdiaeta3/`
- Spec `Diaeta3Spec(rooms: Int, courtMm: Int)`；State `Diaeta3State(spec, retreat: Float, cramped: Boolean)`；事件 `Readingdiaeta3Event.SetRooms(n:Int)/SetCourt(mm:Int)/Reset`；Host `ReadingDiaeta3Host`；Stats `Readingdiaeta3Stats`（键 eventTotal/rejectedCount/clampedCount/crampedCount/idempotentCount/successCount）。
- 判据① rooms 钳 [2,10]：ReadingDiaeta3Host.kt:30-33，落地 onSetRooms:115，钳制 :121-122。
- 判据② courtMm 钳 [2000,9000]：ReadingDiaeta3Host.kt:36-39，落地 onSetCourt:149，钳制 :157-158。
- 判据③ retreat = min(1, 房数/10×0.4 + 庭院宽/9000×0.6)，coerceIn [0,1]：recompute:188，折算 :200-203。
- 判据④ courtMm < 3000 判 cramped（3000 不判）：ReadingDiaeta3Host.kt:42，判定 :204。
- 判据⑤ 归一后同规格幂等：onSetRooms:123-126、onSetCourt:159-162。
- 判据⑥ Empty=未设房数；未设房数时 SetCourt 被拒：onSetCourt:154；四态：refreshStage:221，Empty:226。
- 断言基准：10/9000→1.0；2/2000→0.08+0.1333=0.2133（±1e-3）；6/5500→0.24+0.3667=0.6067（±1e-3）；court2800 局、3000 不局。复算：1.0 / 0.213333 / 0.606667，与公式一致，无差异。

## §查重五层（自写脚本 /tmp/w596_gates.sh，仅 12 个显式文件路径，无 glob）
- 层1 文件名查重：12 个 basename 两两不重复。输出：`L1 文件名查重: 12 个 basename，去重后 12（应相等）`。
- 层2 包内顶层声明名查重：三包各自 data class / class / sealed interface / enum class / data object 名无重复。输出：`L2 shelfproscaenium3: 5 个顶层声明，去重后 5` / `L2 inkbonewhite2: 5 个顶层声明，去重后 5` / `L2 readingdiaeta3: 5 个顶层声明，去重后 5`。
- 层3 Stats snapshot 键查重：每包 6 个业务键无重复（eventTotal/rejectedCount/clampedCount/<flag>Count/idempotentCount/successCount）。输出：三包均 `6 个 snapshot 键，去重后 6`。
- 层4 事件子类型名查重：每包 Set* 与 Reset 子类型无重复；Reset 为 data object 不带括号。输出：三包均 `5 个事件子类型，去重后 5；Reset 带括号数=0（应 0）`。
- 层5 Stats 字段名查重：每包 6 个业务字段无重复（另含 companion `val Empty` 基线，不计入业务字段）。输出：三包均 `7 个 Stats 字段，去重后 7`。

## §四闸末行原文（目录级口径，全仓口径留 CI）
- 闸1 禁用依赖/时钟/IO：`GATE1 OK: 无禁用标记`
- 闸2 import 白名单（仅本包自引 / org.junit）：`GATE2 OK: import 全部在白名单内`
- 闸3 测试密度 / @Ignore / 占位断言：`GATE3 OK: 无 @Ignore / 占位断言（A 18、B 20、C 18，均 ≥14）`
- 闸4 跨包 import 隔离：`GATE4 OK: 无跨包 import`

## §二阶三阶影响 · 反例边界 · 认知成本

### 二阶影响
- Host 对外只暴露不可变 State、只读 stats 与 lastMark/stage/reason；壳层无法旁路改值，后续接线只能发事件。
- 新增规格字段时必须三处同步：Spec/State 构造、recompute 折算、Stats.snapshot 键与 Empty 基线，漏一处即编译或断言变红。
- 降级位 degraded 一旦置位由 Reset 才清，与单次事件的 mark 解耦；避免钳制后下一条普通事件把 Degraded 回写 Ready。
- 钳制计数只在成功路径记一次；拒绝 / 幂等路径不重复累加 clampedCount / flagCount / successCount。

### 三阶影响
- 三包类型名带 3/2 是因 v1 包名（shelfproscaenium / inkbonewhite / readingdiaeta）已占；日后若合并 v1/v2，须先核对两套区间与判据差异，不能直接互换 Host。
- 统计键名跨包对齐（仅 flag 后缀不同：narrow/chalky/cramped），壳层打点可按同一模板消费；后续新增 flag 类型需沿用 `<flag>Count` 命名。
- 状态机为同步纯计算，无定时器/回调；若后续接入动画或埋点节流，应放在壳层，不回流 Host。

### 反例与边界（≥3）
1. 阈值端点严格性：narrow/chalky/cramped 均为严格小于或严格大于，边界值（stage=2200、lime=0.86f、court=3000）本身不判 flag；测试各覆盖边界不命中一条。
2. 非有限浮点：B 包石灰比 NaN 与 ±Inf 直接落 Failed，之后事件全部 REJECTED；A/C 入参均为 Int，契约保留 INVALID 枚举但分支不可达（见新发现问题）。
3. 顺序倒置：未设首字段时第二字段 setter 拒绝，不计 successCount，Empty 快照保持；Reset 只清状态，累计统计（eventTotal/clampedCount 等）保留。
4. 钳制双端：越下界钳底、越上界钳顶，两端各有独立测试；钳制计数只在成功路径记一次，拒绝/幂等路径不重复计。
5. 默认值误判：首字段刚设、第二字段仍为默认值时，从属判定回读 false，不拿默认下限值误判 flag（W586 教训，已在 recompute 双守卫实现）。

### 认知成本
- 每包固定四件套路：Spec/State/Event/Mark/Stage 在 Model，Host 持 state/stage/reason/lastMark/stats，Stats 只读快照 + Empty，Test 逐判据断言；读完一件可类推其余两包。
- 阈值与权重集中在 Host 的 private companion object，单点维护；判据编号在 KDoc 与代码常量注释双向锚定。
- 命名口径：事件动宾结构 SetColumns/SetStage 等；Mark 六态固定 PLAIN/CLAMPED/<FLAG>/IDEMPOTENT/REJECTED/INVALID；Stage 四态 Ready/Degraded/Empty/Failed。

## §未验证项
- 编译 + 单测均未实跑，待云端 CI green-next；本单未跑 gradlew/gradle/javac/kotlinc，未取 artifact。
- Stats.snapshot 键尚未与壳层打点联调；Host 与未来 UI 层的接线契约不在本单范围。
- 浮点断言容差 ±1e-3（基准点）/ 1e-6f（一般点），CI 浮点架构一致性未验。

## §交接
- 包路径：core/host/shelfproscaenium3、core/host/inkbonewhite2、core/host/readingdiaeta3；测试同构落在 core/src/test/java 对应目录。
- Host 类名：ShelfProscaenium3Host / Inkbonewhite2Host / ReadingDiaeta3Host；测试类名逐字对应 ShelfProscaenium3HostTest / Inkbonewhite2HostTest / ReadingDiaeta3HostTest。
- CI 绿后按出包链取 artifact、校验签名资源；若 CI 报红，先定位是钳制区间/阈值端点/浮点混算哪一类，最小改动回推。
- 备份：/home/user/host-backup/shelfproscaenium3/、/home/user/host-backup/inkbonewhite2/、/home/user/host-backup/readingdiaeta3/（main 全量）与 *-test/（test 全量），本报告同份备份至 /home/user/host-backup/。

## §新发现问题
- [已规避] A/C 包入参均为 Int，Failed/INVALID 分支在当前契约下不可达；枚举保留是为对齐三包 Mark 契约，不靠死分支凑覆盖，后续若加 Float 入参再启用。
- [已规避] 从属字段判定（narrow/chalky/cramped）依赖第二字段；recompute 在第二字段未设前双守卫回读 false，避免首字段设置瞬间拿默认下限值误判（W586 同类根因）。口径：只在对应 setter 成功后回读，或以首字段已设为前提。
- [已记录] 第二字段 setter 在首字段未设时走 ordering reject；Empty 快照不变，rejectedCount+1。若未来产品要求允许先设第二字段，需显式改契约并补对应测试。
- [已记录] clamped 与 flag 同现时 lastMark 优先级 flag > clamped > plain；降级位独立累计，不依赖最后一条事件 mark。
- [已记录] B 包 fail() 不累计 rejectedCount（对齐 inkpalegreen / W594 参考件）：INVALID 由 lastMark 与 reason 落痕；Failed 之后的事件再走 reject() 累计 rejectedCount。若验收口径要求非法输入也计入 rejectedCount，需显式改契约。
- [观察] 三包 recompute 结构同构（首字段守卫→次字段守卫→加权 min 钳制→从属判定），若后续再扩同构包，可抽公共模板，但当前三包字段口径不同，暂不抽象以免过度设计。

---
域: core/host/{shelfproscaenium3,inkbonewhite2,readingdiaeta3}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W596 | 新建 12 | 测试 56 条 | 判废 0 | 对照组 0
