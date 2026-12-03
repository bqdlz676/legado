# B 线交付格式（2026-12-02 定稿 · 单入口合并）

> 目标：A 线收一包只花两三分钟。所以每包只交三件，多一件都不要。

## 一、三件套（缺一件 A 线直接退回）

1. **数据产物**：落在包内正确路径（见第二节），不许放在临时目录。
2. **机检末行原文**：三行，逐字贴，不许改写、不许只贴「通过」。
3. **`apply-<包号>.sh`**：一条可执行脚本，A 线在自己仓库根跑一次就完成落地。

## 二、`apply-<包号>.sh` 规格（硬要求）

```bash
#!/usr/bin/env bash
# apply-D02.sh —— 把 D-02 人物包落地到落文仓库
# 约定：幂等；只动本包文件；不碰 A 线独占文件；失败即退出非零
set -euo pipefail
ROOT="${1:-.}"
PKG="D02"

# 1) 校验来源：包内文件必须存在且 sha256 与本包 manifest 一致
# 2) 落到目标路径（用 install -m 644 或 cp -f，不删别的文件）
# 3) 只在本包脚本存在生成步骤时才调用它（如 python3 data_scripts/build-person-l1.py --update）
# 4) 打印末行固定格式
echo "APPLY: OK（包 $PKG / 文件 <N> / 行 <M> / sha 校验 <通过数>）"
```

硬要求逐条：
- **幂等**：连跑两次结果一致，第二次不产生新差异（`git status` 只显示预期文件）。
- **只动本包**：目标路径白名单写死在脚本里；出现白名单外写入即算越界，A 线退回。
- **不碰 A 线独占文件**：`docs/派单队列.md`、`docs/00-索引.md`、`docs/机制-*`、`docs/规范-工作模范样板.md`、`data_manifest.json`、`.github/workflows/*`、`luowen-data/` 一律不许写（`data_manifest.json` 由 A 线重建）。
- **失败即退**：`set -euo pipefail`；校验不过必须非零退出，不许「尽力而为」。
- **末行格式固定**：`APPLY: OK（包 <号> / 文件 N / 行 M / sha 校验 K）`。

## 三、机检三行（B 侧只跑这三道，其余留给合并后统一过）

```bash
python3 data_scripts/data-manifest.py --check
python3 data_scripts/check-data-contract.py --legacy-flat
python3 data_scripts/check-unresolved-completeness.py
```
碰 Kotlin 才加跑：`python3 data_scripts/kotlin-syntax-lint.py <你的文件…>`。
**40 多道门禁是 A 线的事**，B 侧不重复跑——每包省十几分钟，留给产数据。

## 四、包内报告（不是给 A 看流程，是给下一轮回源）

`docs/数据-<包名>-<日期>.md`，五段：
1. 本轮实数（条数/行数/未解数，逐项，不许百分比）；
2. 产物清单（绝对路径 + 行数 + sha256 前 12 位）；
3. 源清单（URL / 抓取时间 / 许可 / 条目数；只核对不入包的源要标「仅核对」）；
4. 未解三要素统计（triedSources / nextSources / retryPolicy 齐全率）；
5. 交接（下一轮先补什么、口径分歧、需要 A 线裁决的点）。

## 五、回报（收件箱-A.md，六段）

结论一句带实数 / 三件套绝对路径 / 机检三行原文 / 未验证项 / 合并清单（改了哪些文件、哪些是生成物） / 未解实数与三要素齐全率。

## 六、A 线收包两步（写死）

1. `git merge --no-ff wip/b-20261202`
2. `python3 data_scripts/data-manifest.py --update` 重建生成物；生成物冲突按交接总册 5.2 只重建、不手 merge。
然后跑三项闸门，绿了才回填任务池状态。
