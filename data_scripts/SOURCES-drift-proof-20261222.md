# SOURCES 总账漂移清零证明（2026-12-22，槽6）

## 基线与口径

- 基线提交：`49bc7030744749b805bb1f4d7a6dba3144ba7294`
- 对账对象：`data_scripts/_cache/SOURCES.tsv`（_cache 源快照总账）与基线树内 `data_scripts/_cache` 跟踪文件集合。
- 树内集合取 `git -c core.quotepath=false ls-tree -r --name-only 49bc... -- data_scripts/_cache`，共 **19,143** 个文件、按 Git blob 体积合计 **2,182,148,802 字节（约 2,081.06 MB）**。

## 对账结果（零漂移）

- 旧总账数据行：**33,837**（无重复路径、无字段格式坏行）。
- 交集保留：**18,530** 行——路径在基线树内，旧行的 bytes/sha256/kind 逐字沿用，未重算。
- 删除孤儿行（树中不存在）：**15,307**，按 kind/verdict 分布：
  - `clone/REPO` 3,701
  - `snapshot/REPO` 11,600
  - `clone/OUT-OF-REPO` 3
  - `snapshot/OUT-OF-REPO` 3
- 补登未登记文件：**613** 个——bytes/sha256 取自基线 blob（批量 `git cat-file --batch`，仅对这 613 个小件读取，未全量重算 2GB）；kind/verdict 沿用 `index-sources.py` 约定：`clone`/`snapshot`/`lockfile` 前缀，50MB 以下记 `REPO`、以上记 `OUT-OF-REPO`。补登目录分布：大清一統志-20261205 212、慧琳一切經音義-20261205 101、明一統志-20261205 93、方輿勝覽-20261205 73、類篇-20261205 48、玄應一切經音義-20261205 26、集韻-20261205 12、source-probe-20261205 10、洛陽伽藍記-20261205 8、龍龕手鑑-20261205 6，其余 yixiangkaocheng / mca-platform / stats-bureau / geonames-cn-probe / tianditu / cpc 及若干 unreachable、state/evidence 小文件 34。
- 新总账：**19,143** 行。

## 零漂移核验

- 新总账路径集合 − 基线树集合 = **0**（无孤儿行）。
- 基线树集合 − 新总账路径集合 = **0**（无未登记文件）。
- 全部行字段合法：4 列、bytes 为非负十进制、sha256 为 64 位小写十六进制、kind 含合法 verdict；无重复路径。
- 抽 5 个补登文件用 `git show 49bc...:path` 重算 sha256，与总账一致；补登文件体积与 `git ls-tree -l` 记录逐件相符。

## 两点口径说明

1. 自指行豁免：总账自身 `data_scripts/_cache/SOURCES.tsv` 记录的是**基线快照**的体积/摘要（5,122,337 字节）；总账改写后工作树内容必然不同，门禁对自指行只要求在册，不参与实时摘要比对（见门禁脚本 `LEDGER_SELF` 豁免分支）。
2. 保留行不重算：18,530 条保留行的 bytes/sha256 沿用旧账，未对 2GB 源件全量重算；如需灾后逐件复核，手动执行 `python3 data_scripts/check-sources-ledger.py --verify-hashes`。

## 门禁脚本

- 文件：`data_scripts/check-sources-ledger.py`
- 用途：机械判总账与树内 _cache 集合漂移、字段合法性；CI 可手动调用，未改动 `.github/**`。
- 退出码：0 PASS（集合一致且字段合法）；1 FAIL（孤儿/未登记/重复/字段非法）；3 ENV（总账缺失或不可读）。
- 用法：
  - `python3 data_scripts/check-sources-ledger.py`（默认：集合 + 格式校验，不读 2GB 源件内容）
  - `python3 data_scripts/check-sources-ledger.py --verify-hashes`（可选：逐件重算 bytes/sha256，供灾后复核）

## 复核（20261222，基线 a49fe36253c33fb0c11d6266bf52edb77225cb5f）

- 复核口径：`git -c core.quotepath=false ls-tree -r --name-only a49fe -- data_scripts/_cache`，树内 **19,143** 个文件。
- 暂存总账 **19,143** 行；孤儿行 **0**、未登记文件 **0**、字段错误 **0**、重复路径 **0**（门禁 `check-sources-ledger.py --rev a49fe` 同口径判定）。
- 抽样 3 件（明一統志 KR2k0008_016.txt、mca-platform map.html、terrarium z5/25/2.png）用 `git show a49fe:path` 重算 sha256，与总账一致。
- a49fe 相对 49bc 的 8 处改动均在 app 调试打印文件，`data_scripts/_cache` 树内 blob 未变；故 49bc 口径重建的总账可直接沿用。
- 基线提交自带总账仍为旧版 33,837 数据行（含 15,307 孤儿），本槽以暂存重建版替换；未对 2GB 源件全量重算摘要。
