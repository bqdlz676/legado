# 锚点卡 · D16 名物库 AC 自动机索引（2026-11-30 功能面 P0 补洞）

> 配套报告 `docs/实现-D16AC索引-2026-11-30.md`；分支 `wip/q549-q553-20261129`；文件域限 `app/src/main/java/io/legado/app/help/artifact/**` 与 `app/src/test/java/io/legado/app/help/artifact/**`；纯功能面，视觉面冻结。

## 一、逐字引文

- `docs/落文-模块契约索引.md:210`：「AC 自动机 O(N+M) 扫全文，索引按类懒载。」
- `docs/验收-D2与D16-2026-11-30.md:69`：「AC 自动机索引（构建时机 / 内存量级 / 词表线性 / 更新失效）—— 未落地，本片余量。」
- `docs/验收-D2与D16-2026-11-30.md:119`：「D16 AC 自动机 O(N+M) 全文扫描与按类懒载索引未实现；本片查询为种子表线性 filter，词表更新后索引失效策略亦无从谈起（仓内 Aho/自动机零命中）。状态：已入队，归书详情页本书名物索引片（F-06）。」

## 二、落点（改造后行号，逐处回源）

- 索引类：`app/src/main/java/io/legado/app/help/artifact/provider/ArtifactAcIndex.kt:32`。
- 建链：入库 `:77` `insert`；失败链 `:99` `buildFailureLinks`；转移回退 `:120` `go`。
- 检索：整串相等 `:134` `exactMatches`；全文出现 `:152` `occurrences`；贪心最长非重叠 `:181` `scanLongest`。
- 量级读数：节点数 `:62` `nodeCount`；转移边数 `:65` `transitionCount`；模式数 `:54`；总字数 `:58`。
- Provider 接线：缓存槽 `app/src/main/java/io/legado/app/help/artifact/provider/RegistryEntityProvider.kt:46`；懒构建 `:55` `indexFor`；检索替换 `:96` `exactMatches`。
- 测试：`app/src/test/java/io/legado/app/help/artifact/provider/ArtifactAcIndexTest.kt`（对拍 `:153`；最长匹配 `:70`；重建 `:186`；规模上界 `:207`）。

## 三、判据边界

- 对外契约不动：`EntityProvider.query(name, type, anchor): BubbleContent` 签名与 `BubbleContent` 九字段一个字不改，只换内部检索实现。
- 纯 JVM：零 android / Compose import；空词表、单字、互为前缀、重叠、非中文文本均不抛异常。
- 编译与单测真值以云端 CI 为准；本单禁本地编译（F-107），未跑 gradlew / gradle / javac / kotlinc。
