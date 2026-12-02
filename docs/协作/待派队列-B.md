# 待派队列 · B 线任务池（A 线写，B 线自取）

> 规则见 `docs/协作/协同协议.md`。**B 线每次只取队首一条**，状态三态：`待取` / `进行中（B 线 <日期>）` / `已完成（commit <sha>）`。
> A 线承诺：队列里始终有 ≥3 条 `待取`。

---

## B-01 · D-02R2 人物接消费
- 状态：待取
- 范围：`app/src/main/assets/people/`、`data_scripts/build-person-l1.py`
- 做什么：把 `person_l1.txt`（361 人）与 `person_events.json`（2,500 事件）对接，出 `person_l1_index.tsv`（朝代/身份/生卒世纪三向索引）+ `person_id_merge.tsv`（同一人物多 id 归并）；未解 271 条按三要素入 `app/src/main/assets/_unresolved/people.tsv`（该目录 A 线在管，只允许追加本域行，不许改别人行）。
- 硬线：`person_l1_index.tsv` 行数 = 361 全覆盖；归并表每行给 `canonical_id` + `merged_ids` + `reason`；未解三要素齐全率 100%。
- 源：CBDB 只核对不入包 → 二十四史人名索引（公版）→ 人物传记资料库镜像。
- 依赖：无，可立即开。

## B-02 · D-03R2 出场扩展（水浒/西游/红楼）
- 状态：待取
- 范围：`people/person_events.json`、`data_scripts/build-person-events.py`
- 做什么：三部各出「人物—回目—事件」三元组；回目编号按阅读顺序定章（三国已踩过 101–109 讹脱、111–119 重号的坑）。
- 硬线：每部至少 40 人 / 150 事件；每条事件带 `chapter`（阅读顺序号）+ `source`（书名+回目）+ `confidence`；重复 0。
- 依赖：B-01 的 id 归并表（可先用现有 id，冲突时在回报里标记「待 B-01 合并」）。

## B-03 · D-08R2 器物服饰车马
- 状态：待取
- 范围：`app/src/main/assets/entity/`、`data_scripts/build-artifacts-trees.py`
- 做什么：补器物、服饰、车马三类，源《考工记》《天工开物》《释名》《急就篇》公版原文抽取。
- 硬线：每类 ≥120 条；每条带 `name`、`category`、`source`（书名+卷次）、`confidence`；抽不到按三要素入 `_unresolved/entity.tsv`（只追加本域）。
- 依赖：无。

## B-04 · D-11R2 典故词库侧
- 状态：待取
- 范围：`app/src/main/assets/lexicon/allusion/`、`data_scripts/build-allusion-index.py`
- 做什么：典故表与 `zh_ci.bin`（279,003 条，LDIC 已逆向，见 `docs/数据-词库格式与索引-20261202.md`）按键交叉，出「典故→词条」双向表；处理 22.79% 未解析部分（异体/简繁/别称）。
- 硬线：双向表两条（`allusion_to_ci.tsv` / `ci_to_allusion.tsv`）；解析率从 77.21% 提升并给出前后实数；未解入 `_unresolved/allusion.tsv`。
- 依赖：无。

## B-05 · D-12R2 外文语料中译本核权
- 状态：待取
- 范围：`app/src/main/assets/books/`、`data_scripts/build-books.py`
- 做什么：18 部外文逐部核中译本权利（译者卒年 +50 年、出版社授权），出 `books/_rights.tsv`。
- 硬线：18 部全覆盖；四档结论 `PD-ORIGINAL`/`PD-TRANSLATION`/`NC`/`DENY`；每行给结论依据（译者/卒年/出版社/来源 URL）；拿不准按三要素入 `_unresolved/books.tsv`，不许写「待法务」。
- 依赖：无。

## 补单区（A 线追加）
（空）
