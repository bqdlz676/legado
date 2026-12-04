# person_orphan_candidates 判据说明

- 样本来源：`_unresolved/people.tsv` 中 `missingFields` 文本为「主表无此人（L1 核心库先行，兜底索引未收录）」的 209 条；主体取 `subject` 列，未按行号硬编码。
- 匹配顺序（逐级，上一级零命中才进下一级）：
  1. `person.txt` 第 1 列本名，完全匹配；
  2. `person_alias.txt` 第 1 列别名，完全匹配；归属记第 2 列；
  3. `people/person_l1.txt` 第 3 列 aliases（顿号等分隔），完全匹配。
- 不做模糊、不做拼音、不做繁简词组通转。仓内已有 `ts.txt`（OpenCC 单字 繁→简，`HanConv.kt` 同一资产），故仅在字面未中后做单字归一兜底，并在 `decide_by` 标注「繁简归一」。
- 判决三档：
  - 唯一命中：跨表仅 1 条候选；`main_id_or_empty` 记主表本名／别名归属／L1 id。
  - 多命中：≥2 条候选；`candidates` 列全部条目，`diff_note` 列朝代国别差异与占位类型。
  - 零命中：三表检索列皆无，记「三表皆无」。
- 别名表口径沿用产品管线：`谥称`、`爵称` 属跳过类型；`字/号/本名/省称/小名/俗称` 为保留类型。归属落不进主表的，标注「归属未入主表(不猜指向)」。
- `people/person_l1.txt` 本名列只作旁注（`l1本名已收录:l1-xxxx`），不计入候选；本单不写回任何产品数据文件。
- 表列：`name` 原始名；`verdict` 档位；`main_id_or_empty` 唯一命中时的标识，余为空；`candidates` 全部候选（来源=标识(生卒,国别,身份/类型)）；`diff_note` 生卒朝代差异与旁注；`decide_by` 命中层级与匹配方式。
