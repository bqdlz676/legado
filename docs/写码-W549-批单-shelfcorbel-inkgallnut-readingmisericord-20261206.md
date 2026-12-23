# 写码-W549-批单-shelfcorbel-inkgallnut-readingmisericord-20261206

## §范围
- 派单 W-549：原定新建 12 个纯 JVM 文件（三包 × Model/Host/Stats/Test），三包互不 import，仅用 Kotlin 标准库 + org.junit；禁 android/androidx/java.io/java.nio/系统时钟；每包 ≥11 条 @Test；禁 @Ignore 与占位断言。
- 执行结果：**未动工，0 新建文件**。开工撞名预检命中已提交旧包，按既定红线「有命中立刻停手回报」停手；未写码、未编译、未做 git 写操作、未联网。
- 分支：`wip/q549-q553-20261129`。工作区既有他人改动未触碰。

## §撞名证据（命令 ↔ 原文输出）
- L1 精确路径（git 跟踪索引）：
  - 命令：`git ls-files "core/src/main/java/io/legado/app/core/host/shelfcorbel/*" "core/src/main/java/io/legado/app/core/host/inkgallnut/*" "core/src/main/java/io/legado/app/core/host/readingmisericord/*" "core/src/test/java/io/legado/app/core/host/shelfcorbel/*" "core/src/test/java/io/legado/app/core/host/inkgallnut/*" "core/src/test/java/io/legado/app/core/host/readingmisericord/*"`
  - 输出（4 件，全部属 inkgallnut）：
    - `core/src/main/java/io/legado/app/core/host/inkgallnut/InkgallnutHost.kt`
    - `core/src/main/java/io/legado/app/core/host/inkgallnut/InkgallnutModel.kt`
    - `core/src/main/java/io/legado/app/core/host/inkgallnut/InkgallnutStats.kt`
    - `core/src/test/java/io/legado/app/core/host/inkgallnut/InkgallnutHostTest.kt`
- L2 目录近名扫描：
  - 命令：`ls core/src/main/java/io/legado/app/core/host/ | grep -iE "shelfcorbel|readingmisericord|inkgallnut"`
  - 输出：`inkgallnut`（rc=0）；shelfcorbel、readingmisericord 无近名目录。
- L3 跨包引用：
  - 命令：`grep -rn "host\.inkgallnut\|Inkgallnut\|GallnutSpec\|GallnutState" --include=*.kt core/src app/src | grep -vE "host/inkgallnut/"`
  - 输出：空（rc=1）；旧包自包含，无外部 import。
- L4 历史溯源：
  - 命令：`git log --oneline -3 -- core/src/main/java/io/legado/app/core/host/inkgallnut/`
  - 输出：`81d06dd55 W488: shelfvoussoir/inkgallnut/readingscriptorium 三包12件`。
- L5 报告台账：
  - 命令：`ls docs/ | grep -i "W549\|549"`
  - 输出：仅 `验收-Q549-Q550-独立-2026-11-29.md`；无既有 W549 写码报告。

## §契约差异对照（旧 W488 件 ↔ W549 新单）
- 包 A `shelfcorbel`：路径空闲，无旧件冲突。
- 包 B `inkgallnut`：目录被 W488 旧件占用，两套契约不兼容：
  - 规格：旧 `GallnutSpec(gallNutG: Float, ironSaltRatio: Float)`；新 `GallnutSpec(tanninRatio: Float, ironSaltRatio: Float)`。
  - 状态：旧 `GallnutState(spec, blackness: Float, reddish: Boolean)`；新 `GallnutState(spec, inkBlack: Float, sediment: Boolean)`。
  - 事件：旧 `SetGallnut/SetIron/Reset`；新 `SetTannin/SetIron/Reset`。
  - 钳制区间：旧 gallNutG∈[0,60]、ironSaltRatio∈[0,1]；新 tanninRatio∈[0,1]、ironSaltRatio∈[0,1]。
  - 折算：旧 blackness = min(1, 倍子/60×0.5 + 铁盐×0.5)；新 inkBlack = min(1, 单宁×0.6 + 铁盐×0.4)。
  - 异常闸门：旧 reddish = iron>0.85 且 gall<20（双条件）；新 sediment = iron>0.75（单条件）。
  - Empty 口径：旧未设倍子；新未设单宁。
- 包 C `readingmisericord`：路径空闲，无旧件冲突。
- 同目录同包名并存会触发同包同名重声明：`GallnutSpec`、`GallnutState`、`InkgallnutStats`、`InkgallnutHostTest` 均撞名，无法靠 import 隔离。

## §查重五层
见上 §撞名证据 L1–L5，命令与原文输出逐条在录；本次无新建代码，未做文件内容指纹查重。

## §闸末行
- 未跑闸：本次无新建待闸文件，按负载纪律不跑重脚本；无闸末行原文可贴。
- 禁本地编译：未跑 gradlew/gradle/javac/kotlinc（exit 86 红线遵守）。

## §二阶三阶影响 + 反例边界 + 认知成本
二阶影响：
- 若直接在旧目录覆盖重写：旧测试 18 条断言引用 `SetGallnut`/`blackness`/`reddish`/`InkgallnutMark.REDDISH`，覆盖后旧断言全红；W488 报告 `docs/写码-W488-批单-shelfvoussoir-inkgallnut-readingscriptorium-20261205.md` 口径与代码脱节。
- 若包 B 改新名落地：三包互不 import 约束不受影响，但台账将并存两套「五倍子」语义包（旧泛红 / 新沉淀），后续壳层选型易混。
- 降级/空态口径串味风险：旧件 Empty=未设倍子、新件 Empty=未设单宁；半旧半新混用会导致 Degraded/Empty 判定按错误口径回读。
三阶影响：
- 调度层若继续按主题词循环派名，撞名会反复发生；建议把 `git ls-files` 预检前移到派单层自动拦截。
反例边界（≥3）：
1. 反例：以为「同主题词可复用目录」而把 tannin 塞进 gallNutG 槽位——命名参数须与 data class 字段逐字一致，编译期即不符。
2. 边界：ironSaltRatio 两件都有，但闸门不同（旧双条件 0.85/<20；新单条件 0.75）；复制旧 Host 只改权重会漏掉 sediment 计数路径。
3. 边界：旧件 SetIron 在未设倍子时 reject；新件 SetTannin 才是首设事件，事件顺序约束不同；照搬旧拒入路径会误拒合法首设。
4. 反例：同包不得同名 class/object/enum——新 Stats 若仍名 `InkgallnutStats` 与旧件并存即 redeclare，必须先清旧件或换包，无第三条路。
认知成本：
- 旧件 560 行（Host 260 / Model 72 / Stats 35 / Test 193）含 Mark/Stage 枚举与双闸门泛红逻辑；接手者须先分清 W488 与 W549 两套五倍子契约，否则改断言时易沿用旧口径。处置结论落定后，应在报告或包头 KDoc 标注「取代 / 并存」关系。

## §未验证项
- 三包 12 件 Model/Host/Stats/Test 均未编写；判据①–⑥逐条实现未核验。
- 静态闸（逐文件纯函数驱动）未跑；kotlin-syntax-lint 全仓建表分支已知 rc=124 超时，本次无文件可驱，未跑。
- 单测条数未产生（原定每包 ≥11 条 @Test，禁 @Ignore/占位断言，未落地）。
- 未联网；未做 git 写操作（add/commit/push 均未执行）。

## §交接
- 请调度层二选一后重派：
  1. 包 B 改调度空闲新包名（命名由调度定），包 A/C 可随新单一起动工。
  2. 明确授权废弃 W488 inkgallnut 旧 4 件并覆盖重写；同步处置 W488 报告口径与旧测试，避免红测试残留。
- 包 A `shelfcorbel`、包 C `readingmisericord` 预检空闲，契约在原单已写明，可直接照做。

## §新发现问题
- host 包已 490+，主题词复用撞名风险真实存在；建议派单流程前置自动撞名预检（git ls-files + 目录近名 + 跨包引用三层），把拦截从执行层前移到派单层。

RECEIPT: W549 | 新建 0 | 测试 0 条 | 判废 0 | 对照组 0
