锚点卡：docs/锚点/事故-commit-tree误删-20261208.md

# 事故 · commit-tree 提交把并发写手新增的 13 个文件整批删掉（2026-12-08）

## 一、事故现象

我为「9 份验收报告补『新发现问题』节」做提交时，改用 `commit-tree` 路径以绕开 HEAD ref 竞争，结果写出的一笔提交（`21698cf4c`）在 diff 里出现 **13 个 `D`**：

- `core/src/main/java/io/legado/app/core/host/{inkpalegreen12,readingchartarium12,shelfmeniscus11}/{Host,Model,Stats}.kt`（9 个）
- `core/src/test/java/io/legado/app/core/host/{inkpalegreen12,readingchartarium12,shelfmeniscus11}/{ChalkRingHostTest,SheetRingHostTest,SpanRingHostTest}.kt`（3 个）
- `docs/写码-W630-批单-shelfmeniscus11-inkpalegreen12-readingchartarium12-20261208.md`（1 个）

这 13 个文件是并发写手在同一工作区刚提交的 W630 三包（`06b625d79`）。

## 二、根因

```bash
git read-tree HEAD          # ① 读的是当时 HEAD（假设为 X）
...
P=$(git rev-parse HEAD)     # ② 期间并发写手推了 06b625d79，这里取到的是 06b625d79
TREE=$(git write-tree)      # ③ 树是基于 X 的 index + 我的 9 份 → 不含 06b625d79 的 13 文件
git update-ref HEAD $C $P   # ④ old value 用 P 正好匹配 → 原子替换成功，无报错
```

`read-tree` 与 `rev-parse HEAD` 之间是竞态窗口。并发写手的提交频率是每 3–6 分钟一笔，窗口虽小但必中。`update-ref` 的 old value 用 `P`（新 HEAD）反而让 CAS 检查失效——它检查的是「当前 HEAD 是否等于 P」，而 P 正是当前 HEAD，于是原子替换成功，把「按旧树重建」的结果写成了新 HEAD。

## 三、影响面与止损

- 影响：`06b625d79` 新增的 13 个文件在 `21698cf4c` 之后的树里消失，若继续向上叠加，W630 三包会永久丢失（工作区磁盘上仍存在，但 git 树里没有）。
- 止损：`cde9fda9d` 从 `06b625d79` 精确取回这 13 个路径，`git diff --stat 06b625d79 HEAD -- <13 路径>` 为空（逐字节一致）。
- 副作用确认：期间并发写手的 `47014bbf0`（W622 三包 BUCKET_COUNT 前向引用清零）经 `git diff --name-status 47014bbf0^ 47014bbf0 | grep -c '^D'` = 0，未被连带影响。

## 四、二阶、三阶影响推演（含「改坏」反推）

- 改坏反推一：若我当时只看「commit 成功、sha 变了」就 push，13 个文件的丢失会直接进远端，且因为提交信息写的是「补文档」，没人会怀疑它删了代码——这类「提交信息与内容不符」的破坏最难被发现。
- 改坏反推二：如果我改回用 `git commit`（它自己读 HEAD），ref 竞争会以 fatal 报错形式出现，是**安全失败**；而 `commit-tree` + `update-ref` 是**静默成功**，更危险。这条已在规则 R-5 固化。
- 二阶：并发写手与我在同一 `.git`、同一工作区，任何「先取快照、后写引用」的操作都有窗口；正确做法是让 git 自己在一个原子操作里完成「读 HEAD + 写提交」。
- 三阶：这类事故与 2026-11-30 的空树提交（`docs/事故-空树提交-2026-11-30.md`）是同一根因家族的第三个变体——空树是「索引为空」，本次是「索引陈旧」。共同点：**提交前后没有任何一道闸比对「树体积/文件集合是否异常变化」**。
- 三阶：W630 三包若真丢了，其 54 条测试与 12 个生产件会静默消失，而 core 测试基线（10426）只查「总数不低于」，不会因为「少 54 条仍 > 10426」而红——**下限基线挡不住批量删除**，这是基线的结构性盲区。

## 五、沉淀为规则

- R-5：**禁止用 `commit-tree` + `update-ref` 做日常提交**。若必须用，`git read-tree HEAD` 与 `git rev-parse HEAD` 必须紧邻（同一行 `&&` 链内且之间无任何可能耗时的命令），且 `update-ref` 的 old value 必须是 `read-tree` 时那一次取到的 sha，不是重新取的。
- R-6：提交后必须比对「本笔 diff 的文件集合」与「我 `git add` 的文件集合」，两者不等立即停止 push。命令：`git diff --name-only <本笔>^ <本笔>` 逐条对照。
- R-7：提交后若 diff 中出现任何 `D` 而我本意不是删除，视为最高级事故，先恢复再谈其他。
- R-8：并发写手存在时，优先用 `git commit`（安全失败优于静默成功），宁可多试几次。

## 六、新发现问题

1. `commit-tree` + `update-ref` 的 CAS 检查形同虚设（old value 用新 HEAD 时恒通过） —— 已入队（本文件 R-5，建议在调度守则里禁掉该提交路径）。
2. core 测试基线只查下限，对「批量删除但仍高于基线」无感知 —— 已入队（R-8 之外的结构性问题，建议补一道「单笔提交新增/删除文件数超阈值即红」的闸）。
3. 提交信息与实际内容不符的破坏最难被发现（本笔自称「补文档」却删了 13 个代码文件） —— 已入队（R-6 的直接动因）。
4. 与 2026-11-30 空树事故同源（都是「提交前后无树体积校验」） —— 已闭环（两份事故记录已互链，规则合并到 R-1~R-8）。

## 七、守则回执

结论：`21698cf4c` 误删 W630 三包 13 文件，已由 `cde9fda9d` 逐字节恢复；根因是 `read-tree` 与 `rev-parse HEAD` 之间的竞态让 `update-ref` 的 CAS 失效；已沉淀 R-5~R-8。

- W9（每处改动贴真实输出）：§一 的 13 条 `D` 为 `git diff --name-status 21698cf4c^ 21698cf4c` 原文；§三 的恢复一致性为 `git diff --stat 06b625d79 HEAD -- <13 路径>` 空输出。
- W10（计数现场实测）：`git diff --name-status 47014bbf0^ 47014bbf0 | grep -c '^D'` = 0 实测。
- W13（禁本地编译）：本单零 gradlew/gradle/javac/kotlinc。
- W17（交付前自检）：单项自检（13 文件逐条 diff）+ 整体自检（9 份报告节在位、W630 三包 9 个 main 件在 HEAD）。
- 回执锚点：`core/src/main/java/io/legado/app/core/host/inkpalegreen12/Host.kt:1`；`docs/写码-W630-批单-shelfmeniscus11-inkpalegreen12-readingchartarium12-20261208.md:1`；提交 `06b625d79` / `21698cf4c` / `cde9fda9d`；命令 `python3 data_scripts/check-report-fields.py docs/事故-commit-tree误删-20261208.md`。
