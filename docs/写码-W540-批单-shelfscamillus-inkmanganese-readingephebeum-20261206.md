# 写码单 W540 批单 · shelfscamillus / inkmanganese / readingephebeum

> 补写说明：本报告由第 18 轮（2026-12-06）主控补写。原单子代理在换棒时被打断，代码已落盘、报告未写；本报告只按落盘代码与派单契约逐条对照，不改代码、不改契约。
> 入库提交：`70cf69731`。

## 1. 范围

三包各四件，共 12 个 `.kt`，三包互不 import，零平台依赖。

- `core/src/main/java/io/legado/app/core/host/shelfscamillus/` 359 行 · Test 189 行 / 17 测
- `core/src/main/java/io/legado/app/core/host/inkmanganese/` 352 行 · Test 180 行 / 16 测
- `core/src/main/java/io/legado/app/core/host/readingephebeum/` 351 行 · Test 170 行 / 15 测

## 2. 契约（判据 ↔ 文件:行）

### 包 A `shelfscamillus`（凹线 scamillus：channelWidthMm / setBackMm → steadiness，退距 > 22 判偏心）

- ① channelWidthMm 钳 [1,45]：`ShelfscamillusHost.kt:21`/`:24`
- ② setBackMm 钳 [0,30]：`:30`/`:33`
- ③ steadiness = min(1, w/45×0.5 + (30−s)/30×0.5)：`:27` WIDTH_BASE、`:36` SETBACK_BASE、`:39` WIDTH_WEIGHT=0.5f、`:42` SETBACK_WEIGHT=0.5f、`:45` STEADINESS_MAX、`:197` `recomputeSteadiness()`
- ④ setBack > 22 判 eccentric：`:48` ECCENTRIC_GATE=22f、`:137`/`:177` 两处置位（各自守幂等路径，避免双计）
- ⑤ 同 w+s 幂等 / ⑥ 四态：见 Host 分发与 `refreshStage`

### 包 B `inkmanganese`（锰黑 manganese：oreRatio / bakeStep → coolBlack，焙次 ≥ 8 判结块）

- ① oreRatio 钳 [0,1]：`InkmanganeseHost.kt:21`/`:24`
- ② bakeStep 钳 [0,9]：`:27`/`:30`
- ③ coolBlack = min(1, ore×0.7 + bake/9×0.3)：`:33` BAKE_BASE、`:36` ORE_WEIGHT=0.7f、`:39` BAKE_WEIGHT=0.3f、`:42` COOLBLACK_MAX、`:190` `recomputeCoolBlack()`
- ④ bake ≥ 8 判 caked：`:45` CAKE_GATE=8、`:134`/`:170` 置位
- ⑤ 同 ore+bake 幂等 / ⑥ 四态：Reset 清标记 `:202`

### 包 C `readingephebeum`（习艺所 ephebeum：stations / drillRounds → intensity，演练 > 16 判超载）

- ① stations 钳 [1,48]：`ReadingephebeumHost.kt:21`/`:24`
- ② drillRounds 钳 [0,20]：`:30`/`:33`
- ③ intensity = min(1, st/48×0.45 + drill/20×0.55)：`:27` STATION_BASE、`:36` DRILL_BASE、`:39` STATION_WEIGHT=0.45f、`:42` DRILL_WEIGHT=0.55f、`:45` INTENSITY_MAX、`:189` `recomputeIntensity()`
- ④ drill > 16 判 overloaded：`:48` OVERLOAD_GATE=16、`:133`/`:169` 置位
- ⑤ 同 st+drill 幂等 / ⑥ 四态：见 `refreshStage`

## 3. 查重五层

- 目录名：`ls core/src/main/java/io/legado/app/core/host | grep -E '^(shelfscamillus|inkmanganese|readingephebeum)$'` 各仅本包。
- 类名 / 符号：`grep -rl "class \(ShelfscamillusHost\|InkmanganeseHost\|ReadingephebeumHost\)" core/src` 仅本包。
- 跟踪面：`git ls-files` 各 4 条。
- 远端：入库前 `git ls-tree -r origin/... | grep` 为空。

## 4. 闸（补写时实跑）

- 语法闸逐文件过 12 件；行预算只报不拦，主线 351–359 行，未越 600 档。
- 纯净度 grep（android/androidx/java.io/java.nio/系统时钟）三包全 0。

## 5. 二阶三阶影响 / 反例边界 / 认知成本

- 二阶：三包同属“悬空内核”，写完不接线；价值在于把宿主域的判据先固化，风险是继续推高 core 文件密度（同 W538 结论）。
- 三阶：`caked`（≥8）与 `overloaded`（>16）用的是“含端点 / 不含端点”两种不同口径，同域内若不写死单测，后续必然有人按另一口径改——本单已在各自 Test 钉边界。
- 反例边界三条：① bake 恰 8 判结块（≥ 含端点），drill 恰 16 不判超载（> 不含端点），两条口径必须分开测；② 钳制后的原始值参与幂等比对，重复上报越界值不会重复计 clamped；③ 未设主参时次参被拒，快照保持 Empty。
- 认知成本：四件一包、判据写在 Host 头 KDoc，读头即懂全包。

## 6. 未验证项

- 编译与单测未跑（禁本地编译），真值待云端 CI。
- 接线：零调用方，写码期预期状态。

## 7. 交接

- 无损项；若要接线，走端口，不改 Host 内部状态。

## 8. 新发现问题

- 同域判据的“端点是否含”必须逐包写死在测试里，否则批单规模化后会出现同域两种口径并存（本单已按此处置）。

域: core/host/{shelfscamillus,inkmanganese,readingephebeum}
未验证: 编译+单测，待云端 CI
state: 待验
RECEIPT: W540 | 新建 12 | 测试 48 条 | 判废 0 | 对照组 0
