# place 域外部来源登记（build_geo.py 生成，勿手改）

> 快照标签 20261202；对应可更新机制 §1.5 来源快照条。
> 坐标纪律：取不到权威坐标宁可留空并进未解台账，禁止上级质心/邻近点冒充。

| 源 id | 展示名 | 许可 | 快照目录 | 端点 | 现状 |
| --- | --- | --- | --- | --- | --- |
| arch | 考古遗址实测 | 遗址坐标，自有实测记录（无第三方再分发义务） | — | - | 内置审定种子，无独立快照 |
| chgis | CHGIS | 学术研究使用；商用授权另询（哈佛 CHGIS） | chgis-20261202 | https://chgis.harvard.edu/ | 本地有派生快照 |
| tan | 谭其骧《中国历史地图集》 | 历史地图集，引用标注出处 | — | - | 内置审定种子，无独立快照 |
| ctext | ctext 地理注释 | 见 ctext.org 站点版权页 | ctext-20261202 | https://ctext.org/ | 本地有派生快照 |
| ne | Natural Earth 50m (Public Domain) | Public Domain（Natural Earth 公有领域） | naturalearth-20261202 | https://github.com/nvkelso/natural-earth-vector | 本地有派生快照 |
| wd | Wikidata | CC0（公有领域贡献） | wikidata-20261202 | https://www.wikidata.org/ | 本地有派生快照 |

## 断网兜底链（每一级写进 triedSources，禁止静默降级）

1. 本地 `_cache/` 既有快照（Natural Earth PD / GNS 派生 / GeoNames CN 派生）。
2. 源站镜像 / CDN 重取。
3. `git clone --depth 1` 上游仓库镜像。
4. 换同类 PD / CC0 源（Natural Earth、Wikidata CC0、公版地理志）。
5. 公版地理志结构化抽取：标注方法与坐标误差，tier=3、confidence=low，进未解台账。

## 禁用源

- OpenStreetMap（ODbL 署名-相同方式共享）：本域不使用其任何要素。
