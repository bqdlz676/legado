# 写码 W593 · 批单 shelfgorge3 / inksmaltblue2 / readingbasilica2：刻槽饰 · 钴玻璃蓝 · 巴西利卡纯计算

## §范围
- 单号 W593（纯 JVM）｜2026-12-07｜仓库根 legado，分支 wip/q549-q553-20261129。
- 新建 12 个 .kt：三包各 main 3（Model/Host/Stats）+ test 1；测试 50 条（A 16 / B 18 / C 16），每包 ≥14；判废 0，对照组 0。
- 只落地 core/host 下三个新目录；未碰 app/src/main、app/src/test、core/a2、core/text/layout、core/bubble、core/chronicle、既有 800+ host 子目录、.gitignore、其他 docs。
- 三包互不 import；依赖仅限 Kotlin 标准库 + org.junit；无 android/androidx/java.io/java.nio/系统时钟/随机/日志/线程。
- 未做任何 git 写命令；未本地编译（禁 gradlew/gradle/javac/kotlinc）；全仓口径留 CI，本单自查为目录级口径。

## §契约（判据 ↔ 文件:行）

### A 包 `core/src/main/java/io/legado/app/core/host/shelfgorge3/`
- Spec `Gorge3Spec(flutes: Int, sweepMm: Int)`；State `Gorge3State(spec, carve: Float, blunt: Boolean)`；事件 `Shelfgorge3Event.SetFlutes(n:Int)/SetSweep(mm:Int)/Reset`；Host `ShelfGorge3Host`；Stats `Shelfgorge3Stats`（键 eventTotal/rejectedCount/clampedCount/bluntCount/idempotentCount/successCount）。
- 判据① flutes 钳 [2,12]：Shelfgorge3Host.kt:26-29，落地 onSetFlutes:111，钳制 :115-116。
- 判据② sweepMm 钳 [8,80]：Shelfgorge3Host.kt:32-35，落地 onSetSweep:145，钳制 :153-154。
- 判据③ carve = min(1, 槽数/12×0.5 + 扫掠/80×0.5)，coerceIn [0,1]：recompute:184，折算 :199。
- 判据④ sweepMm < 20 判 blunt（20 不判）：Shelfgorge3Host.kt:38，判定 :200。
- 判据⑤ 归一后同规格幂等，计 idempotent：onSetFlutes:118-119、onSetSweep:156-157。
- 判据⑥ Empty=未设槽数；未设槽数时 SetSweep 被拒：onSetSweep:150；四态 Ready/Degraded/Empty/Failed：refreshStage:217，Empty:222。
- 断言基准：12/80→1.0；2/8→0.1333（0.0833+0.05，±1e-3）；7/44→0.5667（0.2917+0.275，±1e-3）；sweep15 钝、20 不钝。复算：0.133333 / 0.566667，与公式一致，无差异。

### B 包 `core/src/main/java/io/legado/app/core/host/inksmaltblue2/`
- Spec `Smaltblue2Spec(mill: Int, cobaltRatio: Float)`；State `Smaltblue2State(spec, vitreous: Float, gritty: Boolean)`；事件 `Inksmaltblue2Event.SetMill(n:Int)/SetCobalt(v:Float)/Reset`；Host `InkSmaltblue2Host`；Stats `Inksmaltblue2Stats`（键 eventTotal/rejectedCount/clampedCount/grittyCount/idempotentCount/successCount）。
- 判据① mill 钳 [0,24]：Inksmaltblue2Host.kt:26-29，落地 onSetMill:108，钳制 :112-113。
- 判据② cobaltRatio 钳 [0,1]：Inksmaltblue2Host.kt:32-35；NaN/Inf 落 Failed 计 INVALID：onSetCobalt:142，非有限校验 :146，钳制 :154-155。
- 判据③ vitreous = min(1, 研磨/24×0.65 + 钴比×0.35)，coerceIn [0,1]：recompute:185，折算 :200。
- 判据④ cobaltRatio > 0.85f 判 gritty（0.85 不判）：Inksmaltblue2Host.kt:38，判定 :201。
- 判据⑤ 归一后同规格幂等：onSetMill:115-116、onSetCobalt:157-158。
- 判据⑥ Empty=未设研磨；未设研磨时 SetCobalt 被拒：onSetCobalt:151；四态：refreshStage:218，Empty:223；fail:235。
- 断言基准：24/1→1.0；0/0→0.0；12/0.5→0.5（0.325+0.175）；cobalt0.9 粗、0.85 不粗。复算：0.5，与公式一致，无差异。

### C 包 `core/src/main/java/io/legado/app/core/host/readingbasilica2/`
- Spec `Basilica2Spec(naves: Int, spanMm: Int)`；State `Basilica2State(spec, grandeur: Float, squat: Boolean)`；事件 `Readingbasilica2Event.SetNaves(n:Int)/SetSpan(mm:Int)/Reset`；Host `ReadingBasilica2Host`；Stats `Readingbasilica2Stats`（键 eventTotal/rejectedCount/clampedCount/squatCount/idempotentCount/successCount）。
- 判据① naves 钳 [1,5]：Readingbasilica2Host.kt:26-29，落地 onSetNaves:111，钳制 :115-116。
- 判据② spanMm 钳 [6000,24000]：Readingbasilica2Host.kt:32-35，落地 onSetSpan:145，钳制 :153-154。
- 判据③ grandeur = min(1, 殿身/5×0.35 + 跨度/24000×0.65)，coerceIn [0,1]：recompute:184，折算 :199。
- 判据④ spanMm < 9000 判 squat（9000 不判）：Readingbasilica2Host.kt:38，判定 :200。
- 判据⑤ 归一后同规格幂等：onSetNaves:118-119、onSetSpan:156-157。
- 判据⑥ Empty=未设殿身；未设殿身时 SetSpan 被拒：onSetSpan:150；四态：refreshStage:217，Empty:222。
- 断言基准：5/24000→1.0；1/6000→0.2325（0.07+0.1625，±1e-3）；3/15000→0.6163（0.21+0.4063，±1e-3）；span8000 矮、9000 不矮。复算：0.2325 / 0.61625，与公式一致，无差异。

## §查重五层（自写脚本 /tmp/w593_gates.sh，仅 12 个显式文件路径，无 glob）
- 层1 文件名查重：12 个 basename 两两不重复。
- 层2 包内顶层声明名查重：三包各自 data class / class / sealed interface / enum class / data object 名无重复。
- 层3 Stats snapshot 键查重：每包 6 个键无重复（eventTotal/rejectedCount/clampedCount/<flag>Count/idempotentCount/successCount）。
- 层4 事件子类型名查重：每包 Set* 与 Reset 子类型无重复；Reset 为 data object 不带括号。
- 层5 Stats 字段名查重：每包 6 个字段无重复。

## §四闸末行原文（目录级口径，全仓口径留 CI）
- 闸1 禁用依赖/时钟/IO：`GATE1 OK: 无禁用标记`
- 闸2 import 白名单（仅本包自引 / org.junit）：`GATE2 OK: import 全部在白名单内`
- 闸3 测试密度 / @Ignore / 占位断言：`GATE3 OK: 无 @Ignore / 占位断言（A 16、B 18、C 16，均 ≥14）`
- 闸4 跨包 import 隔离：`GATE4 OK: 无跨包 import`

## §二阶三阶影响 · 反例边界 · 认知成本

### 二阶影响
- Host 对外只暴露不可变 State、只读 stats 与 lastMark/stage/reason；壳层无法旁路改值，后续接线只能发事件。
- 新增规格字段时必须三处同步：Spec/State 构造、recompute 折算、Stats.snapshot 键与 Empty 基线，漏一处即编译或断言变红。
- 降级位 degraded 一旦置位由 Reset 才清，与单次事件的 mark 解耦；避免钳制后下一条普通事件把 Degraded 回写 Ready。

### 三阶影响
- 三包类型名带 2/3 是因 v1 包名（shelfgorge/inksmaltblue/readingbasilica）已占；日后若合并 v1/v2，须先核对两套区间与判据差异，不能直接互换 Host。
- 统计键名跨包对齐（仅 flag 后缀不同），壳层打点可按同一模板消费；后续新增 flag 类型需沿用 `<flag>Count` 命名。
- 状态机为同步纯计算，无定时器/回调；若后续接入动画或埋点节流，应放在壳层，不回流 Host。

### 反例与边界（≥3）
1. 阈值端点严格性：blunt/gritty/squat 均为严格小于或严格大于，边界值（sweep=20、cobalt=0.85f、span=9000）本身不判 flag；测试各覆盖边界不命中一条。
2. 非有限浮点：B 包钴比 NaN 与 ±Inf 直接落 Failed，之后事件全部 REJECTED；A/C 入参均为 Int，契约保留 INVALID 枚举但分支不可达（见新发现问题）。
3. 顺序倒置：未设首字段时第二字段 setter 拒绝，不计 successCount，Empty 快照保持；Reset 只清状态，累计统计（eventTotal/clampedCount 等）保留。
4. 钳制双端：越下界钳底、越上界钳顶，两端各有独立测试；钳制计数只在成功路径记一次，拒绝/幂等路径不重复计。
5. 默认值误判：首字段刚设、第二字段仍为默认值时，从属判定回读 false，不拿 0 值误判 flag（W586 教训，已在 recompute 双守卫实现）。

### 认知成本
- 每包固定四件套路：Spec/State/Event/Mark/Stage 在 Model，Host 持 state/stage/reason/lastMark/stats，Stats 只读快照 + Empty，Test 逐判据断言；读完一件可类推其余两包。
- 阈值与权重集中在 Host 的 private companion object，单点维护；判据编号在 KDoc 与代码常量注释双向锚定。
- 命名口径：事件动宾结构 SetFlutes/SetSweep 等；Mark 六态固定 PLAIN/CLAMPED/<FLAG>/IDEMPOTENT/REJECTED/INVALID；Stage 四态 Ready/Degraded/Empty/Failed。

## §未验证项
- 编译 + 单测均未实跑，待云端 CI green-next；本单未跑 gradlew/gradle/javac/kotlinc，未取 artifact。
- Stats.snapshot 键尚未与壳层打点联调；Host 与未来 UI 层的接线契约不在本单范围。
- 浮点断言容差 ±1e-3（基准点）/ 1e-6f（一般点），CI 浮点架构一致性未验。

## §交接
- 包路径：core/host/shelfgorge3、core/host/inksmaltblue2、core/host/readingbasilica2；测试同构落在 core/src/test/java 对应目录。
- Host 类名：ShelfGorge3Host / InkSmaltblue2Host / ReadingBasilica2Host；测试类名逐字对应 ShelfGorge3HostTest / InkSmaltblue2HostTest / ReadingBasilica2HostTest。
- CI 绿后按出包链取 artifact、校验签名资源；若 CI 报红，先定位是钳制区间/阈值端点/浮点混算哪一类，最小改动回推。
- 备份：/home/user/host-backup/shelfgorge3/、/home/user/host-backup/inksmaltblue2/、/home/user/host-backup/readingbasilica2/（main+test 全量），本报告同份备份至 /home/user/host-backup/。

## §新发现问题
- [已规避] A/C 包入参均为 Int，Failed/INVALID 分支在当前契约下不可达；枚举保留是为对齐三包 Mark 契约，不靠死分支凑覆盖，后续若加 Float 入参再启用。
- [已规避] 从属字段判定（blunt/gritty/squat）依赖第二字段；recompute 在第二字段未设前双守卫回读 false，避免首字段设置瞬间拿默认 0 值误判（W586 同类根因）。口径：只在对应 setter 成功后回读，或以首字段已设为前提。
- [已记录] 第二字段 setter 在首字段未设时走 ordering reject；Empty 快照不变，rejectedCount+1。若未来产品要求允许先设第二字段，需显式改契约并补对应测试。
- [已记录] clamped 与 flag 同现时 lastMark 优先级 flag > clamped > plain；降级位独立累计，不依赖最后一条事件 mark。
- [观察] 三包 recompute 结构同构（首字段守卫→次字段守卫→加权 min 钳制→从属判定），若后续再扩同构包，可抽公共模板，但当前三包字段口径不同，暂不抽象以免过度设计。

---
域: core/host/{shelfgorge3,inksmaltblue2,readingbasilica2}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W593 | 新建 12 | 测试 50 条 | 判废 0 | 对照组 0
