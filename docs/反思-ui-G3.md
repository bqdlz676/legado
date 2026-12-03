# 反思 · G3 app/ui 单测编译红（2026-12-03）

## 1. 做了什么

基线 `37b29952`（含出错基线 `e6b9f080`），修 `app/src/test/java/io/legado/app/ui/` 红单 **235 条 / 44 文件**：改 43 个测试件 + 1 个源码件（`HighlightStatsState.kt` 单行超类型订正）。六条根因：junit `fail` 返回 Unit 把 when/elvis 推成 Any（86）、断言 `is` 不窄化基类直访子类字段（47）、具名形参改名未同步（38）、归约 Result/State 契约咬合（36）、非法位置 `const val`（10）、类型宽窄/vararg/转义/字面量（18）。43 个改动测试件 `@Test` 计数与基线逐件一致，静态 lint 全 PASS；编译与运行真值待云端 CI。

## 2. 踩的坑 / 教训

- **`org.junit.Assert.fail` 在 Kotlin 里不是 `Nothing`，是 `Unit`。** 这是本单最大的坑：测试把 `fail(...)` 写进 `when` 分支或 `?:` 右值，编译器按公共类型把整个表达式推成 `Any`，再往下所有子类成员访问都报「receiver of type Any」，级联噪音盖住了真正根因。对照仓内绿色样板 `AssociationOverlapResolverTest.kt:357` 才看清约定：本地 `private fun fail(message: String): Nothing = throw AssertionError(message)`。判据：报错信息里「expected 某 sealed 分支 / actual Any」且分支右值是 `fail`，先查 fail 返回类型，不要去补 when 分支。
- **`assertTrue(state is X)` 不产生智能转换。** Kotlin 只在 `if`/`when` 条件分支内窄化，断言函数调用外不会；基类接收者上直访子类字段必报 unresolved。修法只有两条路：局部 `as` 强转，或补一个 `private fun xxx(s: Base): Sub = s as Sub` 转换 helper（仓内绿色件 `DictPackVersionDeciderTest` 同款）。
- **归约器两个入口常被测试写混：`reduce` 返回 Result 包装（Accepted/Rejected 带 `.state`），`reduceAll` 直接返回 State。** 判据先读 reducer 源码签名再动测试，别凭测试现有 wrapper 猜；本单 FacetSearch 两处方向都反过（Result 上直取 `.state`、State 又包进 `accepted()`）。
- **const 只认顶层 / object / companion。** 方法局部、普通类体内写 `const val` 直接非法；Int 夹具量在类体内就用普通 `private val`，别顺手加 `const` 求「编译期常量」。
- **vararg 不能用具名形参传多个元素，也不能直接接 List。** 前者报错「Assigning single elements to varargs in named form is prohibited」，后者要 `*list.toTypedArray()` 展开。
- **字符串里的 `$` 是模板起点。** 普通文案要写字面美元符必须 `\$`，否则编译器把后面的标识符当未解析变量。

## 3. 我可能判断错的地方

- R1 级联清单里的 `operator compareTo`、`zipWithNext`、`size` 等报错，我判定为父表达式推 Any 的下游产物，父表达式窄化后随之消解；没有编译链实跑，若 CI 仍报这些行，需回查对应子类字段类型是否真同型。
- R2 的强转都是按「该用例断言的出口分支」转的；若运行时实际落到别的 sealed 分支，强转会抛 `ClassCastException` 而非走断言失败，分支真值待 CI 单测。
- `ReplacePinArbiterContractTest` 把 `noConflict.conflicts` 改成 `noConflict.cycles`：依据是 `NoConflict` 分支字段表与同件 L43 样板；若规格本意是 NoConflict 也应暴露空 `conflicts` 清单，那是源码补字段的契约问题，本棒按最小测试侧对齐处理。
- `HighlightStatsState.Cleared` 超类型订正（State→Event）依据是聚合器既有用法与注释；若规格本意是另立一个清空事件对象、Cleared 保留为状态，此判断需回规格件复核。
- 个别 R6 修法（`body!!/mono!!`、`0.0` 首参）是不改公开签名的最小改法；若仓内有统一的非空断言 / 浮点断言样板，可在后续批次归一。

## 4. 遗留未决项

- 编译面待云端 CI：本棒无本地编译链，235 条是否逐条消解、有无红单外新报错，以 `verify.yml` run `success` 且日志无 `e: file` 为准。
- 红单外的同包陈旧断言（如其他批次未纳入本单的文本锁、旧形参名）未扫未动；本单红线只覆盖 44 个文件。
- 源码侧仅改 `HighlightStatsState.kt` 一行；其余源码包未复核是否还有同类「事件对象误标状态超类型」笔误，建议下一批次在 highlight / association 包 grep `object .* : .*State` 做一次穷举。
- 未跑运行时单测，强转分支、断言期望值的业务正确性不在本棒验证面。

## 5. 给下任的一句话提醒

- 看到「expected sealed 分支 / actual Any」先别补 when 分支：九成是 `fail` 返回 Unit 或断言不窄化；先读对应 reducer / state 源码的字段表与返回类型，再决定走强转 helper 还是换本地 Nothing fail。仓内绿色样板（`AssociationOverlapResolverTest`、`DictPackVersionDeciderTest`）比报错信息更可靠，动手前先翻同包绿色件怎么写。
