# 反思 · component G8（20261203 修红单）

## 1. 做了什么

在 `wip/b-fix-g8-1203`（基线 HEAD `1e623c0f`）上修 `ComponentStateMachineTest.kt` 3 条编译红：三处把事件常量错挂到状态枚举（`ComponentState.MarkEmpty/GoOffline`），更正为 `ComponentEvent.MarkEmpty/GoOffline`；只改这 1 个测试文件，源码生产件零改动；主报告见 `docs/修红-20261203-G8.md`。

## 2. 踩的坑 / 教训（给下一棒避开）

- **「态 × 事件」用例表最容易把第二参前缀抄错**：Triple 三参分别是 起点态 / 事件 / 终点态，第一、三参挂 `ComponentState.`，第二参挂 `ComponentEvent.`；同一张表里相邻行前缀不一致时，肉眼扫过去容易漏。识别特征：报错是「`MarkEmpty` 未解析于 `ComponentState`」，先去源码 enum 成员清单里查这个名字在不在，不要反过来给状态枚举补成员。
- **改前先把两侧成员清单读全**：本单先读 `ComponentStateMachine.kt` 的 enum class（七态）与 sealed interface（十一事件），把事件名拼成正则一次性扫全文件，避免只修红单点到的三处、漏掉同形态残留。正则把 11 个事件名全列上，`Disable/Enable/GoOnline` 这类容易和状态看混的名字也一并覆盖。
- **相邻正确行就是现成规格**：同文件 L48 `ComponentEvent.MarkEmpty`、L53 `ComponentEvent.GoOffline` 已正确，对照相邻行改前缀即可，不必跨文件找参考实现。

## 3. 我可能判断错的地方

- 三处迁移的合法性（DEFAULT+MarkEmpty→EMPTY、DEFAULT+GoOffline→OFFLINE、LOADING+GoOffline→OFFLINE）是回源码合法表 :135 / :136 / :159 核对的，静态比对成立；但运行期断言是否全绿未在沙箱跑过，**编译面待云端 CI**。
- 全测试树同类扫描正则只覆盖了 `ComponentState.<事件名>` 这一种错写形态；若存在反向错写（状态名挂到 `ComponentEvent.` 上）或未限定前缀的裸引用，本单正则抓不到，需 CI 报错后另扫。
- 兄弟测试文件（`ComponentFeedbackChainTest.kt`、`ComponentInteractionContractTest.kt`）只做了同类正则扫描，未通读；若它们有其他形态编译红，不在本单结论内。

## 4. 遗留未决项

- 3 条改动未上云编译，绿红判定待 GitHub Actions verify.yml。
- 未跑单测、未真机；测试运行期结果未验证。
- 无跨模块挂账问题（§七交接为空）。

## 5. 给下任的一句话提醒

**必须回仓库复核**：若 CI 复核后本文件仍红，先重读 `ComponentStateMachine.kt:27-48`（七态）与 `:57-91`（十一事件）的成员归属，不要照抄本报告的归类；红单行号以基线 `1e623c0f` 为准，工作树漂移后先 `sed -n` 复核落点再动手。本单只改了限定符前缀，起点态 / 终点态期望值未动——若后续有人动了期望值，需单独核对是否违反「不改期望值」红线。
