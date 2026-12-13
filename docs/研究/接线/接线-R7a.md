# 接线 R7a：两个新 Compose 面板 dialog 骨架 import 归位（最小改动）

## 概览

- 交付引用：`refs/heads/integ/R7a`；开工实测锚定 `main` =
  `9509aaaa335db1202419ed986c72088fac1b6093`（`git rev-parse main` 实测）。提交落盘时 `main` 已由另一槽推进至
  `ba8ca094182cb783ef4015bc1b8a42736aa957b2`（其父即 `9509aaaa3`）；`R7a` 父提交 = `ba8ca0941`，两件源码在该提交中未被改动（与 `9509aaaa3` 落盘 md5 复核一致：`cf157e54…` / `42d505db…`）。
- 改动范围（仅清单内 2 件源码 + 本回执 A 件）：
  - `app/src/main/java/io/legado/app/ui/font/FontSelectPanel.kt`
  - `app/src/main/java/io/legado/app/ui/highlight/edit/HighlightRuleEditPanel.kt`
- 修法：把误引到父包 `io.legado.app.ui.components` 的 Dialog 骨架符号，import 路径补回子包 `io.legado.app.ui.components.dialog`；表单字段、回调签名一概未动；未补造任何不存在的符号。
- 验收口径：未跑本地编译（禁 gradlew / gradle / javac / kotlinc），编译以云端 CI 为准。

---

## 一、逐条：行号 → 根因 → 改前 → 改后 → 依据

### 1. `ui/font/FontSelectPanel.kt`

根因：`DialogPanel` / `DialogHeader` / `DialogIconButton` 三件骨架符号实际定义在子包 `io.legado.app.ui.components.dialog`（`DialogScaffold.kt`）；本文件误从父包 `io.legado.app.ui.components` 引用，父包无同名符号，清单报 `Unresolved reference`（26/27/28 行 import；73/74/78/79/80 行调用点）。

| 行号 | 改前 | 改后 |
| --- | --- | --- |
| 26 | `import io.legado.app.ui.components.DialogHeader` | `import io.legado.app.ui.components.dialog.DialogHeader` |
| 27 | `import io.legado.app.ui.components.DialogIconButton` | `import io.legado.app.ui.components.dialog.DialogIconButton` |
| 28 | `import io.legado.app.ui.components.DialogPanel` | `import io.legado.app.ui.components.dialog.DialogPanel` |

依据：
- `DialogScaffold.kt` 包声明为 `package io.legado.app.ui.components.dialog`；`DialogPanel` / `DialogHeader` / `DialogIconButton` 均为该文件内 public `@Composable` fun。
- `git grep` 实测父包 `ui.components` 根目录各 kt 文件无任何 `Dialog*` 符号声明（无同名双轨）。
- `ComponentTokens` 确属父包 `ui.components`（`ComponentTokens.kt`），故 25 行 import 保持不动。

`@Composable` 上下文核对：
- 顶层 `fun FontSelectPanel(...)`（64 行）已有 `@Composable`；私有 `fun FontRow(...)`（98 行）已有 `@Composable`。
- 清单 84:9「@Composable invocations can only happen from the context of a @Composable function」系符号未解析导致的连锁误报：import 归位后，调用点所处外层函数本就是 `@Composable`，无需补注解，亦未补。

### 2. `ui/highlight/edit/HighlightRuleEditPanel.kt`

根因：同上，`DialogCheckRow` / `DialogFooter` / `DialogHeader` / `DialogPanel` / `DialogTextField` 误从父包引用，实际定义在 `ui.components.dialog` 子包（清单 20–24 行 import；81/82/84/88/94/100/108/113/118/124/173 行调用点）。

| 行号 | 改前 | 改后 |
| --- | --- | --- |
| 20 | `import io.legado.app.ui.components.DialogCheckRow` | `import io.legado.app.ui.components.dialog.DialogCheckRow` |
| 21 | `import io.legado.app.ui.components.DialogFooter` | `import io.legado.app.ui.components.dialog.DialogFooter` |
| 22 | `import io.legado.app.ui.components.DialogHeader` | `import io.legado.app.ui.components.dialog.DialogHeader` |
| 23 | `import io.legado.app.ui.components.DialogPanel` | `import io.legado.app.ui.components.dialog.DialogPanel` |
| 24 | `import io.legado.app.ui.components.DialogTextField` | `import io.legado.app.ui.components.dialog.DialogTextField` |

依据：
- `DialogScaffold.kt` 内 public `@Composable`：`DialogCheckRow` / `DialogFooter` / `DialogHeader` / `DialogPanel` / `DialogTextField`，签名与本件调用实参一一对应。
- 父包根目录 `git grep` 实测无 `Dialog*` 声明；`ComponentTokens`（19 行）留父包 import 不动。

`@Composable` 上下文核对：
- 顶层 `fun HighlightRuleEditPanel(...)`（67 行）已有 `@Composable`；文件内无私有 composable 辅助函数。
- 清单 84:9 连锁误报同理：外层函数已是 `@Composable`，import 归位后上下文即合法，未补注解。

---

## 二、二阶影响

1. 本次只改 import 解析路径，未触碰任何 fun 签名、表单状态字段、回调 lambda 类型；宿主既有调用点不受影响，无源码级二进制兼容问题。
2. 未新增 Gradle / 第三方依赖；未另起第二套弹窗骨架，不存在双轨并存；父包错误引用全部归位子包，不留兼容层。
3. 本两件 `package` 分别为 `ui.font`、`ui.highlight.edit`，与 `dialog` 子包不同包，import 必须保留（同包才需删多余 import）；本次未删任何 import，仅补包段。
4. 其余同型错误 import 仍在 manga / read 族面板及 `SourceLoginPanel.kt` 等文件中，属其他槽位范围，本件未动；`SourceLoginPanel.kt` 明确排除，未读其机制、未改其代码。
5. 未碰排版引擎、PageView、Manifest、Room、SourceLoginPanel；未改任何业务表单与回调。

## 三、纪律自证

- 基线复核：开工 `git rev-parse main` = `9509aaaa335db1202419ed986c72088fac1b6093`；提交时 main = `ba8ca094182cb783ef4015bc1b8a42736aa957b2`，本槽未对 main 执行任何 update-ref / reset。
- 源码读取一律 `git show main:<path>`，未采信 rescue 工作树快照；两份基线快照 md5 与 main 落盘值一致后再改。
- 写回口径：scratch 全文 → `git hash-object -w` → `GIT_INDEX_FILE=docs/研究/接线/工作区/idx-R7a git read-tree main` → `update-index --add --cacheinfo` → `write-tree` → `commit-tree -p main -m "fix R7a panel dialog imports"` → `update-ref refs/heads/integ/R7a`；回执 A 件进同一分支。
- 未执行 checkout / worktree / merge / reset / 工作树 `rm`；未动 `main`；未 push。
- 未跑 `gradlew` / `gradle` / `javac` / `kotlinc`；编译只走云端 CI。
- 符号真实性：本两件所用 8 个 Dialog 符号均在 `DialogScaffold.kt` 内实测存在，无硬造；无「真不存在」需登记的阻塞符号。

## 四、阻塞项与残留

- 阻塞项：无本地编译验证（纪律禁止本地编译），最终以云端 CI 绿 + 单测全绿为准。
- 残留：其他文件同型错误 import 未在本件处理，需对应槽位各自修归位；本件 diff 面仅限上述 2 件源码 import 行。
