# 反思 · core 无测试件补测 TextNormalizer 与 ShelfState（2026-11-30）

## 1. 做了什么

为 core 两件零测试生产件各补一份纯 JVM 单测：`TextNormalizerTest.kt`（8 条）、`ShelfStateTest.kt`（8 条），生产件零改动；基线 HEAD `1e2888fa`，未做 git 写操作。

## 2. 踩的坑 / 教训

1. **先读源码再定用例，别按任务提示词猜能力**。任务书提示里写了「全角半角」「换行归一」「加入移除重复加入」，但源码实测：TextNormalizer 只做 ASCII 空白 trim + 折叠，没有全角规整；ShelfState 是纯快照，增删动作在 ShelfReducer。照提示词硬凑全角断言 / 增删用例就会绑到不存在的行为上。绕法：先 `sed -n` 读全文，能力清单逐条回流行号，再写用例。
2. **工作树有别的代理未提交改动时，`git diff --stat` 不能当自己的改动清单**。本单 diff --stat 刷出 70 余文件，均属他人；自己的产物只认 `git status --porcelain` 里的 `??` 与显式路径 diff。两件生产件的零改动必须对显式路径单独 `git diff` 确认，不能看 main 目录整体 status（里面混着他人的 ` M SheetHostContract.kt`）。
3. **枚举齐全性断言用 `.entries`（Kotlin 2.4.20），仓内已有先例**（HighlightStyle / ArtifactCategory 等）；不要回退到 `enumValuesOf`。

## 3. 我可能判断错的地方

- `\s+` 在 JVM Kotlin 正则下对全角空格 U+3000 是否折叠，本单未实测（沙箱禁编译）；若 CI 运行环境的正则口径不同，相关边界结论可能要修正。本单刻意没对 U+3000 下断言。
- 测试未在本地跑过绿红，红点推演是源码级推断；实际编译 / 执行结果以云端 CI 为准。
- `ShelfAnchor` / `ShelfState` 的结构相等性来自 data class 语法，未在运行时验证 copy 行为；若后续生产件改成普通 class，用例 6/7 会红（这正是预期守护效果）。

## 4. 遗留未决项

- 审计 §4-2/3/4/5 四件（CardAppearanceProvider / ClockPort / FontSourcePort / EntityProvider）未补测，留待后续派单。
- TextNormalizer 当前 app 侧零调用点，测试是回归预留网；接线时需另验归一规则是否满足真实排版链路需求。
- app 侧 `ExploreShowViewModel.kt:388` 私有同名 `ShelfState` 碰撞，接线单须消歧。

## 5. 给下任的一句话提醒

接手本模块时，先回仓库核 `TextNormalizer.kt:20-21` 与 `ShelfState.kt:90/:106` 的当前实现，不要照抄本反思里的能力清单——生产件若被后续单子改过，断言值必须重新对源码复核；全角空白行为在跑通 JVM 实测前不要写死结论。
