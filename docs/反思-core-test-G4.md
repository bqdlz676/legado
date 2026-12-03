# 反思 · core-test G4（20261203 修红单）

## 1. 做了什么

在 `wip/b-fix-g4-1203`（基线 37b29952）上修 core/src/test + 1 个 app 测试的 Kotlin 编译红单：改 31 个测试文件，已改落点 74 条、交回 105 条，源码生产件零改动；主报告见 `docs/修红-20261203-G4.md`。

## 2. 踩的坑 / 教训（给下一棒避开）

- **JUnit `fail()` 在 Kotlin 侧返回 Unit，不是 Nothing**：这是本单最高频隐蔽根因。测试在 `when` 末分支或 elvis 右支写 `fail(...)`，编译器把各分支最小公型推成 `Any`，报「Return type mismatch: expected X, actual Any」。修法是 `error(...)`（kotlin stdlib，返回 Nothing），不是继续堆断言。识别特征：报错文案是 actual `Any`，且分支里只有一个 `fail`。
- **`assertTrue(x is Sub)` 不触发智能转换**：密封基类接收者上读子类字段，必须显式 `as Sub`。靠 `assertTrue`/`assertFalse` 做的类型判断，Kotlin 不会像 `if (is)` 那样收窄；本单 bubble / campaign / replay 多处同坑。
- **vararg 夹具别包 List**：测试helper声明 `vararg ranges: T`，调用处写成 `listOf(...)` 二参就会报「List<T> 但 T 期望」。先看夹具签名再改调用，不要反过来改生产模型。
- **导入指错嵌套层级是高频假红**：`Outer.Type` 解析失败时，先 `grep -n "class Type\|enum class Type" 源码` 确认它到底是顶层声明还是嵌套成员；本单 compute 的 PlatePlacement/FitMode/AlignBaseline/CaptionSlot 即顶层被误加对象前缀。

## 3. 我可能判断错的地方

- `ComponentStateMachineTest` 删冗余导入那条：红单里同串表达式 L50 可解析、L52-54 不可解析，现象矛盾，我按「导入歧义」处理，但没有编译环境证实；若 CI 仍红，应直接读 `ComponentStateMachine.kt` 事件族与测试 import 重新对账，不要沿用我的结论。
- `AnnotationRubyLayoutTest:92` 的 assertEquals 候选不可用，我推断是 Float/Double 重载问题并双侧转 Double；真实候选缺失也可能是实参类型与字段类型本就不符，需 CI 报错再定位。
- 交回清单里的「可空 `!!`」假设（globe/sky/stats 等）只看了报错文案，没核源码空值语义；下一棒不能直接照加 `!!`，要先确认该路径是否允许空。

## 4. 遗留未决项

- 105 条交回未改，集中在：出参 DTO 缺成员（InkLayerResult、MigrationVerdict）、测试 import 指错包（RejectReason）、采样器/规划器签名咬合（InkStrokeSampler、ImportChunkPlanner、MotionTierPolicy）、可空实参与类型推断。
- 残留未用 `import org.junit.Assert.fail` 仅告警，未清。
- 全单未上云编译，所有「已改」都是静态可解释，绿红判定待 GitHub Actions verify.yml。

## 5. 给下任的一句话提醒

**必须回仓库复核的结论**：凡报告里标「弱假设」「无规格依据」「假设补 !!」的条目，下任都要先读对应 `core/<包>/` 源码与 `docs/写码-<包>-*.md` 再动手；本反思与主报告里的根因归类是推断，不能照抄成定论。红单行号以基线 37b29952 为准，工作树漂移后要先 `sed -n` 复核落点。
