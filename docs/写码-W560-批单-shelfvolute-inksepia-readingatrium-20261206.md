# 写码-W560-批单-shelfvolute-inksepia-readingatrium-20261206

## 1 产出
- 三包目录：`core/src/main/java/io/legado/app/core/host/{shelfvolute2,inksepia2,readingatrium2}` 及对应 test 目录。
- 12 件：每包 Model / Host / Stats / Test 各一；总行数 1586；测试共 52 条（shelfvolute2 18、inksepia2 17、readingatrium2 17）。
- 实际用名：原名 `shelfvolute`/`inksepia`/`readingatrium` 经 `git ls-files` 复核均已有 4 件占用，按规换后缀 `2`；类前缀同步为 `Shelfvolute2`/`Inksepia2`/`Readingatrium2`。
- 体例：纯 JVM Kotlin，`package io.legado.app.core.host.<包名>`；无 android/androidx/协程/IO/日志/时间/随机；测试框架 org.junit 4，无 kotlin.test。

## 2 判据锚点
### A shelfvolute2（涡卷）
- ① coilTightness∈[0,1] → Model:19；② turnCount∈[1,7] → Model:20。
- ③ tightness=min(1, coil×0.72+turns×0.035) → Host:200（derive），回读 Host:171。
- ④ Wind 后 tightness>0.78→Tight → Host:156；⑤ 同参幂等 → Test:131、Test:142。
- ⑥ 四态 Coiled/Winding/Tight/Reset → Stage Model:75；路径穷尽 Test:153。
- 边界：构造越界抛 IAE Test:58、Test:69；闸门严格大于 Test:116。

### B inksepia2（乌贼墨）
- ① extractRatio∈[0,1] → Model:19；② saltRatio∈[0,1] → Model:20。
- ③ density=min(1, extract×0.8+salt×0.18) → Host:209（derive），回读 Host:179。
- ④ Fix 后 density>0.55→fixed=true → Host:162；⑤ 同参幂等 → Test:122、Test:133。
- ⑥ 四态 Thin/Thick/Fixed/Reset → Stage Model:75；路径穷尽 Test:144。
- 边界：构造越界抛 IAE Test:57、Test:68；过闸/未过闸 Test:99、Test:111。

### C readingatrium2（中庭）
- ① floorLevels∈[1,30] → Model:19；② skylightLevel∈[0,1] → Model:20。
- ③ occupied∈[0,floorLevels]，Ascend 封顶 Host:77、Descend 落地 Host:88；天窗钳制 Host:122。
- ④ occupied>=floorLevels→Top → Host:85；⑤ 同参幂等 → Test:124（封顶/落地幂等 Test:65、Test:88）。
- ⑥ 四态 Ground/Ascending/Top/Sealed → Stage Model:75；路径穷尽 Test:133。
- 边界：构造越界抛 IAE Test:24、Test:35、Test:46；封顶 Test:65、落地 Test:76。

## 3 未验证项
- 编译与单测待云端 CI；本地禁跑 gradlew/gradle/javac/kotlinc（红线）。
- 测试框架 org.junit 已核（`import org.junit.Test`/`Assert`）；未跑语法闸（已知建表超时，按提速令删除）。
- Stats 计数 monoid：bump/snapshot/merge，KDoc 已写结合律与 Empty 单位元；合并律未在 CI 上跑数值校验。

RECEIPT: W560 | 新建 12 | 测试 52 条 | 判废 0 | 对照组 0
CI: 待云端（本地禁编译）
OUT: docs/写码-W560-批单-shelfvolute-inksepia-readingatrium-20261206.md
