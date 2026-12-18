# 字体子集资产（U9 字体模块收口）

## 当前状态：子集已实际生成并打包

五枚首屏 / 按需子集已由 `subset_generate.py` 从 OFL 源字体裁出，落在本目录；
`io.legado.app.ui.font.InkFontLoader` 启动早期预载正文 / 标题两角色，注音小字
延迟、数字 / 等宽按需取用。子集未覆盖的生僻字自动回落系统 serif / sans / mono，
不降级、不出空白态、不崩溃。

逐字 cmap 覆盖核对见 `coverage.json`；源字体出处与许可见 `LICENSE-OFL.txt`。

## 字体分工（切片-14 逐字落地）

| 角色 | 字体 | 策略 | 打包子集 | 体积 | 兜底 |
|---|---|---|---|---|---|
| 正文宋体 | Noto Serif CJK SC Regular | 预载，font-display: swap | `NotoSerifSC-Regular.otf` | 196.0KiB | 系统 serif |
| 标题 | Noto Serif CJK SC SemiBold | 首屏阻塞，swap，不允许 FOIT | `NotoSerifSC-SemiBold.otf` | 147.9KB | 系统 serif 加粗 |
| 注音小字 | Noto Sans CJK SC Light 10sp | 延迟加载 | `NotoSansSC-Light.otf` | 104.1KB | 系统 sans |
| 数字 / 年份 | Inter Regular（tnum） | numbers only 极小子集，按需 | `Inter-TabularNumbers.ttf` | 2.9KB | 系统 sans |
| 等宽（编号 / ID） | JetBrains Mono Regular | 按需加载 | `JetBrainsMono-Regular.ttf` | 6.4KB | 系统 monospace |

## 字表口径

- 正文字表：`chars/luowen-body.txt`，保核心 583 汉字 + 真实 UI 文案词频 top170
  补字，共 753 汉字 + ASCII/中文标点 = 823 个可用字符；标题 / 注音两角色仍用
  `chars/luowen-core.txt`（653 字符）。
- 规格目标「正文常用 2500 字」是 web 端 woff2 口径。2026-12-18 fontTools 4.68.0
  实测：2500 常用字 OTF/CFF 726196B（709.2KiB）、TTF/glyf 906908B（885.7KiB），
  Android 不能直接加载 woff2，两格式均超 200KiB 红线，2500 字不可达；OTF 在红线内
  约可装 900 常用字。故正文按体积红线取核心高频字表，生僻字回落系统全量 CJK 字。
  后续如需扩字，调 `subset_generate.py --top-n` 并重跑，体积超红线脚本会直接报错拒绝打包。
- 重写字表：`python3 subset_generate.py --refresh-chars --books-dir ../../books`。

## 许可红线

- 全部源字体为 **SIL OFL 1.1**（Noto Serif/Sans CJK、Inter、JetBrains Mono），
  允许应用内嵌与再分发；无 GPL/LGPL/MPL 等 copyleft 字体。
- 未引入 Wikipedia / OpenStreetMap / CC-CEDICT 等数据或其派生字体资产。
- 字体来源、版本、版权方登记在 `LICENSE-OFL.txt`，与气泡数据「每条有出处」同口径。

## 收口后如何被识别

文件名命中 `manifest.json` 对应 `candidates` 任一即被 `FontRegistry` 按优先级
注入（大小写不敏感）。粗体不单独打包：View 侧由 `Typeface.create(serif, BOLD, false)`
派生，系统缺粗重时 `Paint.isFakeBoldText` 合成加粗。

## 不在本层做的事

- 不硬编码字体名猜平台字体；
- 不在阅读层下载字体（离线 / 流量受控）；
- 注音小字不随宋体走，按规格用无衬线 10sp；
- 超出体积红线的内置资产会被加载器拒绝并回落系统字体，不强行打包。

## 重建与校验（D-03：只校验不写盘）

```bash
# 1) 校验盘上资产与 coverage.json 是否一致（不需要源字体，CI 与接手都跑这条）
python3 app/src/main/assets/fonts/subset_generate.py --verify-only

# 2) 真正重建（需要 Noto CJK TTC 与 Inter / JetBrains Mono 可变字体）
python3 subset_generate.py --noto-dir /usr/share/fonts/opentype/noto \
    --inter-src /path/Inter-VF.ttf --jbm-src /path/JetBrainsMono-VF.ttf
```

`--verify-only` 逐角色比四项：字节数、字形数、体积红线、必覆盖 77 字是否全在 cmap；
全绿 `exit 0`，任一不符 `exit 1` 并打印差在哪。**重建前后各跑一次**：前一次证明
「基线没被动过」，后一次证明「重建结果与账一致」——这就是「重建一次不改变体积与覆盖」的自证闭环。

## glyphs 与 coveredChars 差的那 1 个是什么（glyphUnmapped）

正文子集 `glyphs=824`、`coveredChars=823`（标题 / 注音两角色为 654 / 653），差 1 个
不是丢字，是 `.notdef`：子集器在 `notdef_outline=True` 下强制保留的轮廓占位字形，
设计上永远不进 cmap。同理 `Inter-TabularNumbers.ttf` 有 14 个、
`JetBrainsMono-Regular.ttf` 有 3 个「无名字形」，那是 GSUB `tnum` / `kern` 的替代形，
只能经特性触达。逐角色拆解已写进 `coverage.json` 的 `jobs[].glyphUnmapped`（schema v2）。

**判缺字只看 `missingChars`，不看 `glyphs - coveredChars`**——后者永远差至少 1。
