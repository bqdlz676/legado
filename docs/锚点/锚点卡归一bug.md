# 锚点卡 · 锚点卡归一 bug（R1 主对象键 ↔ 卡文件名键归一不对称）

> 配套报告：`docs/修复-锚点卡归一bug.md`；归属门禁 ⑲ 锚点卡守卫 / M-08 编号↔锚点卡反查 `data_scripts/check-anchor-card.py`。
> 事故性质：判据层归一 bug，不是报告缺陷；三份在册报告的卡文件真实存在、首行指针已指向，仍被 R1 判红。

## 一、事实锚点（文件:line，改后实录）

- 共用编号语法片段：`data_scripts/check-anchor-card.py:63`（`_TOKEN` = 族 + 数字 + R 轮次 + 小写子号；主对象抽取 `ID_RE:64` 与卡文件名归一 `card_index:126` 共用同一套）。
- 父子号拆分：`data_scripts/check-anchor-card.py:102`（`_split_token()` 拆父号归一 / 子号归一，无后端子号为空串）。
- 卡索引建桶：`data_scripts/check-anchor-card.py:110`（`card_index()` 按父号归一建桶；无在册族号的中文主题卡/别名号卡键独占，不再挤入「修复」公共桶）。
- 覆盖比对：`data_scripts/check-anchor-card.py:138`（`card_covers()`：父号相等 + 子号不冲突；两侧都带子号必须相等，任一侧缺子号父号层即匹配）。
- 主对象取号：`data_scripts/check-anchor-card.py:158`（`main_object_id()`：文件名首号 → 自报卡文件名编号；都取不到 R1 跳过，不从散文正文兜底采号）。
- R1/R2 接线：`data_scripts/check-anchor-card.py:239`（R1 主对象反查改走 `card_covers`）；`data_scripts/check-anchor-card.py:251`（R2 次要提及同口径）。
- 双向自测回归夹具：`data_scripts/check-anchor-card.py:387-419`（子号命中、兄弟子号不共桶、别名号不假红三例）。

## 二、可测判据

1. `python3 data_scripts/check-anchor-card.py --selftest` 末行 `[selftest] 夹具已自删，双向自测通过。`，rc=0。
2. 三份目标单 `docs/修复-N05-g51-两脚本selftest.md`、`docs/修复-N05-g80-K归类.md`、`docs/修复-㊷白名单与selftest.md` 单独 `--strict` 判定 `汇总: PASS=3 FAIL=0（共 3 份）`。
3. 缺卡负样本（报告式文件名、指向不存在的卡）必须 R1 判红、rc=1；临时文件用完即删。
4. 全仓 748 份修复/验收/实现/清理报告逐份对照 HEAD 版脚本：绿转红 = 0；红转绿仅为归一假红件，未放宽任何既有判据。

## 三、边界

- 只动 `data_scripts/check-anchor-card.py` 的归一与取号逻辑、selftest 夹具；未改判据①（锚点卡路径存在性）、判据②（验收逐字引文）、R2 降级口径、R3 孤儿卡口径。
- 未动 `rule-gate.sh` / `gate-levels.json` / 任何基线 JSON；未跑 gradle/gradlew/javac/kotlinc；未做 git add/commit/push。
- 存量 10 份体例不合格报告（缺首行锚点卡路径等）属另一闸 `check-report-fields.py` 的存量债，本单不收口。
