# 反思 · 清退 `ShelfState.REFRESHING` 死档（走查 P2 单2）· 20261216

## 1. 做了什么

在基线 `2653a32e` 上清退无生产源的死档 `ShelfState.REFRESHING`：删枚举档、`RefreshingIndicator` 私有件、`shelfGateOf` 死闸分支、`ShelfGrid` 恒 false `refreshing` 形参与两处传参、不可达的「刷新中骨架」else 分支、孤儿 `LoaderDots` import，以及两处测试引用；提交 `603c8d956`（父 `2653a32e`，tree `a1cd400b`），已推 `wip/integ-zr`。

## 2. 踩的坑 / 教训

- 工作树是旧救援快照 `be945c3c`，与真头漂移；改动必须从 `git show <head>:<path>` 导出真头 blob 到临时目录落位，再走临时索引 `hash-object -w` + `update-index --cacheinfo` 提交，不能直接改工作树文件（行号、内容都可能是旧的）。
- 删枚举档要连带扫「因此变成不可达」的分支：本单除指示件外，空架内层 `if (!refreshing)` 守卫与 else 六格骨架都随死档失效；只删枚举会留下空 `if` / 不可达分支，静态看合法但维护口径失真。
- 形参删干净才不留兼容层：决议表给了「保 prop 恒 false」与「彻底删 prop」两择一；按不留中间兼容层的规矩选了后者，传参点、签名、预览三处同步去。

## 3. 我可能判断错的地方

- `kotlin-syntax-lint.py` 全量在本环境挂起（索引构建阶段），只跑了 S1/S2/S4 纯文本判定；S5 裸色值 / S7 可见性 / S8 符号出处未本地跑，是否有漏网引用只有云端 CI 能判死。
- 空架解包后的缩进与分支归并是手工整理，括号配平过了，但 Composable 作用域、`item {}` 闭包咬合未经编译器验证。
- `ShelfTokens.textTertiary` 在指示件删除后是否在本文件还有其它用途，未逐行复核；即使成为未引用的 token 属性，也不构成编译错。

## 4. 遗留未决项

- 决议表 §2.4 正交 `refreshing` 布尔接源骨架按任务要求挂账未落；`ShelfSyncGate.enabled=false`，onSync 仍仅 Toast 占位。
- G4 云端同步 / 下拉刷新落地时，需回引刷新态档与指示件，并补「同步进行中」的空架 / 内容保留断言。
- `ExploreShowViewModel` 私有 `data class ShelfState` 与本枚举同名不同类，后续清扫注意同名消歧。

## 5. 给下任的一句话提醒

所有结论必须回 `origin/wip/integ-zr` 真头树复核，不能照抄本反思的行号与 blob；若要回引刷新指示件，先确认已有生产者（手势 / 同步事件），否则重蹈恒 false 死码。
