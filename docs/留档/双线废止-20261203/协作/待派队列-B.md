# 待派队列 · B 线任务池（A 线写，B 线自取）

> 规则：`docs/协作/协同协议.md`；交付格式：`docs/协作/交付格式-B.md`（三件套 + 三行机检 + apply 脚本）。
> **B 线每次只取队首一条**，状态：`待取` / `进行中（B 线 <日期>）` / `已完成（commit <sha>）`。A 线承诺队列常驻 ≥3 条 `待取`。
> 本轮 B 侧五槽全开，五个包文件域互斥，可同时起五单并行（B1~B5 同批）。

---

## B-01 · D-02 人物接消费
- 状态：待取
- 范围：`app/src/main/assets/people/`、`data_scripts/build-person-l1.py`
- 产物：`person_l1_index.tsv`（361 人全覆盖，朝代/身份/生卒世纪三向索引）、`person_id_merge.tsv`（canonical_id + merged_ids + reason）、`_unresolved/people.tsv` 追加本域行（不删不改别人的行）、`apply-D02.sh`、`docs/数据-人物接消费-<日期>.md`
- DoD：索引行数=361；归并表每行三列齐；未解三要素齐全率 100%；`APPLY: OK` 末行出现。
- 交付格式：见 `docs/协作/交付格式-B.md`。
- 依赖：无，可立即开。

## B-02 · D-03 出场扩展（水浒/西游/红楼）
- 状态：待取
- 范围：`app/src/main/assets/people/person_events.json`、`data_scripts/build-person-events.py`
- 产物：三部「人物—回目—事件」三元组；`apply-D03.sh`；`docs/数据-出场扩展-<日期>.md`
- DoD：每部 ≥40 人 / ≥150 事件；每条带 `chapter`（阅读顺序号）+ `source`（书名+回目）+ `confidence`；重复 0；回目讹脱按阅读顺序定章。
- 依赖：与 B-01 同目录但**不同文件**（B-01 写 `person_l1_index.tsv`/`person_id_merge.tsv`，B-02 写 `person_events.json`/`build-person-events.py`），可并行；唯一共同点是 id 口径，双方都只读 `person_l1.txt` 不改它。

## B-03 · D-07 星官星表扩量
- 状态：待取
- 范围：`app/src/main/assets/astro/`、`data_scripts/build_asterism_members.py`
- 产物：星官成员扩量（现有 164 / 可连 31/31）、`asterism_members.csv` 与 `asterism_members_sources.md` 更新、`apply-D07.sh`、`docs/数据-星官扩量-<日期>.md`
- DoD：新增成员逐条带 `source` + `confidence`；可连星官保持 31/31；unresolved 按三要素入 `_unresolved/astro.tsv`。

## B-04 · D-08 名物器物服饰车马
- 状态：待取
- 范围：`app/src/main/assets/entity/`、`data_scripts/build-artifacts-trees.py`
- 产物：器物/服饰/车马三类各 ≥120 条，`apply-D08.sh`，`docs/数据-名物扩展-<日期>.md`
- DoD：每条带 `name`/`category`/`source`（书名+卷次）/`confidence`；源限公版原文（《考工记》《天工开物》《释名》《急就篇》等）；抽不到按三要素入 `_unresolved/entity.tsv`。

## B-05 · D-11 典故词库侧
- 状态：待取
- 范围：`app/src/main/assets/lexicon/allusion/`、`data_scripts/build-allusion-index.py`
- 产物：`allusion_to_ci.tsv` / `ci_to_allusion.tsv` 双向表、`apply-D11.sh`、`docs/数据-典故词库侧-<日期>.md`
- DoD：解析率给出前后实数（基线 77.21%）；交叉键处理异体/简繁/别称；未解入 `_unresolved/allusion.tsv`。

## 第二批（等第一批收口后放）
- D-12 外文语料中译本核权、D-09 马克思概念图与原文、D-10 党史推演台数据、相对论 R3 渲染接线。

## 补单区（A 线追加）
（空）
