# 账号 B 开工包（自包含，读完就能开工）

> 你（账号 B）在一个独立沙箱里，从零接手本项目的**一半工作**。这份文件不需要你问任何人，读完照做即可。执行完第一棒后，把「合并清单」回给账号 A。

## 一、这是什么项目
仓库 `https://github.com/bqdlz676/legado.git`，分支起点 `wip/q549-q553-20261129`（HEAD `b2e169f8` 之后）。这是一个基于 Legado 阅读器的改版项目，名叫「落文」：

- 只保留 Legado 的**排版引擎**（文本解析、分章、分页、文字渲染、翻页逻辑）。
- 界面层全部重写：东方美学、绢帛军图、墨爆粒子、暖金辉光、磨砂毛玻璃、spring 动画、3D 地形隆起。
- 当前阶段**只做数据，不做界面**。12 个数据包 D-01~D-12 补满、补到可更新，才谈界面。

## 二、开工前必须先做的三件事
1. 克隆仓库，切分支：`git clone https://github.com/bqdlz676/legado.git && cd legado && git checkout -b wip/b-20261202`。全程只在这个分支提交，禁止 push 到主干，禁止 force push。
2. 读三份文件（按顺序，别跳）：
   - `docs/分工-双账号并行-20261202.md`（你的地盘边界，最重要）
   - `docs/交接-总交接-20261202.md`（全局现状、12 包实数、死路清单）
   - `docs/派单队列.md` 尾部四节：可更新六条 → 流水线纪律 → 数据获取铁律 → 两条研究逻辑
3. 跑一次基线核对，确认你和仓库在同一页：
   - `python3 data_scripts/data-manifest.py --check`
   - `python3 data_scripts/check-data-contract.py --legacy-flat`
   - `python3 data_scripts/check-onboarding.py --emit`

## 三、你的地盘（只写这些，别越界）
- `app/src/main/assets/people/`（D-02 人物、D-03 人物出场）
- `app/src/main/assets/astro/`（D-07 星官与星表）
- `app/src/main/assets/entity/`（D-08 名物草木）
- `app/src/main/assets/lexicon/allusion/`（D-11 典故）
- `app/src/main/assets/books/`（D-12 语料）
- `app/src/main/assets/topics/marx/`、`topics/cpc/`（D-09 马克思、D-10 党史）
- 对应脚本：`build-person-l1.py`、`build-person-events.py`、`harden-people.py`、`audit-people.py`、`build_asterism_members.py`、`build-artifacts-trees.py`、`build-allusion-index.py`、`build-books.py`、`build-marx-data.py`、`build-cpc-data.py`
- 可视化接线代码按文件归属：你新建的 `ui/` 件归你；已存在件要改，先确认 A 线没在改。

**不属于你**：地名 `map/`、水系、战役、地形 `heightmaps/`、`_unresolved/` 机、`docs/派单队列.md`、`docs/00-索引.md`、`docs/机制-*`、`data_manifest.json` 的权威重建、`.github/workflows/*`、仓外 `luowen-data/` 包。这些是 A 线的。

## 四、五条铁律（违反即退，不解释）
1. **数据优先**：不做界面占位。12 包没补满之前，任何「先做个能看的页面」都会被驳回。
2. **缺数据必须找**（用户原话：「缺数据就找数据想办法，凭什么标待考留给用户」）：穷举顺序＝主源直连 → 镜像/CDN → `git clone --depth 1`（可绕开单文件 2MB 上限，实测可通）→ 数据分片分卷 → 换同类 PD/CC 源 → 公版原文结构化抽取 → 上位数据推导（必须标 DERIVED/low/方法误差）。
3. **未解三要素**：真取不到的每条必须带 `triedSources[]`（试了什么、返回什么）、`nextSources[]`、`retryPolicy`，汇总进 `app/src/main/assets/_unresolved/<域>.tsv`。只写「待考」二字＝未交付。有据存疑用 `confidence=low`，与未解分开。
4. **一段一件**：一单＝1 个生成脚本（≤400 有效行）+ ≤2 个数据文件 + 1 份报告 + 1 份交接单。不做大单。分轮不等于砍范围。
5. **可更新**：一包一个生成脚本、一条命令从源头重跑；幂等（连跑两次 sha256 相同）；来源快照落 `_cache/<源>-<日期>/` + `SOURCES.md`；不许手改产物。

## 五、绝对禁止
- 禁本地编译：`gradlew` / `gradle` / `javac` / `kotlinc` 一律不许跑，编译只走云端 CI。
- 禁 push 主干、禁 force push、禁 rebase 已推送历史、禁改别人的分支。
- 禁改 `docs/派单队列.md`、`docs/00-索引.md`、`docs/机制-*`、`docs/规范-工作模范样板.md`——要立规矩写 `docs/待并入-<主题>-<日期>.md` 交给 A 线。
- 禁改被大量锚点引用的文件里的行（只能末尾追加），插行会批量打偏锚点，本仓出过事故。
- 禁把非公版/非可再分发数据入包：CBDB（非商用）、CC-CEDICT（BY-SA）、OSM（ODbL）、Tycho-2 派生（NC）、教育部国语辞典（BY-ND，只核对）一律不进。

## 六、机检（每单必跑，回执贴末行原文）
- `python3 data_scripts/kotlin-syntax-lint.py <文件…>` → `KOTLIN-LINT: PASS（N 个文件）`
- `python3 data_scripts/check-core-purity.py` → `✓ core 纯净：N 个 .kt 无平台/androidx 与 ui 反向依赖`
- `python3 data_scripts/check-zero-residue.py` → `ZERO-RESIDUE: PASS（内核 N / 候选 6 / 缺退出 0）`
- `python3 data_scripts/data-manifest.py --check` → `DATA-MANIFEST: OK（文件 N / 行 N / 不一致 0）`
- `python3 data_scripts/check-unresolved-completeness.py` → `UNRESOLVED: OK（域 N / 条目 M / 三要素齐全 M / 裸待考 0）`（A 线 D-16 建成后生效）
- 行数预算：`python3 data_scripts/check-line-budget.py <文件>`；主件 300–520（标准）/450–700（重），单测 200–420，硬顶 900。

## 七、第一棒五张任务书（可直接派，无需再拆）

**B1 · D-02R2 人物接消费**
现状：`people/person_l1.txt` 361 人（生年 223 / 卒年 262），与主表零命中属 id 口径不同，不是 bug。本棒做：把 person_l1 与 `person_events.json`（2,500 事件）对接，产出 `person_l1_index.tsv`（按朝代/身份/生卒世纪三向索引），并给「同一人物多 id」建立归并表 `person_id_merge.tsv`；未解 271 条按三要素写进 `_unresolved/people.tsv`。真源优先级：CBDB 只核对不入包 → 二十四史人名索引（公版）→ 中国历代人物传记资料库镜像。

**B2 · D-03R2 出场扩展**
现状：仅三国 224 人 / 2,500 事件。本棒扩到《水浒传》《西游记》《红楼梦》三部，各出「人物—回目—事件」三元组，回目编号按阅读顺序定章（三国已踩过 101–109 回讹脱、111–119 重号的坑，别重犯）。产出 `person_events.json` 扩展 + 每部一份 `*_unresolved.tsv`。

**B3 · D-08R2 器物服饰车马**
现状：草木 964 条（草 510 / 木 454），未解 184。本棒补器物、服饰、车马三类，源自《考工记》《天工开物》《释名》《急就篇》等公版原文抽取，逐条带 `source`（书名+卷次）与 `confidence`；抽取不到的按三要素入 `_unresolved/entity.tsv`。

**B4 · D-11R2 典故词库侧**
现状：倒排索引 30,140 条 / 6,058 出处书 / 首字 3,103，解析率 77.21%。本棒做词库侧：把典故与 `zh_ci.bin`（279,003 条，LDIC 格式已逆向，见 `docs/数据-词库格式与索引-20261202.md`）按键交叉，产出「典故→词条」双向表，并处理 22.79% 未解析部分（多为异体/简繁/别称），未解按三要素入 `_unresolved/allusion.tsv`。

**B5 · D-12R2 外文语料核权**
现状：49 部（古籍 31 已核 / 外文 18 待核），3 部禁商用（变形记 2002 版权、哈姆雷特与李尔王 World Library NC）。本棒逐部核外文 18 部的**中译本**权利状态（译者卒年+50 年、出版社授权），产出 `books/_rights.tsv`（每部：原文语种/原文 PD 与否/中译本源/译者/权利结论/可否商用），结论分 `PD-ORIGINAL` / `PD-TRANSLATION` / `NC` / `DENY` 四档；拿不准的写三要素入 `_unresolved/books.tsv`，不许写「待法务」了事。

## 八、回报格式（每单必须按这个回）
1. 结论一句（做到了什么，带实数）。
2. 产物路径（脚本 / 数据 / 报告 / 交接单，绝对路径）。
3. 机检末行原文（逐条，不改写）。
4. 未验证项（哪些没法在本沙箱验证，为什么）。
5. 合并清单：改了哪些文件、哪些是生成物（需要在合并后重建）、是否碰了禁区。
6. 未解实数与三要素齐全情况。

## 九、合并怎么走
你 push `wip/b-20261202` 后，给 A 线一份合并清单。A 线负责 merge。生成物（`data_manifest.json`、各 `_index.json`、`shards/*`、`*_unresolved.tsv`）冲突时**一律不手 merge**，取一侧后重跑生成脚本产出新版本。合并后 A 线重跑三项闸门，全绿才算并进来。
