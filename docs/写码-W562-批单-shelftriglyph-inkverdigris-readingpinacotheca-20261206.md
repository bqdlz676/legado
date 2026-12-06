# 写码-W562-批单-shelftriglyph-inkverdigris-readingpinacotheca-20261206

## 1 产出
- 三包目录（原名 `git ls-files` 均非空，按规则换后缀 `2`；类前缀不变）：
  - `core/src/main/java/io/legado/app/core/host/shelftriglyph2/`（Model/Stats/Host 3 件）
  - `core/src/main/java/io/legado/app/core/host/inkverdigris2/`（Model/Stats/Host 3 件）
  - `core/src/main/java/io/legado/app/core/host/readingpinacotheca2/`（Model/Stats/Host 3 件）
- 测试 3 件，落盘共 12 件；主代码 519 行、测试 453 行，合计 972 行；测试 46 条（A 15 / B 15 / C 16，每包 ≥11）。
- 体例：纯 Kotlin；`package io.legado.app.core.host.<包名>2`；无 android/androidx/协程/IO/日志/时间/随机；Host 提供 `dispatch`/`snapshot()`/只读 `state`/`val stats`；Stats 为计数 monoid，KDoc 写结合律；测试框架 org.junit，浮点 `assertEquals(期望, 实际, 1e-6f)`。

## 2 判据锚点
### A shelftriglyph2（前缀 Shelftriglyph）
- 判据① grooveDepth∈[0,1] → Model.kt:19（require）；② glyphCount∈[1,9] → Model.kt:20
- 判据③ carved=min(1f, grooveDepth*0.7f+glyphs*0.025f) → Host.kt:23（derive 唯一入口）
- 判据④ Carve 后 carved>0.65f→Carved → Host.kt:62（阈值唯一一处）
- 判据⑤ 同参幂等 → Test.kt:101（落改对照 Test.kt:110）；⑥ 四态穷尽 → Model.kt:24 + Test.kt:119
- 边界 → Test.kt:38（槽深 0/1）、Test.kt:66（刻符 1/9）

### B inkverdigris2（前缀 Inkverdigris）
- 判据① oxidationRatio∈[0,1] → Model.kt:19；② saltRatio∈[0,1] → Model.kt:20
- 判据③ patina=min(1f, oxidationRatio*0.72f+saltRatio*0.22f) → Host.kt:23
- 判据④ Seal 后 patina>0.55f→sealed=true → Host.kt:61
- 判据⑤ 同参幂等 → Test.kt:101（落改对照 Test.kt:110）；⑥ 四态穷尽 → Model.kt:24 + Test.kt:119
- 边界 → Test.kt:38（氧化比 0/1）、Test.kt:66（盐析比 0/1）

### C readingpinacotheca2（前缀 Readingpinacotheca）
- 判据① wallCount∈[1,40] → Model.kt:19；② lightLevel∈[0,1] → Model.kt:20
- 判据③ hung 封顶 wallCount、落地 0 → Host.kt:47 / Host.kt:54
- 判据④ hung>=wallCount→Full → Host.kt:36（stageOf 定态）
- 判据⑤ 满墙再挂/空墙再摘/同照度幂等 → Test.kt:105、Test.kt:119；⑥ 四态穷尽 → Model.kt:24 + Test.kt:128
- 边界 → Test.kt:37（展墙 1/40）、Test.kt:65（照度 0/1）

## 3 未验证项
- 编译与单测待云端 CI；本地禁跑 gradlew/gradle/javac/kotlinc，未跑语法闸（建表超时，按提速令删除）。
- 测试框架已核为 org.junit 4，未引入 kotlin.test；未联网、未改既有文件。
- 已知取舍：SetGroove/SetGlyphs 落改后未雕刻态按槽深是否为 0 归 Blank/Grooved；Carved 态被设参事件覆盖时按新参重定态。

RECEIPT: W562 | 新建 12 | 测试 46 条 | 判废 0 | 对照组 0
CI: 待云端（本地禁编译）
OUT: docs/写码-W562-批单-shelftriglyph-inkverdigris-readingpinacotheca-20261206.md
