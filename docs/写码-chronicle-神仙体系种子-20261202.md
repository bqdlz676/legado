# 写码 · chronicle 神仙体系种子索引与消歧裁决（2026-12-02）

> 规格：`docs/落文-规格切片/切片-27-国学宇宙观层.md` §一 1.3（:43–49）、§三 冲突 18（:228–234）、
> §三 冲突 9（:168–173，史相一期不交付，本单不涉史相件）、§四 4.6 接口段（:366–393）、
> §8.4 清单（:655–729）、§8.5 许可纪律（:731–736）、§8.6 消歧口径（:738–744）。
> 段位：A 段写码期，纯 JVM 内核；不碰 `app/**` seed/registry/schema/枚举，wire 类别名占位待闸门 G3。

## 交付

- `core/src/main/java/io/legado/app/core/chronicle/DeitySeedIndex.kt`（411 行）：46 条种子常量表 + 四体系枚举 + 四分组 + 许可台账标记 + 名称/别名查询 + 同名歧义裁决 + 分组/体系查询 + 完整性自检；纯 Kotlin 标准库，不读文件/时钟/网络。
- `core/src/test/java/io/legado/app/core/chronicle/DeitySeedIndexTest.kt`（241 行）：30 个 `@Test`，无 `@Ignore`、无空断言。
- W19 撞车三查：`deity` / `Deity` / `神仙` / `五帝` / `五神` 全量 `grep` `core/src/main/java` 零命中；`core/chronicle/` 既有干支、农历、节气、律吕、月令卡、卦条等件均不含神格条目，真空域，无既有同义实现。

### 46 条种子表（序 / 名称 / 别名 / 职司键 / 体系 / 分组 / 许可 / 出处或兜底理由）

| 序 | 名称 | 别名 | 职司键 | 体系 | 分组 | 许可 | 出处或兜底理由 |
|---|---|---|---|---|---|---|---|
| 1 | 昊天上帝 | — | supreme.deity | state_cult | A | 公有领域 | 周礼.txt:331（《周礼·大宗伯》） |
| 2 | 日神 | — | sun.ritual | state_cult | A | 公有领域 | 礼记.txt:2672；周礼.txt:331 |
| 3 | 月神 | — | moon.ritual | state_cult | A | 公有领域 | 礼记.txt:2672；周礼.txt:331 |
| 4 | 司中 | — | si.zhong | state_cult | A | 公有领域 | 周礼.txt:331 |
| 5 | 司命 | — | si.ming | state_cult | A | 公有领域 | 礼记.txt:2680；周礼.txt:331 |
| 6 | 风师 | 飌师 | wind.master | state_cult | A | 公有领域 | 周礼.txt:331 |
| 7 | 雨师 | 屏翳 | rain.master | state_cult | A | 公有领域 | 楚辞补注.txt:36；周礼.txt:331 |
| 8 | 社神 | 后土、句龙 | earth.altar | state_cult | A | 公有领域 | 礼记.txt:2684；说文解字.txt:68 |
| 9 | 稷神 | 后稷、弃 | grain.deity | state_cult | A | 公有领域 | 诗经.txt:1642；礼记.txt:2684 |
| 10 | 五岳 | 岱、华、衡、恒、岳 | five.peaks | state_cult | A | 公有领域 | 尔雅.txt:956；周礼.txt:331 |
| 11 | 四渎 | 江、河、淮、济 | four.rivers | state_cult | A | 公有领域 | 尔雅.txt:999 |
| 12 | 山林川谷丘陵之神 | — | mountain.forest.stream | state_cult | A | 公有领域 | 礼记.txt:2672 |
| 13 | 户神 | — | door.household | state_cult | A | 公有领域 | 礼记.txt:875 |
| 14 | 灶神 | — | stove | state_cult | A | 公有领域 | 礼记.txt:945 |
| 15 | 门神 | — | door.ritual | state_cult | A | 公有领域 | 礼记.txt:1013（祀典门神，非民间神荼郁垒） |
| 16 | 行神 | — | road.ritual | state_cult | A | 公有领域 | 礼记.txt:1093 |
| 17 | 中霤神 | 中溜 | central.household | state_cult | A | 公有领域 | 礼记.txt:1009 |
| 18 | 五帝·大皞 | 太皞 | emperor.wood | state_cult | A | 公有领域 | 礼记.txt:875；配祀句芒 |
| 19 | 五帝·炎帝 | — | emperor.fire | state_cult | A | 公有领域 | 礼记.txt:945；配祀祝融 |
| 20 | 五帝·黄帝 | — | emperor.earth | state_cult | A | 公有领域 | 礼记.txt:1009；配祀后土 |
| 21 | 五帝·少皞 | 少昊 | emperor.metal | state_cult | A | 公有领域 | 礼记.txt:1013；配祀蓐收 |
| 22 | 五帝·颛顼 | — | emperor.water | state_cult | A | 公有领域 | 礼记.txt:1093；配祀玄冥 |
| 23 | 五神·句芒 | — | minister.wood | state_cult | A | 公有领域 | 春秋左传.txt:3439；礼记.txt:875；从属大皞 |
| 24 | 五神·祝融 | — | minister.fire | state_cult | A | 公有领域 | 春秋左传.txt:3439；礼记.txt:945；从属炎帝 |
| 25 | 五神·后土 | 后土 | minister.earth | state_cult | A | 公有领域 | 春秋左传.txt:3439；礼记.txt:1009；从属黄帝；与第 8 条同名异轨 |
| 26 | 五神·蓐收 | — | minister.metal | state_cult | A | 公有领域 | 春秋左传.txt:3439；礼记.txt:1013；从属少皞 |
| 27 | 五神·玄冥 | — | minister.water | state_cult | A | 公有领域 | 春秋左传.txt:3439；礼记.txt:1093；从属颛顼 |
| 28 | 东皇太一 | — | god.taiyi | myth | B | 公有领域 | 楚辞补注.txt:49 |
| 29 | 云中君 | 丰隆 | cloud.deity | myth | B | 公有领域 | 楚辞补注.txt:50；诸说并存：云神/雷神 |
| 30 | 湘君 | — | xiang.male | myth | B | 公有领域 | 楚辞补注.txt:51；诸说并存：水神说/舜妃娥皇说 |
| 31 | 湘夫人 | — | xiang.female | myth | B | 公有领域 | 楚辞补注.txt:52；诸说并存：水神说/女英说 |
| 32 | 大司命 | — | fate.life | myth | B | 公有领域 | 楚辞补注.txt:53 |
| 33 | 少司命 | — | fate.child | myth | B | 公有领域 | 楚辞补注.txt:54 |
| 34 | 东君 | — | sun.chuci | myth | B | 公有领域 | 楚辞补注.txt:55；与祀典日神互参不合并 |
| 35 | 河伯 | — | river.bo | myth | B | 公有领域 | 楚辞补注.txt:56 |
| 36 | 山鬼 | — | mountain.spirit | myth | B | 公有领域 | 楚辞补注.txt:57 |
| 37 | 宓妃 | — | luo.goddess | myth | B | 公有领域 | 楚辞补注.txt:36 |
| 38 | 羲和 | — | sun.charioteer | myth | B | 公有领域 | 楚辞补注.txt:36；日神从属 |
| 39 | 望舒 | — | moon.charioteer | myth | B | 公有领域 | 楚辞补注.txt:36；月神从属 |
| 40 | 天官 | — | official.heaven | taoist | C | 待核 | 兜底：外部公版引入，库内无正文；许可登记前只留骨架（§8.5.2/3） |
| 41 | 地官 | — | official.earth | taoist | C | 待核 | 兜底：同上，三官同列 |
| 42 | 水官 | — | official.water | taoist | C | 待核 | 兜底：同上，三官同列 |
| 43 | 北斗星君 | 七星 | dipper.star.god | taoist | C | 待核 | 兜底：同上；神格条目，与 astronomy 天文星名不混（§8.2.4） |
| 44 | 城隍 | — | city.guardian | folk | D | 待核 | 兜底：外部公版引入，库内无史部正文可回源 |
| 45 | 土地 | — | village.guardian | folk | D | 待核 | 兜底：同上；与第 8 条社神同名异轨，分立消歧 |
| 46 | 神荼 | 郁垒 | door.folk | folk | D | 待核 | 兜底：同上；旧说出处《山海经》库内无正文；与第 15 条祀典门神分立 |

计数现场实测（Python 参考实现预演，非编译/单测结论）：总 46；A 27 / B 12 / C 4 / D 3；公有领域 39 / 待核 7；体系 state_cult 27 / myth 12 / taoist 4 / folk 3。

### 待闸门 G3 拍板项

1. deity wire 类别名（拟议第 18 类枚举项）未拍板：代码侧不擅加枚举值，本件 `wireCategory` 恒为 `PENDING_G3`（切片 §〇.3 :23、§十二.14 :1049）。
2. deity schema 终名与表字段落库细节待 G3 回填；本件只落纯 JVM 内核常量与查询，不接 app 层 `seed/registry/schema/ArtifactCategory`（B 段接线单域）。
3. C/D 共 7 条外部公版条目须先登 `docs/台账-数据源许可.md`，许可登记后置 `licenseRegistered=true` 方可进全量；此前只留骨架池（§8.5.3 :735）。

## 自检

- `python3 data_scripts/kotlin-syntax-lint.py <主件> <单测>` 末行原文：`KOTLIN-LINT: PASS（2 个文件）`
- `python3 data_scripts/check-core-purity.py` 末行原文：`✓ core 纯净：545 个 .kt 无平台/androidx 与 ui 反向依赖`
- `python3 data_scripts/check-zero-residue.py` 末行原文：`ZERO-RESIDUE: PASS（内核 281 / 候选 4 / 缺退出 0）`

## 未验证项与交接

- 未本地编译、未跑单测（禁本地编译，编译与单测真值只走云端 CI；A 段只写不跑）。
- 职司键为内核短键，中文展示句归 B 段气泡映射层；本件不出展示文案。
- 接线七落点（W1–W7，切片 §8.1.6 :624）属 B 段名物库接线单，本单零接触；`OpenArtifact(deityId, "deity")` 动作链由装配单 S4 后续接。
- 边界推演：空名 / 纯标点 / 超长（>64 字，阈值兜底取值，派单边界口径）/ 单字（沿冲突 8 单字不命中）/ 非法分组字母均落 sealed `Miss` / `UnknownGroup`；一万次重复查询同输入同输出；输出恒按声明序，不依赖哈希遍历序。
- 跨模块交接：person 旧库禁塞帝神（冲突 18 :231）；astronomy 表不收神格条目（§8.2.4 :633）；国殇 / 礼魂 / 八仙 / 二十八宿神一期不收（§8.4 :725–728）。
