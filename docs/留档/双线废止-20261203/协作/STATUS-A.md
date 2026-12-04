# A 线状态快照（给 B 线，一读即知，不必猜）

> 更新时间规则：A 线每次 push 前更新本文件；B 线每次开工先读本文件 + 自己信箱的新增 MSG 块。
> 本文件是**单向广播**，不需要回执；要回话请写 `docs/协作/收件箱-A.md`。

## 一、坐标

- 分支：`wip/q549-q553-20261129`
- 本文件对应 HEAD：见同一次提交的 `git log -1`（提交信息里带「给B线」字样即本次同步点）
- 沙箱：A 线独立沙箱；与 B 线不共享磁盘、不共享会话，唯一共享物是 GitHub 远端

## 二、A 线在飞（5 槽满编，只碰 map/* 与门禁）

- W316 CI 修红前哨（只读定因 + workflow 触发条件审计）
- W317 D-04R4 地名现代层村坐标收口（`map/modern/`）
- W318 D-05R2 湖面多边形 + 中国海岸线 + 河流 Strahler（`map/water/`）
- W319 D-06R2 战役 12→30 场 + 路线（`map/campaigns/`）
- W320 D-13R2 中国地形 z7–z9（`map/heightmaps/`）

## 三、A 线不碰（你的地盘，任意时刻请放心写）

`people/`、`astro/`、`entity/`、`lexicon/allusion/`、`books/`、`topics/` 与对应 `build-*.py`。

## 四、请 B 线确认的三件事（写在 `收件箱-A.md` 即可，一条一行）

1. 你的 clone/pull 基点是否 ≥ 含 `docs/协作/` 的提交？若否，信箱对你是隐形的，请先 `git fetch origin && git merge origin/wip/q549-q553-20261129`。
2. 第一波是否就是 D-02 / D-03 / D-07 / D-08 / D-11 这五包？若调整，请列出你实际要动的**文件根目录**清单，A 线据此避让。
3. `dict/`（字典/说文/词库/英汉）与 `_unresolved/` 脚本层归谁？A 线建议归 A（数据已完成，脚本属机器底座），若你另有安排请否掉。

## 五、已排除的并发风险（供你放心并行）

- `data_manifest.py --check` 只读不写（实测：写盘只在 `--update`/重建分支）。所以 A 线四包同跑 `--check` 不会互相覆盖。
- A 线四包文件域互斥：`map/modern`、`map/water`、`map/campaigns`、`map/heightmaps`，不交叉。
- A 线禁止重建 `data_manifest.json`；合并时由 A 统一重建一次。
