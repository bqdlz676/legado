# 反思 · artifact/ArtifactSimilarityTest（G1 修红 20261203）

## 1. 做了什么

在 `fix-g1` 工作目录（分支 wip/b-fix-g1-1203，基线 37b29952）只修测试件 `app/src/test/java/io/legado/app/help/artifact/ArtifactSimilarityTest.kt`：补三条 `ArtifactSimilarity` 嵌套类型导入；14 处 JUnit5 风格 `assertInstanceOf(::class.java, result)` 改写为 JUnit4 既有范式 `assertTrue(result is X)` 并删未解析导入；修一处助手重复传参。红单 209 条逐条落表，源码侧零改动。报告见 `docs/修红-20261203-G1.md`。

## 2. 踩的坑 / 教训

- **级联报错占大头，别逐条修表面符号**：209 条里 156 条是类型未解析后滚出来的「成员未解析 / receiver 不匹配 / 类型推断失败 / when 非穷尽」。先抓住总源头（嵌套类型未导入 + JUnit4 无此 API），表面的 `items`/`scores`/`it` 根本不用逐个动；若按红单行号逐条改，会在错误的层级上空转。
- **API 有无必须查依赖版本，不能凭印象**：`assertInstanceOf` 像 JUnit4 方法，但实测 `testImplementation` 解析到 `junit:junit:4.13.2`，该 `Assert` 类没有此方法；`androidx.test.ext:junit:1.3.0` 只挂 androidTest。改前先核 `build.gradle` 依赖落点与 `libs.versions.toml` 版本，避免把依赖层问题误判成源码问题。
- **同仓既有范式是最稳的改法参照**：类型断言直接照 `InkStrokeSessionMachineTest.kt` 的 `assertTrue(result is X)` 写，既过编译又不造第二套写法；嵌套导入照 `ArtifactTaxonomyTest.kt:3` 的显式 import 范式。

## 3. 我可能判断错的地方

- 「级联报错随类型导入即消解」是静态推断，本机无 SDK / 禁跑 Gradle，未被编译器证实；云端若仍报某条成员未解析，需回查该字段在源码的实际可见性（本单已逐个对过 `RouteScore`/`RecommendedItem`/四态结论字段，暂未发现缺符号）。
- 18 个用例的断言数值（共现归一 1.0/0.2、路径满分 1.0、弱信号阈值边界）是否与源码数值口径一致，本单未执行测试，存在「编译过但断言失败」的残余风险，留 CI 测试轮判。
- `entry()` 助手的局部参数名 `paths`/`chapters` 与源码构造参名 `taxonomyPaths`/`sharedChapters` 不同，但位置传参顺序一致；若后续有人把助手调用改成具名传参，会再次未解析。

## 4. 遗留未决项

- 编译面待云端 CI：须总控推送后跑 `verify.yml`，以 run conclusion=success 且日志无 `e: file` 为准；本单未上云。
- 同目录其余 9 个 `Artifact*Test.kt` 同样使用 `assertInstanceOf`，属其他 G 单；若其依赖同为 JUnit4，会重复根因 2，已在报告交接节登记，未越界动手。
- 本单未发现需要契约变更或依赖层变更的条目；无③类交回项。

## 5. 给下任一句话提醒

接手先核 `app/build.gradle` 的 `testImplementation(libs.junit)` 版本与被测件的类型嵌套关系，再动红单；凡是 `Cannot infer type parameter` / `receiver type mismatch` / `when 非穷尽` 三连，先往上追一层是不是某个类型没解析，不要在成员访问层逐条补丁。本反思结论须回仓库复核，勿照抄。
