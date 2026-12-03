# 反思 · ui/main · G7（ShelfSearchHistoryMachineTest 修红 20261203）

## 1. 做了什么

在 `fix-g7` 工作目录（分支 `wip/b-fix-g7-1203`，HEAD `6bd978f3`）只改测试件 `app/src/test/java/io/legado/app/ui/main/ShelfSearchHistoryMachineTest.kt`：把三处 stdlib `fold` 归约（站点 A/B 两组关键词、站点 C `replay()`）改写为 `var` 累加 + `for` 循环；云端 run `47089277697` 对该文件报的 20 条编译错误全部落表，源码侧零改动。报告见 `docs/修红-20261203-G7.md`。

## 2. 踩的坑 / 教训

- **显式泛型实参是按声明顺序落槽的，不能想钉哪个就钉哪个**：`fold<T, R>` 第一槽是元素类型 T、第二槽才是累加结果 R。之前一棒（G3）为修「R 推断不出」只写了一个 `<ShelfSearchHistoryState>`，本意钉 R，实际钉进了 T，于是元素类型被错推成 State，滚出 receiver 不匹配 / R 推不出 / State 当 String 传 / State 上取 length 下标 / State 解构缺 component 一大片级联。教训：写显式类型实参前先回 stdlib 签名核对槽位顺序；只给一个实参时尤其要确认它绑的是哪个类型参。
- **级联报错先追总源头，不要在表面符号层逐条补丁**：20 条里真正的根因只有 3 处 fold 写法；`length 未解析`、`no get operator`、`component1/2/3`、`recorded 候选不适用` 都是 T 被推错后的下游产物。若按红单行号逐个去给 State 补 `get`/`componentN`/`length`，就是为测试误用加兼容层，方向完全反了。
- **取证必须回到云端原始日志**：本任务书给的错误键是解析后的概要，「把 State 当 List/Array 用」是级联表象；靠 `data_scripts/fetch-ci-log.sh <run_id>` 取回 20 条带行:列的原文后，才能定位到三处 fold 这个真源头，避免对着摘要猜修复面。

## 3. 我可能判断错的地方

- 「去除 fold 改循环后 20 条全部消解」是静态推断：本机禁跑 Gradle / kotlinc，没有编译器实跑证实。若云端仍在某个 fold 残留点或循环解构位报错，需回查该文件实际类型推断结果。
- 我判定「源码无需补操作符」依据的是规格文档与现有 State 接口面；如果规格后续真的要求 State 可解构 / 可下标（本单未见此要求），这条判断要改判。
- 站点 C 循环里 `(k, t, h)` 解构 `Triple<String, Long, Int>` 的类型对应关系，是按 `sequence` 字面量推的；若 Machine 对时间戳 / 命中次数的类型口径另有要求，运行时单测才判得出来。

## 4. 遗留未决项

- 编译面待云端 CI：须推送后跑 `verify.yml`，以 run `conclusion=success` 且日志无 `e: file` 为准；本单未上云。
- 同 run 其余 118 条编译错在 core / 其他 app 测试件，未越界处理，已在 G7 报告交接节登记。
- 本单无交回的契约变更项；未验证测试运行时红绿。

## 5. 给下任一句话提醒

接手先拉云端原始日志（`fetch-ci-log.sh <run_id>`）核对行:列，再核对 stdlib 泛型签名的**类型参顺序**；凡是 `Cannot infer R` + `receiver mismatch` + 接收者类型被错推成 State/Any 的三连，先往上追归约泛型是不是钉错槽位，不要去给状态类补集合操作符。本反思结论须回仓库复核，勿照抄。
