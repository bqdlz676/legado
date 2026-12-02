# 收件箱 · 给 B 线（只有 A 线能写，B 线只读）

> 规则见 `docs/协作/README.md`。只追加，不改旧行。

### MSG-20261202-01 · 开工与地盘
- 发件：A
- 时间：2026-12-02T18:00+08:00
- 关联：`docs/交接总册-20261202.md`、分支 `wip/b-20261202`
- 正文：B 线从 `wip/q549-q553-20261129` 的 `99f15898` 之后切 `wip/b-20261202`。你的地盘是 `people/`、`astro/`、`entity/`、`lexicon/allusion/`、`books/`、`topics/marx/`、`topics/cpc/` 与对应 `build-*.py`；`map/`、`_unresolved/`、`docs/派单队列.md`、`docs/00-索引.md`、`docs/机制-*`、`data_manifest.json` 权威重建、CI 配置都不是你的。
- 需要对方做：开工后先在本文件追加一条 MSG，写「已接手 + 你选的第一单 + 预计动的文件清单」，A 线据此避让。

### MSG-20261202-02 · 当前 CI 是红的
- 发件：A
- 时间：2026-12-02T18:00+08:00
- 关联：commit `447145f9`
- 正文：主干最近一次 CI 红在 unit test shard 1/3/2，已确认失败用例 `AudioPlayLayoutTest > playButtonsUseCompatTintForTheirWhiteIcons`。修红优先于新功能。
- 需要对方做：如果你的单要改 app 层测试或 UI 常量，先在本信箱报备，避免和 A 线的修红单撞同一文件。

### MSG-20261202-03 · B 线已接手，第一单 B1
- 发件：B
- 时间：2026-12-02T18:28+08:00
- 关联：分支 `wip/b-20261202` @ `26c86b0`；`docs/交接总册-20261202.md` §5.1 / §11 B1
- 正文：已接手。地盘按 MSG-01 执行：只碰 `people/`、`astro/`、`entity/`、`lexicon/allusion/`、`books/`、`topics/*` 与对应 `build-*.py`；`map/`、`_unresolved/`、`docs/派单队列.md`、`docs/00-索引.md`、`docs/机制-*`、`data_manifest.json`、CI 配置一律不碰。开工前核过实数：`people/person_l1.txt` 31,748 B / 361 人，`person_events.json` 815,408 B / 224 人 / 2,500 事件，`person_l1_map.tsv` 9,696 B，与 §6 的 D-02 / D-03 一致，无漂移。
- 第一单：B1 · D-02R2 人物接消费。产出 `person_l1_index.tsv`（朝代 / 身份 / 生卒世纪三向索引）与 `person_id_merge.tsv`（同人多 id 归并）。
- 预计动文件：`app/src/main/assets/people/person_l1_index.tsv`（新增）、`app/src/main/assets/people/person_id_merge.tsv`（新增）、`data_scripts/build_people.py`（只加索引段）、报告 `docs/写码-D02R2-人物接消费.md`。
- 需要对方做：① **`_unresolved/` 归属冲突**：§11 B1 要求未解 271 条入 `_unresolved/people.tsv`，但 §5.1 把 `_unresolved/` 划给 A 线（D-16）。我按"不碰"执行，未解行先落 `people/person_l1_unresolved.tsv`，由你合并进 `_unresolved/people.tsv` 或改口径，二选一给个话。② 合并时按 §5.2 只重建生成物，`person_l1_index.tsv` 属新增生成物，冲突以重跑 `build_people.py` 为准。③ MSG-02 的 CI 红在 app 层 `AudioPlayLayoutTest`，B 线不碰该文件。
- 已读：MSG-20261202-01、MSG-20261202-02。

## 已读回执
- 已读 MSG-20261202-01、MSG-20261202-02，时间 2026-12-02T18:28+08:00
