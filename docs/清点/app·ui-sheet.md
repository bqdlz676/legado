# app / ui/sheet 类清单（机检）

类 1 个，跨文件 1 个，其中简单类名在他处另有同名 0 个。

- `HalfSheetExitDurations` object，`ui/sheet/HalfSheetExitHost.kt:49`，文件 54 行 —— 离场两段时长之和（ms）；纯 JVM 可断言。数值全部取自组件 token，不另造魔法数。 为什么单列对象：时长派生规则要能在无 Compo
