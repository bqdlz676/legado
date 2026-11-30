锚点卡：docs/锚点/修复-Sheet契约closable与阈值口径-2026-11-30.md

# 修复 · Sheet 契约两处缺口：closable 漏闸（X-1）与阈值严格性未明文（M-2）

## 一、问题来源

`docs/审计-core测试期望与契约一致性-2026-11-30.md` 在通读 196 条 core 测试、534 条断言后判出：
高危 0 条，中危 3 条（M-1 / M-2 / M-4），跨模块 1 条（X-1：`SheetHostContract.kt` 的 Release 与 Drag 未校验 `closable`）。
本单处置其中**不需要产品裁决就能定性的两条**：M-2（契约文字不精确）与 X-1（契约与实现冲突）。

## 二、X-1：Release 分支漏校验 closable（实为缺陷，非口径问题）

### 事实

- 契约原文 `core/src/main/java/io/legado/app/core/host/SheetHostContract.kt:33`：
  `@param closable 当前是否可关（加载 / 禁用等降级态不可由拖拽/返回键关掉）`。
- 实现：BackPressed 分支 `:188` 有 `if (state.open && state.closable)`；
  而 Release 分支原为 `} else if (shouldDismiss(state.progress, action.velocityPxPerSec)) {`，**没有 closable 前置**。
- 后果：`open=true, closable=false` 时，拖到 5% 占屏再松手 → `shouldDismiss(0.05f, 0f)` = true → Sheet 被关掉。
  core 是「规则收口处」，视觉层按设计不许自己改状态，所以视觉层拦不住。

### 修法（一行条件 + 两行注释）

`SheetHostContract.kt:174` 改为：

```kotlin
} else if (state.closable && shouldDismiss(state.progress, action.velocityPxPerSec)) {
```

不关闭时仍走原有「回弹到全升锚点」分支，`progress = 1f`。
Drag 分支不动——它只跟手改 `progress`，不产生关闭。

### 测试

`core/src/test/java/io/legado/app/core/host/SheetHostContractTest.kt:137` 新增
`展开但降级不可关时拖到底松手仍不关闭`：`open=true, closable=false` → `Drag(0.05f, 0f)` → `Release(0f)`，
断言 `open` 仍 true、`progress = 1f`、`closable` 原样 false、`contentSlots` 不变。

## 三、M-2：三个阈值常数的严格性未在 KDoc 写明（文书修正）

### 事实

`SheetHostContractTest.kt` 的三条临界等值用例（`:86` / `:95` / `:104` 一带）锁的是严格 `<` / `>`：
恰等于 `0.15f` 不关闭、恰等于 `600f` 不关闭、恰等于 `0.60f` 时速度达标也不关闭。
但三个常数的 KDoc 只给数值，没写含不含等号，后人读 KDoc 无法判断等值该关该留。

### 修法（只加注释，值不动）

`SheetHostContract.kt` 三处 KDoc 各补一行：

- `:93` `判据为严格 fraction < DISMISS_THRESHOLD：恰等于 0.15f 不算达标、回弹`
- `:97` `判据为严格 velocity > DISMISS_VELOCITY_PX_PER_SEC：恰等于 600f 不算达标`
- `:101` `判据为严格 fraction < MAX_HEIGHT_FRACTION：恰等于 0.60f 时若速度未达标则不关闭`

`grep 'DISMISS_THRESHOLD: Float = 0.15f'` 仍在，取值、算子、迁移逻辑一字未动。
M-2 的实质是「契约文字不精确」而非「实现与契约冲突」，所以补文字不补代码。

## 四、二阶、三阶影响推演（含「改坏」反推）

- **改坏反推一**：若把 Drag 分支也加 closable 守卫（拒绝更新 progress），则降级态下视觉层发来的跟手事件全部被吞，
  拖动时 Sheet 不动，用户会以为卡死——比「拖了但松手回弹」更差。故只改 Release。
- **改坏反推二**：若把 closable 改成「Release 时若 false 则直接 Close」，则降级态一松手就消失，
  比原缺陷更严重。故走「回弹保持」而不是「强制关闭」。
- 二阶：视觉层若已自行禁用拖拽手势，本修复是冗余但无害；若没禁用（当前无证据表明禁用了），本修复是唯一防线。
- 二阶：`HostState.closable` 只在 `:48`（默认 true）与 `:146`（Open 动作置 true）赋值，
  即「closable=false 只能由外部构造」——说明设计本意就是「宿主可以在展开后把 Sheet 锁住」，本修复让这个锁真正生效。
- 三阶：app 侧 `InkBottomSheet` / `InkHalfSheetBare` 有自己的 `shouldDismiss`（`HalfSheetModel.kt:80`），
  不含 closable 概念，故本修复不改 app 行为，只改 core 契约的语义正确性；接线时需在 app 侧把 closable 传进来才生效。
  这条已在 §六 交接。
- 三阶：core @Test 从 196 涨到 200（D20 返工 3 条 + 本条 1 条），基线 `core-test-baseline.json` 仍是 196，
  CI 会打 notice（不强红）。待 Q-757 / Q-758 全部收口后统一同步基线，避免三头并发改同一标量。

## 五、验证

- `grep -n "state.closable && shouldDismiss" core/src/main/java/io/legado/app/core/host/SheetHostContract.kt` → `:174` 命中。
- `grep -n "展开但降级不可关时拖到底松手仍不关闭" core/src/test/java/io/legado/app/core/host/SheetHostContractTest.kt` → `:137` 命中。
- `grep -c "@Test" core/src/test/java/io/legado/app/core/host/SheetHostContractTest.kt` = 20（原 19）。
- `grep -rc "@Test" core/src/test --include=*.kt | awk -F: '{s+=$2} END {print s}'` = **200**。
- `python3 data_scripts/kotlin-syntax-lint.py` → `KOTLIN-LINT: PASS（43 个文件）`。
- 禁本地编译遵守：零 gradlew/gradle/javac/kotlinc；编译与单测真值待云端 CI。

## 六、新发现问题

1. **已入队**：app 侧 `InkBottomSheet` / `InkHalfSheetBare` 的 `shouldDismiss` 不含 closable 概念，
   本修复在 core 生效后，接线层必须把 closable 传入 core reducer 才有实际效果，否则两条路径并存。状态：已入队。
2. **待裁**：M-1（`FontResolvePolicyTest.kt:39` 链首语义）与 M-4（`GlobeLodPolicyTest.kt:40` morph 重置）
   仍需产品口径，本单不碰。状态：待裁。
3. **已闭环**：X-1 与 M-2 本单处置完毕。状态：已闭环。

## 七、守则回执

结论：X-1 是**真缺陷**（契写明「不可由拖拽关掉」，实现只挡了返回键），已修 `:174` 并补 1 条测试；M-2 是**契约文字不精确**，已补 3 行 KDoc、值与逻辑未动。

- W9（每处改动贴真实输出）：§五 六条 grep/lint 全部为实跑输出。
- W10（计数现场实测）：core @Test 196→200 为 `grep -rc | awk` 实测，非估算。
- W11（两道独立验收）：本单为写入方，需另派验收复核「改了 core 行为是否符合契约、测试是否真锁契约」；本单不自我背书。
- W13（禁本地编译）：零 gradlew/gradle/javac/kotlinc。
- W14（裁决给回退条件）：X-1 的回退条件 = 若产品口径认为「降级态允许拖拽关闭」，则撤 `:174` 的 closable 前置并改 KDoc；M-2 的回退条件 = 若上游 `HalfSheetModel.kt:80-84` 改为含等号，则三行 KDoc 与三条等值用例需同步改。
- W17（交付前自检）：单项自检（六条 grep）+ 整体自检（lint PASS + 三闸 PASS）。
- 回执锚点：`core/src/main/java/io/legado/app/core/host/SheetHostContract.kt:174`；`core/src/test/java/io/legado/app/core/host/SheetHostContractTest.kt:137`；`docs/审计-core测试期望与契约一致性-2026-11-30.md:1`；提交 `f46c32b1` / `b4fd3496`；命令 `python3 data_scripts/check-report-fields.py docs/修复-Sheet契约closable与阈值口径-2026-11-30.md`。
