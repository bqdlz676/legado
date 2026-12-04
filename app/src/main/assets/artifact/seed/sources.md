# 名物种子出处口径（O-08 第一步落盘）

本文件逐类登记种子条目出处。口径照抄 `ArtifactSeedTable.kt` 类注释与 `ArtifactRegistry.kt`
的 `source` 字段，不编造新出处；条目释义为公版古籍 / 出土器名辑录合成摘要，第三方建筑
条目按原条目 CC BY-SA 标注（表头注：ArtifactSeedTable.kt:12-13）。

## person 人物
- 既有槽 `EXISTING_SLOT`：本表不重复种子，数据归 D2 person 表（`person.txt` / `person_core.txt`）。
- 依据：ArtifactRegistry.kt:28-39（basis：09:24 既有 person 表；D2 PersonProvider 原路径；09:31 不重构不双轨）。

## place 地名
- 既有槽 `EXISTING_SLOT`：本表不重复种子，数据归 D3 地名库；山川另归 landscape 表。
- 依据：ArtifactRegistry.kt:41-52（basis：09:24 既有 place 表；D3 PlaceProvider 原路径；山川另归 landscape 表）。

## plant 草木
- Kotlin 注释（ArtifactSeedTable.kt:27）：草木（plant，《毛诗草木鸟兽虫鱼疏》/《尔雅》）。
- 登记出处（ArtifactRegistry.kt:60）：《毛诗草木鸟兽虫鱼疏》(陆玑·三国) / 《尔雅》/ ctext 草木标签。

## animal 鸟兽
- Kotlin 注释（ArtifactSeedTable.kt:63）：鸟兽（animal，《毛诗草木鸟兽虫鱼疏》/《山海经》）。
- 登记出处（ArtifactRegistry.kt:73）：《毛诗草木鸟兽虫鱼疏》/ 《山海经》/ ctext 鸟兽标签。

## medicine 药名
- Kotlin 注释（ArtifactSeedTable.kt:99）：药名（medicine，《神农本草经》辑佚 /《本草纲目》）。
- 登记出处（ArtifactRegistry.kt:86）：《神农本草经》(辑佚) / 《本草纲目》(1596)。

## sword 名剑
- Kotlin 注释（ArtifactSeedTable.kt:135）：名剑（artifact/sword，《古今刀剑录》/《越绝书》）。
- 登记出处（ArtifactRegistry.kt:99）：《古今刀剑录》(陶弘景) / 《越绝书》。

## horse 名马
- Kotlin 注释（ArtifactSeedTable.kt:171）：名马（artifact/horse，《相马经》/《史记》/《三国志》）。
- 登记出处（ArtifactRegistry.kt:112）：《相马经》/ 《史记》/ 《三国志》。

## temple 名寺(古刹)
- Kotlin 注释（ArtifactSeedTable.kt:207）：名寺(古刹)（architecture/temple，《洛阳伽蓝记》/《高僧传》）。
- 登记出处（ArtifactRegistry.kt:125）：《洛阳伽蓝记》/ 《高僧传》/ Wikipedia 公开历史建筑条目(CC BY-SA)。

## daoist 名道观
- Kotlin 注释（ArtifactSeedTable.kt:243）：名道观（architecture/daoist，《云笈七签》）。
- 登记出处（ArtifactRegistry.kt:138）：《云笈七签》。

## tower 名楼(台阁)
- Kotlin 注释（ArtifactSeedTable.kt:279）：名楼(台阁)（architecture/tower）。
- 登记出处（ArtifactRegistry.kt:151）：方志 / 《洛阳伽蓝记》/ 历代诗文题咏。
- 条目级篇目：《元和郡县图志》、范仲淹《岳阳楼记》、王勃《滕王阁序》、王之涣《登鹳雀楼》及地方志乘。

## instrument 名琴(乐器)
- Kotlin 注释（ArtifactSeedTable.kt:315）：名琴(乐器)（artifact/instrument，《琴史》朱长文）。
- 登记出处（ArtifactRegistry.kt:164）：《琴史》(朱长文)。

## vessel 名鼎(礼器)
- Kotlin 注释（ArtifactSeedTable.kt:351）：名鼎(礼器)（artifact/vessel，《金石录》/《史记》）。
- 登记出处（ArtifactRegistry.kt:177）：《金石录》(赵明诚) / 《史记》/ 出土器铭。

## astronomy 星宿(天文)
- Kotlin 注释（ArtifactSeedTable.kt:387）：星宿(天文)（astronomy，《史记·天官书》/《步天歌》）。
- 登记出处（ArtifactRegistry.kt:190）：《史记·天官书》/ 《步天歌》(丹元子)。

## wine 名酒
- Kotlin 注释（ArtifactSeedTable.kt:423）：名酒（food/wine，《北山酒经》/《齐民要术》）。
- 登记出处（ArtifactRegistry.kt:203）：《北山酒经》/ 《齐民要术》/ 历代诗文。

## dish 名食
- Kotlin 注释（ArtifactSeedTable.kt:459）：名食（food/dish，《随园食单》/《齐民要术》/《礼记》）。
- 登记出处（ArtifactRegistry.kt:216）：《随园食单》/ 《齐民要术》/ 《礼记·内则》。

## textile 名锦名瓷服饰
- Kotlin 注释（ArtifactSeedTable.kt:495）：名锦名瓷服饰（artifact/textile，《蜀锦谱》/《陶说》/《天工开物》）。
- 登记出处（ArtifactRegistry.kt:229）：《蜀锦谱》/ 《陶说》/ 《天工开物》。

## landscape 山川风物
- Kotlin 注释（ArtifactSeedTable.kt:531）：山川风物（landscape，独立表，八源公版）。
- 登记出处（ArtifactRegistry.kt:242）：《史记·封禅书》/ 《尔雅·释山·释地》/ 《禹贡》/ 《周礼·职方氏》/ 《山海经》/ 《水经注》/ 《方舆纪要》/ 《云笈七签》。
- 域界：山川坐标归 landscape 域，城邑坐标归 place 域，两域不混（09:37）。

## deity 神仙
- Kotlin 注释（ArtifactSeedTable.kt:567）：神仙（deity，N-020；A 国家祀典 27 / B 上古神话 12 / C 道教骨架 4 / D 民间骨架 3）。
- 登记出处（ArtifactRegistry.kt:255）：N-020 神仙体系 46 条 A27/B12/C4/D3，五帝五神 10 名；A/B 出库内公版古籍辑录，C/D 7 条骨架待外部公版回源。
- 史源状态：C/D 七条中六条已按台账定位公版文本回填史源句（S-05/S-06/S-08/S-09/S-10/S-12），在线转录版本待核、licenseRegistered 仍为 false；土地（S-11）史源边界待裁仍留骨架；人格神格职司依赖待核道经（S-13/S-14），不录。
