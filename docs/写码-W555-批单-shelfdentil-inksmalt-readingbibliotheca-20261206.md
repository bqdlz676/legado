# 写码-W555-批单-shelfdentil-inksmalt-readingbibliotheca-20261206

## 1 产出
- 三包目录：`core/src/main|test/java/io/legado/app/core/host/{shelfdentil2,inksmalt2,readingbibliotheca2}`。
- 12 件：每包 Model + Host + Stats + Test；物理行 1473；@Test 共 37 条（A 12 / B 13 / C 12）；判废 0，对照组 0。
- 撞名订正：原名 shelfdentil / inksmalt / readingbibliotheca 经 `git ls-files` 命中旧件占用，按红线换 `-2` 后缀落盘；Host/Stats/Test 类名带 2，Spec/State/Mark/Stage 短名不带。
- 测试框架 org.junit（`org.junit.Test` / `Assert.assertEquals|assertTrue|assertFalse`），断言期望在左，浮点差量 1e-6；纯 JVM，无 android/androidx/协程/IO/日志/时间/随机。

## 2 判据锚点
### 包 A shelfdentil2（Shelfdentil2Host.kt / Shelfdentil2Model.kt）
- ① 齿深∈[0,1] 钳制→Host:107-108；② 齿距∈[1,10] 钳制→Host:130-131。
- ③ rhythm=min(1, 齿深×0.85+齿距×0.01)→Host:197（computeRhythm）；④ Carve teeth+=1、>spacing 入 Rhythmical→Host:147-149。
- ⑤ 同参幂等→Host:101-103；⑥ 四态 Blank/Marked/Rhythmical/Reset→Stage Model:70-75、Test:85-91；边界→Test:98、105。

### 包 B inksmalt2（Inksmalt2Host.kt / Inksmalt2Model.kt）
- ① 钴比∈[0,1] 钳制→Host:110-111；② 灰比∈[0,1] 钳制→Host:136-137。
- ③ purity=min(1, 钴×0.7+灰×0.2)→Host:198；④ 灰比>0.5 判 grainy→Host:201。
- ⑤ 同参幂等→Host:104-106；⑥ 四态 Coarse/Milled/Pure/Reset→Stage Model:70-75、Test:80-86；边界→Test:92、99。

### 包 C readingbibliotheca2（Readingbibliotheca2Host.kt / Readingbibliotheca2Model.kt）
- ① 架容∈[1,500] 钳制→Host:202-203；② 目录深度∈[0,1] 钳制→Host:145-146。
- ③ shelve 封顶 / withdraw 落地 0→Host:95-96、119-120；④ shelved≥cap 入 Full→Host:105-106。
- ⑤ 满架再 Shelve / 空架再 Withdraw / 重复 Catalog 幂等→Host:98、122、139；⑥ 四态 Empty/Shelving/Full/Sealed→Stage Model:70-75、Test:83-89；边界→Test:96、103。

## 3 未验证项
- 编译与单测待云端 CI；测试框架 org.junit 已核；未跑语法闸（已知建表超时，按提速令删除）。
- C 包 reach 折算权重（充盈度 0.7 / 目录深度 0.3）为规格未显式给定项，按第一性原理定权，接线前可复核。

RECEIPT: W555 | 新建 12 | 测试 37 条 | 判废 0 | 对照组 0
CI: 待云端（本地禁编译）
OUT: docs/写码-W555-批单-shelfdentil-inksmalt-readingbibliotheca-20261206.md
