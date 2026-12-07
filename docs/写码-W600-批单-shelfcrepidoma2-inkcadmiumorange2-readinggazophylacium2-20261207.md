# 写码 W600 · 批单 shelfcrepidoma2 / inkcadmiumorange2 / readinggazophylacium2：台基座 · 镉橙 · 宝库纯计算

## §范围
- 单号 W600（纯 JVM）｜2026-12-07｜仓库根 legado，分支 wip/q549-q553-20261129。
- 新建 12 个 .kt：三包各 main 3（Model/Host/Stats）+ test 1；测试 50 条（A 16 / B 18 / C 16），每包 ≥14；判废 0，对照组 0。
- 总行数 1583：A 515（Host 231 / Model 75 / Stats 36 / Test 173），B 553（Host 242 / Model 75 / Stats 39 / Test 197），C 515（Host 231 / Model 75 / Stats 36 / Test 173）。
- 只落地 core/host 下三个新目录；未碰 app/src/main、app/src/test、core/a2、core/text/layout、core/bubble、core/chronicle、既有 800+ host 子目录、.gitignore、其他 docs。
- 三包互不 import；依赖仅限 Kotlin 标准库 + org.junit；无 android/androidx/java.io/java.nio/系统时钟/随机/日志/线程。
- 未做任何 git 写命令；未本地编译（禁 gradlew/gradle/javac/kotlinc）；全仓口径留 CI，本单自查为目录级口径。

## §契约（判据 ↔ 文件:行）

### A 包 `core/src/main/java/io/legado/app/core/host/shelfcrepidoma2/`
- Spec `Crepidoma2Spec(steps: Int, platformMm: Int)`；State `Crepidoma2State(spec, podium: Float, buried: Boolean)`；事件 `Shelfcrepidoma2Event.SetSteps(n:Int)/SetPlatform(mm:Int)/Reset`；Host `ShelfCrepidoma2Host`；Stats `ShelfCrepidoma2Stats`（键 eventTotal/rejectedCount/clampedCount/buriedCount/idempotentCount/successCount）。
- 判据① steps 钳 [1,7]：ShelfCrepidoma2Host.kt:30-33，落地 onSetSteps:112，钳制 coerceIn:113。
- 判据② platformMm 钳 [150,900]：ShelfCrepidoma2Host.kt:36-39，落地 onSetPlatform:146，钳制 coerceIn:153。
- 判据③ podium = min(1, 级数/7×0.45 + 台座宽/900×0.55)，coerceIn [0,1]：recompute:185，折算 :188。
- 判据④ platformMm < 250 判 buried（250 不判）：BURIED_BELOW:42，判定 :189。
- 判据⑤ 归一后同规格幂等，计 idempotent：onSetSteps:115-117、onSetPlatform:155-157。
- 判据⑥ Empty=未设级数；未设级数时 SetPlatform 被拒：onSetPlatform:151；四态 Ready/Degraded/Empty/Failed：refreshStage:206，Empty:210。
- 断言基准：7/900→1.0；1/150→0.156（0.0643+0.0917，±1e-3）；4/525→0.5779（0.2571+0.3208，±1e-3）；platform200 埋、250 不埋。复算：0.155952 / 0.577976 / 1.000000，与公式一致，无差异。

### B 包 `core/src/main/java/io/legado/app/core/host/inkcadmiumorange2/`
- Spec `Cadmiumorange2Spec(charge: Int, cadmiumRatio: Float)`；State `Cadmiumorange2State(spec, fiery: Float, muddy: Boolean)`；事件 `Inkcadmiumorange2Event.SetCharge(n:Int)/SetCadmium(v:Float)/Reset`；Host `InkCadmiumorange2Host`；Stats `InkCadmiumorange2Stats`（键 eventTotal/rejectedCount/invalidCount/clampedCount/muddyCount/idempotentCount/successCount）。
- 判据① charge 钳 [0,18]：InkCadmiumorange2Host.kt:31-34，落地 onSetCharge:110，钳制 coerceIn:111。
- 判据② cadmiumRatio 钳 [0,1]：InkCadmiumorange2Host.kt:37-40；NaN/±Inf 落 Failed 计 INVALID：onSetCadmium:144，非有限校验 :150，钳制 coerceIn:155。
- 判据③ fiery = min(1, 装料/18×0.6 + 镉比×0.4)，coerceIn [0,1]：recompute:189，折算 :192。
- 判据④ cadmiumRatio > 0.87f 判 muddy（0.87 不判）：MUDDY_ABOVE:43，判定 :193。
- 判据⑤ 归一后同规格幂等：onSetCharge:116-118、onSetCadmium:156-159。
- 判据⑥ Empty=未设装料；未设装料时 SetCadmium 被拒：onSetCadmium:148；四态：refreshStage:210，Empty:214；fail:227。
- 断言基准：18/1→1.0；0/0→0.0；9/0.5→0.5（0.3+0.2）；cadmium0.9 浊、0.87 不浊。复算：1.000000 / 0.000000 / 0.500000，与公式一致，无差异。

### C 包 `core/src/main/java/io/legado/app/core/host/readinggazophylacium2/`
- Spec `Gazophylacium2Spec(chests: Int, aisleMm: Int)`；State `Gazophylacium2State(spec, hoard: Float, sealed: Boolean)`；事件 `Readinggazophylacium2Event.SetChests(n:Int)/SetAisle(mm:Int)/Reset`；Host `ReadingGazophylacium2Host`；Stats `ReadingGazophylacium2Stats`（键 eventTotal/rejectedCount/clampedCount/sealedCount/idempotentCount/successCount）。
- 判据① chests 钳 [1,9]：ReadingGazophylacium2Host.kt:30-33，落地 onSetChests:112，钳制 coerceIn:113。
- 判据② aisleMm 钳 [700,2000]：ReadingGazophylacium2Host.kt:36-39，落地 onSetAisle:146，钳制 coerceIn:153。
- 判据③ hoard = min(1, 柜数/9×0.5 + 过道宽/2000×0.5)，coerceIn [0,1]：recompute:185，折算 :188。
- 判据④ aisleMm < 850 判 sealed（850 不判）：SEALED_BELOW:42，判定 :189。
- 判据⑤ 归一后同规格幂等：onSetChests:115-117、onSetAisle:155-157。
- 判据⑥ Empty=未设柜数；未设柜数时 SetAisle 被拒：onSetAisle:151；四态：refreshStage:206，Empty:210。
- 断言基准：9/2000→1.0；1/700→0.2306（0.0556+0.175，±1e-3）；5/1350→0.6153（0.2778+0.3375，±1e-3）；aisle800 封、850 不封。复算：1.000000 / 0.230556 / 0.615278，与公式一致，无差异。

## §查重五层（自写脚本 /tmp/w600_gates.sh，仅 12 个显式文件路径，无 glob）
- 层1 文件名查重：12 个 basename 两两不重复。输出：`L1 文件名查重: 12 个 basename，去重后 12（应相等）`。
- 层2 包内顶层声明名查重：三包各自 data class / class / sealed interface / enum class / data object 名无重复。输出：`L2 shelfcrepidoma2: 7 个顶层声明，去重后 7` / `L2 inkcadmiumorange2: 7 个顶层声明，去重后 7` / `L2 readinggazophylacium2: 7 个顶层声明，去重后 7`。
- 层3 Stats snapshot 键查重：A/C 6 个键、B 7 个键（多 invalidCount），包内无重复。输出：A/C `6 个 snapshot 键，去重后 6`，B `7 个 snapshot 键，去重后 7`。
- 层4 事件子类型名查重：每包 Set* 与 Reset 子类型无重复；Reset 为 data object 不带括号。输出：三包均 `3 个事件子类型，去重后 3；Reset 带括号数=0（应 0）`。
- 层5 Stats 字段名查重：A/C 6 个字段、B 7 个字段，包内无重复。输出：A/C `6 个 Stats 字段，去重后 6`，B `7 个 Stats 字段，去重后 7`。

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
- 钳制计数只在成功路径记一次；拒绝 / 幂等路径不重复累加 clampedCount / flagCount / successCount。

### 三阶影响
- 三包类型名带 2 是因 v1 包名（shelfcrepidoma / inkcadmiumorange / readinggazophylacium）已占；日后若合并 v1/v2，须先核对两套区间与判据差异，不能直接互换 Host。
- 统计键名跨包对齐（仅 flag 后缀不同：buried/muddy/sealed），壳层打点可按同一模板消费；后续新增 flag 类型需沿用 `<flag>Count` 命名。
- 状态机为同步纯计算，无定时器/回调；若后续接入动画或埋点节流，应放在壳层，不回流 Host。

### 反例与边界（≥3）
1. 阈值端点严格性：buried/muddy/sealed 均为严格小于或严格大于，边界值（platform=250、cadmium=0.87f、aisle=850）本身不判 flag；测试各覆盖边界不命中一条。
2. 非有限浮点：B 包镉比 NaN 与 ±Inf 直接落 Failed，之后事件全部 REJECTED；A/C 入参均为 Int，契约保留 INVALID 枚举但分支不可达（见新发现问题）。
3. 顺序倒置：未设首字段时第二字段 setter 拒绝，不计 successCount，Empty 快照保持；Reset 只清状态，累计统计（eventTotal/clampedCount 等）保留。
4. 钳制双端：越下界钳底、越上界钳顶，两端各有独立测试；钳制计数只在成功路径记一次，拒绝/幂等路径不重复计。
5. 默认值误判：首字段刚设、第二字段仍为默认值时，从属判定回读 false，不拿默认下限值误判 flag（W586 教训，已在 recompute 双守卫实现）。

### 认知成本
- 每包固定四件套路：Spec/State/Event/Mark/Stage 在 Model，Host 持 state/stage/reason/lastMark/stats，Stats 只读快照 + Empty，Test 逐判据断言；读完一件可类推其余两包。
- 阈值与权重集中在 Host 的 private companion object，单点维护；判据编号在 KDoc 与代码常量注释双向锚定。
- 命名口径：事件动宾结构 SetSteps/SetPlatform 等；Mark 六态固定 PLAIN/CLAMPED/<FLAG>/IDEMPOTENT/REJECTED/INVALID；Stage 四态 Ready/Degraded/Empty/Failed。

## §未验证项
- 编译 + 单测均未实跑，待云端 CI green-next；本单未跑 gradlew/gradle/javac/kotlinc，未取 artifact。
- Stats.snapshot 键尚未与壳层打点联调；Host 与未来 UI 层的接线契约不在本单范围。
- 浮点断言容差 ±1e-3（基准点）/ 1e-6f（一般点），CI 浮点架构一致性未验。

## §交接
- 包路径：core/host/shelfcrepidoma2、core/host/inkcadmiumorange2、core/host/readinggazophylacium2；测试同构落在 core/src/test/java 对应目录。
- Host 类名：ShelfCrepidoma2Host / InkCadmiumorange2Host / ReadingGazophylacium2Host；测试类名逐字对应 ShelfCrepidoma2HostTest / InkCadmiumorange2HostTest / ReadingGazophylacium2HostTest。
- CI 绿后按出包链取 artifact、校验签名资源；若 CI 报红，先定位是钳制区间/阈值端点/浮点混算哪一类，最小改动回推。
- 备份：/home/user/host-backup/shelfcrepidoma2/、/home/user/host-backup/inkcadmiumorange2/、/home/user/host-backup/readinggazophylacium2/（main 全量）与同名 test 全量，本报告同份备份至 /home/user/host-backup/。

## §新发现问题
- [已规避] A/C 包入参均为 Int，Failed/INVALID 分支在当前契约下不可达；枚举保留是为对齐三包 Mark 契约，不靠死分支凑覆盖，后续若加 Float 入参再启用。
- [已规避] 从属字段判定（buried/muddy/sealed）依赖第二字段；recompute 在第二字段未设前双守卫回读 false，避免首字段设置瞬间拿默认下限值误判（W586 同类根因）。口径：只在对应 setter 成功后回读，或以首字段已设为前提。
- [已记录] 第二字段 setter 在首字段未设时走 ordering reject；Empty 快照不变，rejectedCount+1。若未来产品要求允许先设第二字段，需显式改契约并补对应测试。
- [已记录] clamped 与 flag 同现时 lastMark 优先级 flag > clamped > plain；降级位独立累计，不依赖最后一条事件 mark。
- [已记录] B 包 fail() 不累计 rejectedCount（对齐 inkpalegreen 参考件）：INVALID 由 lastMark 与 reason 落痕；Failed 之后的事件再走 reject() 累计 rejectedCount。若验收口径要求非法输入也计入 rejectedCount，需显式改契约。
- [观察] 三包 recompute 结构同构（首字段守卫→次字段守卫→加权 min 钳制→从属判定），若后续再扩同构包，可抽公共模板，但当前三包字段口径不同，暂不抽象以免过度设计。

---
域: core/host/{shelfcrepidoma2,inkcadmiumorange2,readinggazophylacium2}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W600 | 新建 12 | 测试 50 条 | 判废 0 | 对照组 0
