# 写码-W561-批单-shelfbead-inkindigo-readingcubiculum-20261206

## 1 产出
- 三包目录：core/src/main|test/java/io/legado/app/core/host/<包名>/
- 12 件：每包 Model + Host + Stats + Test；Kotlin 纯 JVM，无 android/androidx/协程/IO/日志/时间/随机。
- 总行数 1587；测试 53 条（shelfbead 17 / inkindigo2 17 / readingcubiculum2 19），均 org.junit，禁 kotlin.test。
- 实际用名：A `shelfbead`（原名 git ls-files 为空，未换后缀）；B `inkindigo2`（原名 inkindigo 已被占，换 2）；C `readingcubiculum2`（原名 readingcubiculum 已被占，换 2）。
- 包 A 前缀 Shelfbead，类名 Bead*；包 B 前缀 Inkindigo2，类名 Indigo*；包 C 前缀 Readingcubiculum2，类名 Cubiculum*。

## 2 判据锚点
### A shelfbead（BeadModel / ShelfbeadHost / BeadHostTest）
- ① Model:19（beadPitch∈[0,1] require）；② Model:20（beadSize∈[1,12] require）
- ③ Host:196（derive：min(1, pitch×0.66 + beads×0.03)）；④ Host:159（Thread 后 evenly>0.62 入 Even）
- ⑤ Test:118（连续同参幂等）；⑥ Model:74 Stage 枚举 + Test:139（四态路径穷尽）；边界 Test:153（NaN 进 INVALID）
### B inkindigo2（IndigoModel / Inkindigo2Host / IndigoHostTest）
- ① Model:19（fermentRatio∈[0,1]）；② Model:20（limeRatio∈[0,1]）
- ③ Host:202（derive：min(1, ferment×0.7 + lime×0.28)）；④ Host:162（Open 后 depth>0.5 入 Deep）
- ⑤ Test:122（连续同参幂等）；⑥ Model:74 Stage 枚举 + Test:144（四态路径穷尽）；边界 Test:162（NaN 进 INVALID）
### C readingcubiculum2（CubiculumModel / Readingcubiculum2Host / CubiculumHostTest）
- ① Model:19（cotCount∈[1,20]）；② Model:20（lampWarmth∈[0,1]）
- ③ Host:90（Occupy 封顶 / Leave 落地 0，sleepers∈[0,cotCount]）；④ Host:159（sleepers>=cotCount 入 Full）
- ⑤ Test:136（连续同调光幂等）；⑥ Model:74 Stage 枚举 + Test:145（四态路径穷尽）；边界 Test:168（NaN 进 INVALID）
- Stats 三包均含 bump/snapshot/merge，KDoc 写明结合律与 Empty 单位元。

## 3 未验证项
- 编译与单测待云端 CI；本地红线禁跑 gradlew/gradle/javac/kotlinc，未做本地编译。
- 测试框架 org.junit 已核（org.junit.Test + Assert.assertEquals/assertTrue/assertFalse）；浮点断言均为 assertEquals(期望, 实际, 1e-6f)。
- 未跑语法闸与 orphan 闸（按瘦身模板提速令删除，已知建表超时）；括号 / when 穷尽 / f 后缀人工过一遍。
- 并发线同名旧包 inkindigo、readingcubiculum 为他人改动，本包未 import、未触碰。

RECEIPT: W561 | 新建 12 | 测试 53 条 | 判废 0 | 对照组 0
CI: 待云端（本地禁编译）
OUT: docs/写码-W561-批单-shelfbead-inkindigo-readingcubiculum-20261206.md
