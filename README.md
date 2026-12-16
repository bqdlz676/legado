# 落文 · 对照版（V1）

> 分支：`feat/CONTRAST-20261216`（孤儿分支，根即本工程）　applicationId：`com.legado.app.contrast`　应用名：落文·对照
> 依据：`落文-对照版-审阅与重设计-20261216.md`

## 这是什么

「对照版」不是把旧仓改一改，而是按重设计报告从零落的最小可跑内核，用来与正式包并排对照：

- 业务层旧仓 1,601,003 行 Kotlin 一行不搬：只保留 W1 工艺内核 602 行 + 子集数据 + W3 按报告保留账取回的 Legado 排版引擎
  （`core-engine/`，`core/text` 857 文件 + 4 合同文件 = 861 文件 72,890 行，业务前只经 `LayoutEngine` 一个门面进入，GL-013 守卫单测钉死）。
- 推演引擎（W4-A，`sim/` 纯 Kotlin 零依赖）：地形（高度 0..9、坡度/渡口/鸟道/可见度）、A* 行军与包抄、
  士气/疲劳/断粮、11 条优先级意图、兰彻斯特平方律遭遇战、七类胜负判定 + 剧本事件；自带 JSON 解析与 9 个单测。
  资产：`assets/campaigns/{gaixia,changping}.json` + `assets/heightmaps/{gaixia,changping}.txt`（垓下 44×44 / 长平 32×32）。
- 四处「更好」：token 单源（`design/Tokens.kt`）、工艺表驱动（`craft/`：1 个 `CraftKernel` + 6 行 `CraftSpec`）、
  四态模板（`ui/Common.kt` 的 `UiState`/`StateFrame`）、单测钉死契约锚点（干支、消歧、竖排网格、内核不变量）。

## 灵魂闭环（GL-005）在对照版里的路径

1. 书架（`ui/ShelfScreen.kt`）→ 点《春秋左传·选》
2. 阅读页竖排（`ui/ReaderScreen.kt` + `ui/VerticalText.kt`，18sp / 行距 1.8 / 列距 2.5，列自右向左）
3. 点字出气泡（`ui/Bubble.kt`，`cubic-bezier(0.34,1.56,0.64,1)` 250ms）
4. 点「晋」→ `Disambiguator` 按年代锚点（前 722，春秋）命中「春秋晋国」；朝代/今简称列其他义项不默认命中
5. 点「鲁隐公元年」任一字 → 纪年卡：公元前 722 年 · 己未年 · 生肖羊（`Chronology`，已与 `calendar/ganzhi_years.tsv` 交叉验证）

另三屏：纪年表（鲁隐公十一年 + 僖公三十年）、工艺折叠实验（6 行 CraftSpec 任投事件看 stage/mark/指标/计数）、
推演沙盘（`ui/SimScreen.kt`：切垓下/长平，Canvas 画高度图与军队圆点，「开始推演」逐回合出日志与终局）。

## 目录

```
.github/workflows/contrast.yml   对照版专用 CI：单测 + assembleDebug → artifact luowen-contrast-debug
app/build.gradle.kts             compileSdk 36 / minSdk 26 / AGP 8.13.2 / Kotlin 2.4.20 / Compose BOM 2026.06.01
app/src/main/assets/
  books/zuozhuan.txt             古文观止公版选段（郑伯克段于鄢・烛之武退秦师），首行含「鲁隐公元年」
  books/lunyu.txt                论语・学而第一（公版）
  lexicon/char_dict.tsv          dict/char_dict_cn.tsv 子集（399 字全命中，带 source/confidence）
  lexicon/states.tsv             春秋国名/朝代/今简称消歧表（带区间与置信）
  chronology/lu_chronology.tsv   鲁隐公元年—十一年 + 僖公三十年（干支经主仓年表交叉验证）
  tools/build_assets.py          以上全部由脚本从 origin/main assets 抽取，可复跑
```

## 验收锚点（单测）

| 测试类 | 钉住的契约 |
|---|---|
| `ChronologyTest` | 前 722=己未·羊；前 630=辛卯·兔；公元 4=甲子；2026=丙午 |
| `DisambiguatorTest` | 前 722 锚点下「晋」→ 春秋晋国（high）；无锚点回退 high；low 永不默认命中；「鲁隐公元年」→ 722/己未 |
| `VerticalTextLayoutTest` | 列距 2.5×字宽、行距 1.8×字宽、列自右向左、hitTest 回字、分页、最长词覆盖 |
| `CraftKernelTest` | 茜素红闸门/标记序/幂等；越界钳制→Degraded；NaN→Failed；锑黄墨拒收；石青闸门需第二参数；Reset 不清统计 |
| `SeedParsersTest` | 资产表解析容错：跳表头/坏行不崩 |
| `LayoutEngineTest` | 门面几何一致、标点/rows=0 兜底、GL-013 守卫（仅 `LayoutEngine.kt` 可引 `io.legado.app.core.text`） |
| `SimEngineTest` | JSON、战役解析、地形规则、A*、意图优先级、平方律、垓下/长平自动推演终止、override+snapshot/restore |

## 与正式包的关系

- 并存安装：applicationId 带 `.contrast` 后缀；versionCode 38000（不低于 GL-009 地板）。
- 不碰正式仓 main 分支的任何文件；同仓但孤儿分支，零合并冲突。
- 已知边界：本对照版覆盖「灵魂闭环 + 工艺折叠 + 四态模板 + 契约锚点 + 竖排引擎门面 + 推演沙盘（垓下/长平）」，
  不含 3D 地球仪、全量数据（人物/典故/大字表）、横排模式与发现/搜索/设置页（报告 W3–W5 待做）。