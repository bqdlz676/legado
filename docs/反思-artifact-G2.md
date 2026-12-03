# 反思 · artifact G2 单测编译红（2026-12-03）

## 1. 做了什么

在 `wip/b-fix-g2-1203`（基线 `37b29952`）上修 `app/src/test/java/io/legado/app/help/artifact/` 目录下排除 `ArtifactSimilarityTest.kt` 外的 20 个测试文件共 303 条编译错误：280 条 `assertInstanceOf` 未解析按「测试类私有泛型封装 + 删无效 import」收口；3 条别名归并入参类型错配包 `listOf`；3 条 `Unchanged.edits` 错配改 `reason.isNotBlank()`；1 条测试名半角冒号全角化；16 条 ExcerptDigest 级联报错随根因①消解。源码零改动，语法机检 PASS，编译面待云端 CI。

## 2. 踩的坑 / 教训

- **先核依赖再判谁错**：红单提示「需核对 testImplementation 实际生效版本」，动手前先查 `app/build.gradle` 依赖段与 `libs.versions.toml`，确认 testImplementation 只有 JUnit 4.13.2、`androidx-junit` 只走 androidTest 链路，才敢定性为测试侧 API 选型错配，而不是去补源码字段或动 gradle。教训：根因候选里的「依赖版本」必须现场取证，不能照单猜。
- **级联报错不要逐条单独修**：ExcerptDigestTest 有 16 条独立成行的 Unresolved / Cannot infer，初看像 16 处契约缺口；把源码对应数据类字段逐一核对存在后，判定为上游接收方类型推不出的连锁反应，主根因一封装即整体消解。教训：先沿类型链往上追到第一个未解析符号，下游级联只做存在性核对，不重复改码。
- **规格先于补字段**：`Unchanged` 上访问 `edits` 时，诱惑最大的做法是给源码补一个默认空列表字段；查规格文档确认四态载荷本就不含 `edits` 后，改测试断言才是守契约的一侧。教训：契约疑似缺字段时，先翻写码规格冻结口径，再决定改哪边。

## 3. 我可能判断错的地方

- 封装用 `Class<T>` + `as T` 强转，语义对齐 JUnit5 `assertInstanceOf`，但未在编译链上验证泛型推断在所有调用点（尤其把结果传给私有 `as` 转换辅助函数的位置）都能推出目标类型；静态 lint 只查括号 / 尾逗号 / 字体参数等，不做 Kotlin 类型解析。
- ExcerptDigestTest 的 16 条级联消解是推断结论：字段名与源码逐一比对存在，但 lambda 形参 `entry/it` 的推断链是否还有第二处断点，需云端编译终判。
- `reason.isNotBlank()` 替代 `edits.isEmpty()` 后，断言强度从「改动清单为空」变为「零改动理由非空」；两者都可失败，但不是同一语义，若规格要求 Unchanged 也回传空 edits 清单，则应改源码补字段而非改测试——本单按规格文档「Unchanged 零改动原样带回」取了测试侧口径。

## 4. 遗留未决项

- 20 个文件的编译 / 单测真值未验证：本单禁本地 Gradle，结论以云端 `verify.yml` run `conclusion=success`、日志无 `e: file` 为准；若 CI 仍红，按新红单回查。
- `ArtifactSimilarityTest.kt` 同类 `assertInstanceOf` 误用未在本单处理，归属对应红单。
- 是否把私有封装上提为仓内共享测试工具件、是否引入 JUnit5 / kotlin-test，属依赖与架构裁决，未做。

## 5. 给下任的一句话提醒

接手复核时，必须回仓库重新核对三处事实：① `app/build.gradle` 的 testImplementation 依赖与 `libs.versions.toml` 的 junit 版本是否仍是 4.13.2；② 本报告引用的源码行号（`ArtifactAliasMerge.kt:104`、`QuotationNormalizer.kt` Unchanged 定义）在新基线上是否漂移；③ 20 个测试文件里是否又出现了红单未覆盖的悬空符号。本文件结论是静态推断，不能照抄，一律以云端 CI 编译日志为准。
