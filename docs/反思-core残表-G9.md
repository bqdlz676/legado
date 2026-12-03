# 反思 · core/app 残表 G9（20261203）

## 1. 做了什么

在分支 `wip/b-fix-g9-1203`（基线 HEAD `1e623c0f`，含 G1–G5）上，对残表 `残表-47089277697.txt` 除 G7/G8 两个专单文件外的 110 行逐条对账：102 条复核为 G5 已消解（附现行 file:line 证据），8 条仍红在测试侧闭合（4 个测试文件），0 条交回；另补闭残表外同根因 4 行（`QuoteShareComposerTest.kt` L194/195/256/257）。源码生产件零改动，改动文件 5 个。

## 2. 踩的坑 / 教训

- **残表行号会漂，必须按「文件 + message 签名」匹配**：残表生成于 G5 合并前，G5 改动后现行行号已有位移；死盯残表行号直读会把已消解条目误判成仍红，反之亦然。本单全程先用符号 / 报错关键词在现行文件定位，再读上下文裁决。
- **上游单子的「已修」可能留尾巴**：`IndexDeduperTest.kt` 的 `when` 分支被 G5 拆开，但分支表达式后的尾逗号没摘干净，仍是语法硬错。拆解并列条件时，原行尾标点要一并清掉；复核上游结论不能只看「分支是否拆开」，要看残留标点是否合法。
- **基类变量直读子类字段是成片根因**：状态机结果族三态分列、基类不抽象 `text/entries/events/conflicts/actualLength` 这类字段；测试里只要变量声明回基类，后续逐字段读取全部连锁报「Unresolved reference on receiver」。排查时先看变量声明处的类型，再看读取处。
- **前向引用是隐性编译错**：`QuoteTimeFormatterTest` 里 `referenceMillis` 初始化器引用后声明的 `OFFSET_MINUTES`，Kotlin 属性初始化器不允许前向引用；这类错在 IDE 之外容易被当成「常量未初始化」的运行期问题，实际是编译期硬错。

## 3. 我可能判断错的地方

- lang/dir 系列转型所落子类（`FallbackToParent` / `Unparseable` / `Determined` / `Rejected` / `NeutralUndetermined`）是按同文件既有用例与源码分支推断的；若实际落点与推断不同，编译能过但运行期 `ClassCastException`，需 CI 复核。
- `PressureCurveMapperTest.kt:298` 的断言真值（0.5 vs 源码 KDoc 暗示的 `null`）未在沙箱跑过，只核了编译面加 `!!` 的合法性；运行期是否成立交回云端 CI。
- `IndexDeduperTest` 尾逗号判定为 Kotlin 语法硬错：依据是 `when` 条目语法与残表原始报错（「Expecting an expression, is-condition」）；沙箱禁编译，未由 kotlinc 直接证实。摘除尾逗号在任何 Kotlin 版本下都合法，不会引入新错，但「不摘就红」这一判断未经编译器实证。
- 追加闭合的 `QuoteShareComposerTest.kt` 四处，假定两处夹具落点都是 `Assembled`（输入三段齐全）；若实际落 `Degraded`，`as Assembled` 会运行期转型失败 —— 同属 CI 复核项。

## 4. 遗留未决项

- 全部改动编译面待云端 CI verify.yml 判定；本地只过了 `kotlin-syntax-lint.py`（括号配平、条件尾逗号），未做类型咬合编译验证。
- G7 `ShelfSearchHistoryMachineTest.kt`（20 行）、G8 `ComponentStateMachineTest.kt`（3 行）由专单处理，本单未碰；CI 上这两个文件的红不在 G9 收口范围。
- `QuoteShareComposerTest.kt` 其余基类读取点（L51-56、71-75、90-93、101-103、111、119、129-130、210-211、269-270、285-288、295-297）多数在声明处已 `as Assembled/Degraded`；若 CI 另报基类未解析，按 G5 §2.9 的局部 `when` 取值口径补转型即可，不涉源码契约。
- `PreviewColumnMetricTest.kt` 属 `ui/font/`，不在任务书点名的 `ui/dict/` 白名单；边界裁决已写进 G9 报告 §五，总控可裁定是否回退。

## 5. 给下任的一句话提醒

**不要照抄本报告的「已消解」结论下判断——每条都必须回现行仓库用「文件 + 报错 message 签名」重新核一遍；残表行号、列号全部已漂，本报告引用的现行行号是 G9 时点的快照，接手时同样会漂。** 遇到密封结果族的字段读取报错，先查变量声明类型是不是基类，再决定补转型还是补 `!!`；源码契约没动过，测试侧收口优先，别反向去改生产签名凑绿。
