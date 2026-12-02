# 内置星空资产 · 数据源与署名

> 本文件随包分发，是内置层星表/连线/星官/分野的出处与许可登记。规格：
> `docs/星空天象层-实施规格-合并定稿.md` §四（数据源、许可与 schema）。

## 1. 恒星表 `stars.csv` / 星名 `star_names.csv`

- **观测分量来源**：Yale Bright Star Catalogue, 5th Revised Edition (Preliminary),
  Hoffleit E.D., Warren Jr. W.H.（BSC5，公版研究数据）；经 HYG v44 汇编裁剪 mag ≤ 6.5。
- **汇编获取**：HYG v44（codeberg 镜像 LFS 对象，sha256
  `00b349893b9a53106dd488d8371e8d2fa586043e500bb3cdb8bff3931682197d`）。
- **字段口径**：ra/dec 为 J2000.0 赤道坐标；magVt 为 V 波段视星等；B-V 色指数、光谱型、
  距离仅在源表注录时填写，留空表示「未收录」，不编（§四 第 5、6 条）。
- **Tycho-2 主链路（不进本包）**：CDS VizieR I/259（Høg et al. 2000，
  bibcode 2000A&A...355L..27H，CC-BY-NC-3.0 IGO）仅用于首启可选下载的金字塔层
  （9 / 11.5 等），NC 派生素材不进 APK、不进 CI artifact（§四 第 3 条）。
- **许可边界**：内置亮星层为公版研究数据；若应用转入商业用途，星表整体更换，金字塔层与
  实体层同源同换（§十三 第 6 条）。台账见 `docs/台账-数据源许可.md` 条目 S-03。

## 2. 星座连线 `constellation_lines.csv`

- 连线为自绘经典轮廓，**参考 IAU / Sky & Telescope 星图**；非官方星座边界。
- 星座边界为 IAU 事实（Davenhall & Leggett 1989）；本包未含边界多边形，仅含参考连线。

## 3. 星官表 `asterisms.csv` / 成员 `asterism_members.csv`

- 二十八宿与三垣名目取自公版古籍：《史记·天官书》卷二十七、《晋书·天文志》、
  《步天歌》；每条出处登记在 `asterisms.csv` 的 `source` 列。
- 成员位次名（如「参宿四」）落库锚定星；逐条出处、锚点与置信度见
  `asterism_members_sources.md`，未解成员见 `asterism_members_unresolved.tsv`。
  high 为距星/亮星且与星名表互证；medium 为现代复原定位的暗星，位次待校；未锚定者
  入未解清单，不编造位次。生成脚本：`data_scripts/build_asterism_members.py`。

## 4. 分野表 `field_allocations.csv`

- 出自《史记·天官书》卷二十七 分野：「角、亢、氐，兖州。房、心，豫州。尾、箕，幽州。
  斗，江也。牵牛、婺女，扬州。虚、危，青州。室、壁，并州。奎、娄、胃，徐州。昴、毕，
  冀州。觜、参，益州。井、鬼，雍州。柳、七星、张，三河。翼、轸，荆州。」
- `isVariant=true` 条目为「一作」异说，并列来源写入 `source` 列；本轮暂无非异说条目。

## 5. 空态兜底

内置表缺失或校验失败时，上层回落到既有 `StarField`（种子 9173）程序化示意星空，
画面不与真实天区对应（§七 第 6 条、§十三 第 1 条）。
