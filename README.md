[![icon_android](https://github.com/gedoor/gedoor.github.io/blob/master/static/img/legado/icon_android.png)](https://play.google.com/store/apps/details?id=io.legado.play.release)
<a href="https://jb.gg/OpenSourceSupport" target="_blank">
<img width="24" height="24" src="https://resources.jetbrains.com/storage/products/company/brand/logos/jb_beam.svg?_gl=1*135yekd*_ga*OTY4Mjg4NDYzLjE2Mzk0NTE3MzQ.*_ga_9J976DJZ68*MTY2OTE2MzM5Ny4xMy4wLjE2NjkxNjMzOTcuNjAuMC4w&_ga=2.257292110.451256242.1669085120-968288463.1639451734" alt="idea"/>
</a>

<div align="center">
  
Legado 是一款免费的 Android 平台开源小说阅读器。
</div>

# Sponsor

> 感谢 [PiPio 中转站](https://pipio.io/offer/miaogongzi) 对项目的赞助支持。

# Grateful-感谢 [![](https://img.shields.io/badge/-Grateful-F5F5F5.svg)](#Grateful-感谢-)
> * org.jsoup:jsoup
> * cn.wanghaomiao:JsoupXpath
> * com.jayway.jsonpath:json-path
> * com.github.gedoor:rhino-android
> * com.squareup.okhttp3:okhttp
> * com.github.bumptech.glide:glide
> * org.nanohttpd:nanohttpd
> * org.nanohttpd:nanohttpd-websocket
> * cn.bingoogolapple:bga-qrcode-zxing
> * com.jaredrummler:colorpicker
> * org.apache.commons:commons-text
> * io.noties.markwon:core
> * io.noties.markwon:image-glide
> * com.hankcs:hanlp
> * com.positiondev.epublib:epublib-core
> * com.github.Moriafly:LyricViewX
> * io.github.rosemoe:editor

---

## 数据资产（2026-12-07 收口）

> 本仓在阅读器主体之外内置一套历史 / 名物 / 专题语料数据层。规模与台账以 `docs/` 文档为准；二进制分发包不入库，入库件仅包台账与生成脚本。

### 规模要点（12-07 现场实测）

| 域 | 规模 |
|---|---|
| 人物注疏锚点 `person_bio.tsv` | **4,309**（去重 id / name 各唯一，high / corpus / 正史列传） |
| 人物别名 `person_alias.tsv` | **9,934** |
| 人物共现关系 `person_relation.tsv` | **28,526** 边 / **25,576** 节点；旧 1,111 行已补三尾列归一 15 列，语义漂移 0 |
| 人物官历 `person_office.tsv` | **110,040** |
| 人物出场 `people/events/` | **791** 片 / **320,115** 事件 / **256,352** 出场人物 |
| 典故已化解 `allusion_resolved.tsv` | **1,752**（主表 `allusion.txt` 31,725） |
| 诗词索引 `poetry_index.tsv` | **91,859** |
| 药名 `medicine.tsv` | **2,057** |
| 地名台账 `place.tsv` / 世界汉名 `world_name_zh.tsv` | **54,300** / **39,905** |
| 党史事件 `cpc/events.json` | **1,108**（三锚齐；挂账 **14**，长征挂账 37 属另一表） |
| 马克思专题 | 概念 **66** / 未解 **24** / PD 公版原文 **2** |
| 异象出处 `anomaly/sources.tsv` | **70**（有源 true **66** / 兜底 false **4**，引文逐字命中 0 未命中） |
| 星官成员 `asterism_members.csv` | **767** |
| 兵书索引 `lexicon/bingshu/entries.tsv` | **2,207** 条（27 部兵家兵书 + 历代兵制） |
| 典章索引 `lexicon/dianzhang/entries.tsv` | **59,395** 条（6 部政书；未解 **7**） |
| 类书索引 `lexicon/leishu/entries.tsv` | **96,041** 条（4 部类书；未解 **1,208**） |
| 文明势力层 `topics/civilizations/` | **12** 文明 / **182** 王朝 / **404** 事件 / **40** 并行切片（未解 **1**） |
| 相对论卫星 `topics/relativity/` | **8** 数据 JSON / **6** 卫星（lab 实验点 96、slider 曲线点 96、derivation 4 阶段） |
| 名物种子 `artifact/seed/` | **18** 类 / **74** 条（person、place 各 5，余各 4） |

### 分发包与总集包

- 切片契约：单包 ≤ **60 MiB**，按 P0–P3 四层落位（见 `docs/契约-数据包分层-60MiB-20261203.md`）。
- 发布台账 `data_packs/manifest.json`：共 **77** 包 = **47** 片新切片（P0×1 / P1×1 / P2×24 / P3 高程×21）+ **30** 片旧 `p3-books-*` 原样保留；47 片合计 **7,124** 成员、**525.46 MiB**，超闸 **0**，台账与 `dist/data_packs/` 实物逐片字节 / sha256 / 成员清单比对 0 不符。
- 总集包（主项目目录，非仓库内）：
  - `luowen-data-20261207.zip` 32.48 MiB，sha256 `2c1d58b378e8cb298a879d1c5e255adc06aabae9c69f90c59b7606f6562e606d`
  - `luowen-data-20261207.tar.gz` 32.34 MiB，sha256 `5c085ba2cdfad8972b9b6a4e4f80924c7df79a4f6470421922950e7da4c11cd2`
- 二进制片落 `dist/data_packs/`（已 gitignore，不入库）；入库件仅 `data_packs/manifest.json`、`data_packs/_unassigned.tsv` 与生成脚本。

### 文档索引

- 数据源总册：[`docs/数据源总册-20261207.md`](docs/数据源总册-20261207.md)（16 域源状态 / 许可分层 / 外部可达性）
- 数据资产盘点：[`docs/数据资产盘点-20261207.md`](docs/数据资产盘点-20261207.md)（分域实测规模 / 未解总账 / 缺口分级）

### 口径

- 数据由脚本生成，手改产物下次重跑必丢；改数先 `--promote` 进台账，完整性闸与 manifest `--check` 复绿后再入库。

