# 写码 W591 · 批单 shelfgorge2 / inkburntsienna3 / readingxystus3：凹槽刻痕 · 熟赭 · 园径柱廊纯计算

## §范围
- 单号 W591（纯 JVM）｜2026-12-07｜仓库根 legado，分支 wip/q549-q553-20261129。
- 新建 12 个 .kt：三包各 main 3（Model/Host/Stats）+ test 1；测试 50 条（A 16 / B 18 / C 16），每包 ≥14；判废 0，对照组 0。
- 只落地 core/host 下三个新目录；未碰 app/src/main、app/src/test、core/a2、core/text/layout、core/bubble、core/chronicle、既有 800+ host 子目录、.gitignore、其他 docs。
- 三包互不 import；依赖仅限 Kotlin 标准库 + org.junit；无 android/androidx/java.io/java.nio/系统时钟/随机/日志/线程。
- 未做任何 git 写命令；未本地编译（禁 gradlew/gradle/javac/kotlinc）；全仓口径留 CI，本单自查为目录级口径。

## §契约（判据 ↔ 文件:行）

### A 包 `core/src/main/java/io/legado/app/core/host/shelfgorge2/`
- Spec `Gorge2Spec(grooveMm: Int, depthMm: Int)`；State `Gorge2State(spec, incision: Float, shallow: Boolean)`；事件 `Shelfgorge2Event.SetGroove(mm:Int)/SetDepth(mm:Int)/Reset`；Host `ShelfGorge2Host`；Stats `Shelfgorge2Stats`（键 eventTotal/rejectedCount/clampedCount/shallowCount/idempotentCount/successCount）。
- 判据① grooveMm 钳 [3,40]：Shelfgorge2Host.kt:26-29，落地 onSetGroove:111。
- 判据② depthMm 钳 [2,30]：Shelfgorge2Host.kt:32-35，落地 onSetDepth:145。
- 判据③ incision = min(1, 槽宽/40×0.5 + 槽深/30×0.5)，coerceIn [0,1]：Shelfgorge2Host.kt:184-199。
- 判据④ depthMm < 8 判 shallow（8 不判）：Shelfgorge2Host.kt:38,200。
- 判据⑤ 归一后同规格幂等，计 idempotent：onSetGroove:117-122、onSetDepth:157-162。
- 判据⑥ Empty=未设槽宽；未设槽宽时 SetDepth 被拒：onSetDepth:150-151；四态 Ready/Degraded/Empty/Failed：refreshStage:219-225。
- 断言基准：40/30→1.0；3/2→0.0708（0.0375+0.0333，±1e-3）；20/16→0.5167（0.25+0.2667，±1e-3）；depth7 浅、8 不浅。复算与公式一致，无差异。

### B 包 `core/src/main/java/io/legado/app/core/host/inkburntsienna3/`
- Spec `Burntsienna3Spec(sinter: Int, ironRatio: Float)`；State `Burntsienna3State(spec, russet: Float, chalky: Boolean)`；事件 `Inkburntsienna3Event.SetSinter(n:Int)/SetIron(v:Float)/Reset`；Host `InkBurntsienna3Host`；Stats `Inkburntsienna3Stats`（键 eventTotal/rejectedCount/clampedCount/chalkyCount/idempotentCount/successCount）。
- 判据① sinter 钳 [0,15]：InkBurntsienna3Host.kt:26-29，落地 onSetSinter:108。
- 判据② ironRatio 钳 [0,1]：InkBurntsienna3Host.kt:32-35；NaN/Inf 落 Failed 计 INVALID：onSetIron:145-148。
- 判据③ russet = min(1, 烧结/15×0.6 + 铁比×0.4)，coerceIn [0,1]：InkBurntsienna3Host.kt:185-200。
- 判据④ ironRatio < 0.25f 判 chalky（0.25 不判）：InkBurntsienna3Host.kt:38,201。
- 判据⑤ 归一后同规格幂等：onSetSinter:115-120、onSetIron:160-165。
- 判据⑥ Empty=未设烧结；未设烧结时 SetIron 被拒：onSetIron:151-152；四态：refreshStage:220-226。
- 断言基准：15/1→1.0；0/0→0.0；9/0.5→0.56（0.36+0.2）；iron0.2 粉、0.25 不粉。复算与公式一致，无差异。

### C 包 `core/src/main/java/io/legado/app/core/host/readingxystus3/`
- Spec `Xystus3Spec(beds: Int, walkMm: Int)`；State `Xystus3State(spec, promenade: Float, narrow: Boolean)`；事件 `Readingxystus3Event.SetBeds(n:Int)/SetWalk(mm:Int)/Reset`；Host `ReadingXystus3Host`；Stats `Readingxystus3Stats`（键 eventTotal/rejectedCount/clampedCount/narrowCount/idempotentCount/successCount）。
- 判据① beds 钳 [1,12]：ReadingXystus3Host.kt:26-29，落地 onSetBeds:111。
- 判据② walkMm 钳 [800,3200]：ReadingXystus3Host.kt:32-35，落地 onSetWalk:145。
- 判据③ promenade = min(1, 花坛/12×0.4 + 步道/3200×0.6)，coerceIn [0,1]：ReadingXystus3Host.kt:184-199。
- 判据④ walkMm < 1200 判 narrow（1200 不判）：ReadingXystus3Host.kt:38,200。
- 判据⑤ 归一后同规格幂等：onSetBeds:117-122、onSetWalk:157-162。
- 判据⑥ Empty=未设花坛；未设花坛时 SetWalk 被拒：onSetWalk:150-151；四态：refreshStage:219-225。
- 断言基准：12/3200→1.0；1/800→0.1833（0.0333+0.15，±1e-3）；6/2000→0.575（0.2+0.375）；walk1100 窄、1200 不窄。复算与公式一致，无差异。

## §查重五层（自写脚本 /tmp/w591_gates.sh，仅 12 个显式文件路径，无 glob）
- 层1 文件名查重：12 个 basename 两两不重复。
- 层2 包内顶层声明名查重：三包各自 data class / class / sealed interface / enum class / data object 名无重复。
- 层3 Stats snapshot 键查重：每包 6 个键无重复（eventTotal/rejectedCount/clampedCount/<flag>Count/idempotentCount/successCount）。
- 层4 事件子类型名查重：每包 Set* 与 Reset 子类型无重复；Reset 为 data object 不带括号。
- 层5 Stats 字段名查重：每包 6 个字段无重复。

## §四闸末行原文（目录级口径，全仓口径留 CI）
- 闸1 禁用依赖/时钟/IO：`GATE1 OK: 无禁用标记`
- 闸2 import 白名单（仅本包自引 / org.junit）：`GATE2 OK: import 全部在白名单内`
- 闸3 测试密度 / @Ignore / 占位断言：`GATE3 OK: 无 @Ignore / 占位断言`（A 16、B 18、C 16，均 ≥14）
- 闸4 跨包 import 隔离：`GATE4 OK: 无跨包 import`

## §二阶三阶影响 · 反例边界 · 认知成本

### 二阶影响
- Host 对外只暴露不可变 State、只读 stats 与 lastMark/stage/reason；壳层无法旁路改值，后续接线只能发事件。
- 新增规格字段时必须三处同步：Spec/State 构造、recompute 折算、Stats.snapshot 键与 Empty 基线，漏一处即编译或断言变红。
- 降级位 degraded 一旦置位由 Reset 才清，与单次事件的 mark 解耦；避免钳制后下一条普通事件把 Degraded 回写 Ready。

### 三阶影响
- 三包类型名带 2/3 是因 v1 包名（shelfgorge/inkburntsienna/readingxystus）已占；日后若合并 v1/v2，须先核对两套区间与判据差异，不能直接互换 Host。
- 统计键名跨包对齐（仅 flag 后缀不同），壳层打点可按同一模板消费；后续新增 flag 类型需沿用 `<flag>Count` 命名。
- 状态机为同步纯计算，无定时器/回调；若后续接入动画或埋点节流，应放在壳层，不回流 Host。

### 反例与边界（≥3）
1. 阈值端点严格性：shallow/chalky/narrow 均为严格小于，边界值（depth=8、iron=0.25f、walk=1200）本身不判 flag；测试各覆盖边界不命中一条。
2. 非有限浮点：B 包铁比 NaN 与 ±Inf 直接落 Failed，之后事件全部 REJECTED；A/C 入参均为 Int，契约保留 INVALID 枚举但分支不可达（见新发现问题）。
3. 顺序倒置：未设首字段时第二字段 setter 拒绝，不计 successCount，Empty 快照保持；Reset 只清状态，累计统计（eventTotal/clampedCount 等）保留。
4. 钳制双端：越下界钳底、越上界钳顶，两端各有独立测试；钳制计数只在成功路径记一次，拒绝/幂等路径不重复计。
5. 默认值误判：首字段刚设、第二字段仍为默认值时，从属判定回读 false，不拿 0 值误判 flag（W586 教训，已在 recompute 双守卫实现）。

### 认知成本
- 每包固定四件套路：Spec/State/Event/Mark/Stage 在 Model，Host 持 state/stage/reason/lastMark/stats，Stats 只读快照 + Empty，Test 逐判据断言；读完一件可类推其余两包。
- 阈值与权重集中在 Host 的 private companion object，单点维护；判据编号在 KDoc 与代码常量注释双向锚定。
- 命名口径：事件动宾结构 SetGroove/SetDepth 等；Mark 六态固定 PLAIN/CLAMPED/<FLAG>/IDEMPOTENT/REJECTED/INVALID；Stage 四态 Ready/Degraded/Empty/Failed。

## §未验证项
- 编译 + 单测均未实跑，待云端 CI green-next；本单未跑 gradlew/gradle/javac/kotlinc，未取 artifact。
- Stats.snapshot 键尚未与壳层打点联调；Host 与未来 UI 层的接线契约不在本单范围。
- 浮点断言容差 ±1e-3（基准点）/ 1e-6f（一般点），CI 浮点架构一致性未验。

## §交接
- 包路径：core/host/shelfgorge2、core/host/inkburntsienna3、core/host/readingxystus3；测试同构落在 core/src/test/java 对应目录。
- Host 类名：ShelfGorge2Host / InkBurntsienna3Host / ReadingXystus3Host；测试类名逐字对应 ShelfGorge2HostTest / InkBurntsienna3HostTest / ReadingXystus3HostTest。
- CI 绿后按出包链取 artifact、校验签名资源；若 CI 报红，先定位是钳制区间/阈值端点/浮点混算哪一类，最小改动回推。
- 备份：/home/user/host-backup/shelfgorge2/、/home/user/host-backup/inkburntsienna3/、/home/user/host-backup/readingxystus3/（main+test 全量），本报告同份备份至 /home/user/host-backup/。

## §新发现问题
- [已规避] A/C 包入参均为 Int，Failed/INVALID 分支在当前契约下不可达；枚举保留是为对齐三包 Mark 契约，不靠死分支凑覆盖，后续若加 Float 入参再启用。
- [已规避] 从属字段判定（shallow/chalky/narrow）依赖第二字段；recompute 在第二字段未设前双守卫回读 false，避免首字段设置瞬间拿默认 0 值误判（W586 同类根因）。
- [已记录] 第二字段 setter 在首字段未设时走 ordering reject；Empty 快照不变，rejectedCount+1。若未来产品要求允许先设第二字段，需显式改契约并补对应测试。
- [已记录] clamped 与 flag 同现时 lastMark 优先级 flag > clamped > plain；降级位独立累计，不依赖最后一条事件 mark。
- [观察] 三包 recompute 结构同构（首字段守卫→次字段守卫→加权 min 钳制→从属判定），若后续再扩同构包，可抽公共模板，但当前三包字段口径不同，暂不抽象以免过度设计。

---
域: core/host/{shelfgorge2,inkburntsienna3,readingxystus3}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W591 | 新建 12 | 测试 50 条 | 判废 0 | 对照组 0
