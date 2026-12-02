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
