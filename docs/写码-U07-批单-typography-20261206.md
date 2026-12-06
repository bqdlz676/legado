# U07 版式排印层 · 写码回执（20261206）

范围：`ui2/typo/` 三包 12 件 + 3 测试；未改旧 `ui/`，未 git 写，未本地编译，未联网，未引 material3。

## 12 件清单与行数
- metric（纯 Kotlin 数学，可单测）：TypeMetrics(42) sp/em/dp→px 线性换算；TypeScale(57) TypeKind 五级阶梯 + typeFor；TextMeasurer(171) LineBreaker 断行避头尾；IndentRule(41) 标题/对话/正文缩进规则。
- render（Compose）：BodyText(59) BasicText + 皮肤行高字距 + 缩进；DropCap(41) 首字下沉两行，暗皮 ink5 反转；RubyText(59) 注音上标 0.5 倍 textTertiary，空注音只画正文；AnnotationText(66) 夹批双行右对齐 + strokeHairline 竖线。
- adjust（Compose + 纯逻辑）：ReadableWidth(17) 34em 版心上限；TypeAdjuster(109) 0.8–1.6 步进 0.1 滑杆 + 皮肤弹簧；JustifyToggle(80) 自绘对齐小方块无图标；TypoPreview(76) 三套皮肤 + 控件共 4 个 @Preview。
- 主代码合计 818 行；测试 3 件 283 行。

## 断行与避头尾
中文按字断、英文按词断；收尾标点（。，、；：？！”’）】》…）不行首回挂上一行，起始标点（“‘（【《「）不行尾整词移下行，超长词按字强断，行首空格弃、行尾空格裁。

## 字号阶梯（基准 sp，乘皮肤 scale）
Title 18 > Body 16 > Caption 13 > Annotation 11 > Rubric 10；行高倍率与字距一律取自 `SkinType.lineHeight / letterSpacing`，组件内不写死；仅正文缩进 2em，其余顶格。

## 降级 / 边界
- density/屏宽 ≤0 回落不抛异常；字号缩放夹 0.5–1.6，1.6 倍不溢出；行高倍率夹 ≥1，字距夹 -0.1..0.3。
- 空串断行返回空表；空注音只渲染正文；空白夹批不出竖线；超宽屏版心封顶 34em，窄屏退回整屏宽。
- 注音行高 1.2 倍字号留余量，夹批行距 2dp 间距，小字号下不叠字。

## 测试条数（org.junit，禁 kotlin.test）
- LineBreakerTest 15 条；TypeScaleTest 14 条；IndentRuleTest 14 条；合计 43 条。

## 未验证项
- Compose 渲染、@Preview 出图、滑杆拖拽手感与真机字号观感待云端 CI 与真机（本地禁编译）；调节 scale 与阅读页接线、注音/夹批密度排版归后续接线层。

RECEIPT: U07 | 新建 12 | 测试 43 条 | 判废 0 | 对照组 0
CI: 待云端（本地禁编译）
OUT: docs/写码-U07-批单-typography-20261206.md
