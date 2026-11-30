# 反思 · FontLoadOutcome 二级分型全限定名修红（2026-11-30）

## 1. 做了什么（一句话）

在基线 HEAD `0177cb6c` 上，把 `core/src/main/java/io/legado/app/core/port/FontLoadPolicy.kt` 三处失败态引用补上 `LoadFailed` 层级（`FontLoadOutcome.LoadFailed.X`），并在文件头 KDoc 补一条〔写法口径·勿回退〕注释；生产件 1 份改动，测试件只读核对零改动。

## 2. 踩的坑 / 教训（下任避开）

- 嵌套层级漏写是本仓老坑：`interface`/`object` 内嵌套类型不带进外层作用域，typealias 也绕不过；跨层引用必须全限定。`ReadingHost.kt` 末尾注释与本单注释是同口径先例，新增 core 分型前先去对照。
- 注释里别把旧两层裸写法当反例样板写出来：兜底 grep 会把注释行也命中，污染「旧写法清零」的回证。口径描述用文字「漏掉某一层」，不落旧字面量。
- 往被多处锚点引用的文件顶部插行，会整体漂移既有行号（样板 W6 / 事故 D-14）；本单 KDoc 插了 7 行，报告里同时记基线行号与现磁盘行号双标，避免回源对错位置。

## 3. 我可能判断错的地方

- 三条 Unresolved 之外是否还有别的编译错（构造签名、import 缺失），本地禁编译未能实证；lint 只查括号配平 / 条件尾逗号 / fontFamily 直传等几类，类型解析面覆盖不到。最终编译面以云端 CI 为准。
- 测试件断言早已是全限定名，本单只读未改；若 CI 单测仍红，期望值与口径是否一致需另单复核，不在本单结论内。

## 4. 遗留未决项

- 两份 `FontLoadPolicy*.kt` 在 `git status` 呈索引删（`D `）+ 工作区未跟踪（`??`）双列，提交归属需总控核对；本代理未做 git 写操作。
- `app/src/` 尚无 `FontLoadOutcome` 引用，视觉侧接入句柄缝时需按全限定名判型，属后续单子。

## 5. 给下任的一句话提醒

结论必须回仓库复核：三处改动的现磁盘行号是 `:75` / `:88` / `:91`，定义侧 `:108` / `:129` / `:132` / `:135` / `:138`；不要照抄本反思的行号，先 `grep -n "LoadFailed" core/src/main/java/io/legado/app/core/port/FontLoadPolicy.kt` 回源再下结论。
