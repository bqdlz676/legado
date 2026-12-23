# 写码 W598 · 批单 shelfpulvinus2 / inkstoneblue2 / readingcancellus3：垫枕饰 · 石青蓝 · 格栅隔断纯计算

## §范围
- 单号 W598（纯 JVM）｜2026-12-07｜仓库根 legado，分支 wip/q549-q553-20261129。
- 新建 12 个 .kt：三包各 main 3（Model/Host/Stats）+ test 1；测试 57 条（A 18 / B 21 / C 18），每包 ≥14；判废 0，对照组 0。
- 总行数 1680：A 556（Host 248 / Model 72 / Stats 35 / Test 201），B 568（Host 231 / Model 72 / Stats 35 / Test 230），C 556（Host 248 / Model 72 / Stats 35 / Test 201）。
- 只落地 core/host 下三个新目录；未碰 app/src/main、app/src/test、core/a2、core/text/layout、core/bubble、core/chronicle、既有 host 子目录、.gitignore、其他 docs。
- 三包互不 import；依赖仅限 Kotlin 标准库 + org.junit；无 android/androidx/java.io/java.nio/系统时钟/随机/日志/线程。
- 未做任何 git 写命令；未本地编译（禁 gradlew/gradle/javac/kotlinc）；全仓口径留 CI，本单自查为目录级口径。

## §契约（判据 ↔ 文件:行）

### A 包 `core/src/main/java/io/legado/app/core/host/shelfpulvinus2/`
- Spec `Pulvinus2Spec(cushions: Int, bedMm: Int)`；State `Pulvinus2State(spec, pillow: Float, flattened: Boolean)`；事件 `Shelfpulvinus2Event.SetCushions(n:Int)/SetBed(mm:Int)/Reset`；Host `ShelfPulvinus2Host`；Stats `Shelfpulvinus2Stats`（键 eventTotal/rejectedCount/clampedCount/flattenedCount/idempotentCount/successCount）。
- 判据① cushions 钳 [1,8]：ShelfPulvinus2Host.kt:29-32，落地 onSetCushions:114，钳制 :128-129。
- 判据② bedMm 钳 [60,320]：ShelfPulvinus2Host.kt:35-38，落地 onSetBed:152，钳制 :170-171。
- 判据③ pillow = min(1, 垫数/8×0.5 + 床宽/320×0.5)，coerceIn [0,1]：recompute:210，折算 :211-212。
- 判据④ bedMm < 100 判 flattened（100 不判）：ShelfPulvinus2Host.kt:53，判定 :217。
- 判据⑤ 归一后同规格幂等，计 idempotent：onSetCushions:117-120、onSetBed:160-163。
- 判据⑥ Empty=未设垫数；未设垫数时 SetBed 被拒：onSetBed:157；四态 Ready/Degraded/Empty/Failed：refreshStage:219，Empty:224。
- 断言基准：8/320→1.0；1/60→0.0625+0.0938=0.1563（±1e-3）；4/190→0.25+0.2969=0.5469（±1e-3）；bed90 扁、100 不扁。复算：1.0 / 0.15625 / 0.546875，与公式一致，无差异。

### B 包 `core/src/main/java/io/legado/app/core/host/inkstoneblue2/`
- Spec `Stoneblue2Spec(mineral: Int, azuriteRatio: Float)`；State `Stoneblue2State(spec, slate: Float, grainy: Boolean)`；事件 `Inkstoneblue2Event.SetMineral(n:Int)/SetAzurite(v:Float)/Reset`；Host `InkStoneblue2Host`；Stats `Inkstoneblue2Stats`（键 eventTotal/rejectedCount/clampedCount/grainyCount/idempotentCount/successCount）。
- 判据① mineral 钳 [0,20]：InkStoneblue2Host.kt:26-29，落地 onSetMineral:105，钳制 :119-120。
- 判据② azuriteRatio 钳 [0,1]；NaN/±Inf 落 Failed 计 INVALID：InkStoneblue2Host.kt:32-35，onSetAzurite:133，非有限校验 :137-140，钳制 :155-156。
- 判据③ slate = min(1, 矿份/20×0.6 + 石青比×0.4)，coerceIn [0,1]：slateOf:193，折算 :194-195。
- 判据④ azuriteRatio < 0.18f 判 grainy（0.18 不判）：InkStoneblue2Host.kt:38，判定 :201。
- 判据⑤ 归一后同规格幂等：onSetMineral:112-115、onSetAzurite:148-151。
- 判据⑥ Empty=未设矿份；未设矿份时 SetAzurite 被拒：onSetAzurite:142；四态：refreshStage:203，Empty:208；fail:220。
- 断言基准：20/1→1.0；0/0→0.0；10/0.5→0.5（0.3+0.2）；azurite0.15 粒、0.18 不粒。复算：1.0 / 0.0 / 0.5，与公式一致，无差异。

### C 包 `core/src/main/java/io/legado/app/core/host/readingcancellus3/`
- Spec `Cancellus3Spec(bays: Int, screenMm: Int)`；State `Cancellus3State(spec, lattice: Float, opaque: Boolean)`；事件 `Readingcancellus3Event.SetBays(n:Int)/SetScreen(mm:Int)/Reset`；Host `ReadingCancellus3Host`；Stats `Readingcancellus3Stats`（键 eventTotal/rejectedCount/clampedCount/opaqueCount/idempotentCount/successCount）。
- 判据① bays 钳 [3,15]：ReadingCancellus3Host.kt:29-32，落地 onSetBays:114，钳制 :128-129。
- 判据② screenMm 钳 [40,240]：ReadingCancellus3Host.kt:35-38，落地 onSetScreen:152，钳制 :170-171。
- 判据③ lattice = min(1, 开间/15×0.45 + 屏板厚/240×0.55)，coerceIn [0,1]：recompute:210，折算 :211-212。
- 判据④ screenMm > 180 判 opaque（180 不判）：ReadingCancellus3Host.kt:53，判定 :217。
- 判据⑤ 归一后同规格幂等：onSetBays:117-120、onSetScreen:160-163。
- 判据⑥ Empty=未设开间；未设开间时 SetScreen 被拒：onSetScreen:157；四态：refreshStage:219，Empty:224。
- 断言基准：15/240→1.0；3/40→0.09+0.0917=0.1817（±1e-3）；8/130→0.24+0.2979=0.5379（±1e-3）；screen200 滞、180 不滞。复算：1.0 / 0.181667 / 0.537917，与公式一致，无差异。

## §查重五层（自写脚本 /tmp/w598_gates.sh，仅 12 个显式文件路径，无 glob）
- 层1 文件名查重：12 个 basename 两两不重复。输出：`L1 文件名查重: 12 个 basename，去重后 12（应相等）`。
- 层2 包内顶层声明名查重：三包各自 data class / class / sealed interface / enum class / data object 名无重复。输出：`L2 shelfpulvinus2: 5 个顶层声明，去重后 5` / `L2 inkstoneblue2: 5 个顶层声明，去重后 5` / `L2 readingcancellus3: 5 个顶层声明，去重后 5`。
- 层3 Stats snapshot 键查重：每包 6 个业务键无重复（eventTotal/rejectedCount/clampedCount/<flag>Count/idempotentCount/successCount）。输出：三包均 `6 个 snapshot 键，去重后 6`。
- 层4 事件子类型名查重：每包 Set* 与 Reset 子类型无重复；Reset 为 data object 不带括号。输出：三包均 `3 个事件子类型，去重后 3；Reset 带括号数=0（应 0）`。
- 层5 Stats 字段名查重：每包 6 个业务字段无重复（另含 companion `val Empty` 基线，不计入业务字段）。输出：三包均 `6 个 Stats 字段，去重后 6`。

## §四闸末行原文（目录级口径，全仓口径留 CI）
- 闸1 禁用依赖/时钟/IO：`GATE1 OK: 无禁用标记`
- 闸2 import 白名单（仅本包自引 / org.junit / kotlin 标准库）：`GATE2 OK: import 全部在白名单内`
- 闸3 测试密度 / @Ignore / 占位断言：`GATE3 OK: 无 @Ignore / 占位断言（A 18、B 21、C 18，均 ≥14）`
- 闸4 跨包 import 隔离：`GATE4 OK: 无跨包 import`

## §二阶三阶影响 · 反例边界 · 认知成本

### 二阶影响
- Host 对外只暴露不可变 State、只读 stats 与 lastMark/stage/reason；壳层无法旁路改值，后续接线只能发事件。
- 新增规格字段时必须三处同步：Spec/State 构造、recompute 折算、Stats.snapshot 键与 Empty 基线，漏一处即编译或断言变红。
- 降级位 degraded 一旦置位由 Reset 才清，与单次事件的 mark 解耦；避免钳制后下一条普通事件把 Degraded 回写 Ready。
- 钳制计数只在成功路径记一次；拒绝 / 幂等路径不重复累加 clampedCount / flagCount / successCount。

### 三阶影响
- 三包类型名带 2/3 是因 v1 包名（shelfpulvinus / inkstoneblue / readingcancellus）已占；日后若合并 v1/v2，须先核对两套区间与判据差异，不能直接互换 Host。
- 统计键名跨包对齐（仅 flag 后缀不同：flattened/grainy/opaque），壳层打点可按同一模板消费；后续新增 flag 类型需沿用 `<flag>Count` 命名。
- 状态机为同步纯计算，无定时器/回调；若后续接入动画或埋点节流，应放在壳层，不回流 Host。

### 反例与边界（≥3）
1. 阈值端点严格性：flattened/grainy/opaque 均为严格小于或严格大于，边界值（bed=100、azurite=0.18f、screen=180）本身不判 flag；测试各覆盖边界不命中一条。
2. 非有限浮点：B 包石青比 NaN 与 ±Inf 直接落 Failed，之后事件全部 REJECTED；A/C 入参均为 Int，契约保留 INVALID 枚举但分支不可达（见新发现问题）。
3. 顺序倒置：未设首字段时第二字段 setter 拒绝，不计 successCount，Empty 快照保持；Reset 只清状态，累计统计（eventTotal/clampedCount 等）保留。
4. 钳制双端：越下界钳底、越上界钳顶，两端各有独立测试；钳制计数只在成功路径记一次，拒绝/幂等路径不重复计。
5. 默认值误判：首字段刚设、第二字段仍为默认值时，从属判定回读 false，不拿默认下限值误判 flag（W586 教训，已在守卫回读实现）。

### 认知成本
- 每包固定四件套路：Spec/State/Event/Mark/Stage 在 Model，Host 持 state/stage/reason/lastMark/stats，Stats 只读快照 + Empty，Test 逐判据断言；读完一件可类推其余两包。
- 阈值与权重集中在 Host 的 private companion object，单点维护；判据编号在 KDoc 与代码常量注释双向锚定。
- 命名口径：事件动宾结构 SetCushions/SetBed 等；Mark 六态固定 PLAIN/CLAMPED/<FLAG>/IDEMPOTENT/REJECTED/INVALID；Stage 四态 Ready/Degraded/Empty/Failed。

## §未验证项
- 编译 + 单测均未实跑，待云端 CI green-next；本单未跑 gradlew/gradle/javac/kotlinc，未取 artifact。
- Stats.snapshot 键尚未与壳层打点联调；Host 与未来 UI 层的接线契约不在本单范围。
- 浮点断言容差 ±1e-3（基准点）/ 1e-6f（一般点），CI 浮点架构一致性未验。

## §交接
- 包路径：core/host/shelfpulvinus2、core/host/inkstoneblue2、core/host/readingcancellus3；测试同构落在 core/src/test/java 对应目录。
- Host 类名：ShelfPulvinus2Host / InkStoneblue2Host / ReadingCancellus3Host；测试类名逐字对应 ShelfPulvinus2HostTest / InkStoneblue2HostTest / ReadingCancellus3HostTest。
- CI 绿后按出包链取 artifact、校验签名资源；若 CI 报红，先定位是钳制区间/阈值端点/浮点混算哪一类，最小改动回推。
- 备份：/home/user/host-backup/shelfpulvinus2/、/home/user/host-backup/inkstoneblue2/、/home/user/host-backup/readingcancellus3/（main 全量）与 *-test/（test 全量），本报告同份备份至 /home/user/host-backup/。

## §新发现问题
- [已规避] A/C 包入参均为 Int，Failed/INVALID 分支在当前契约下不可达；枚举保留是为对齐三包 Mark 契约，不靠死分支凑覆盖，后续若加 Float 入参再启用。
- [已规避] 从属字段判定（flattened/grainy/opaque）依赖第二字段；判定回读以第二字段已设为守卫，避免首字段设置瞬间拿默认下限值误判（W586 同类根因）。口径：只在对应 setter 成功后回读，或以首字段已设为前提。
- [已记录] 第二字段 setter 在首字段未设时走 ordering reject；Empty 快照不变，rejectedCount+1。若未来产品要求允许先设第二字段，需显式改契约并补对应测试。
- [已记录] clamped 与 flag 同现时 lastMark 优先级 flag > clamped > plain；降级位独立累计，不依赖最后一条事件 mark。
- [已记录] B 包 fail() 不累计 rejectedCount（对齐 inkpalegreen / W594 参考件）：INVALID 由 lastMark 与 reason 落痕；Failed 之后的事件再走 reject() 累计 rejectedCount。若验收口径要求非法输入也计入 rejectedCount，需显式改契约。
- [观察] 三包 recompute 结构同构（首字段守卫→次字段守卫→加权 min 钳制→从属判定），若后续再扩同构包，可抽公共模板，但当前三包字段口径不同，暂不抽象以免过度设计。

---
域: core/host/{shelfpulvinus2,inkstoneblue2,readingcancellus3}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W598 | 新建 12 | 测试 57 条 | 判废 0 | 对照组 0
