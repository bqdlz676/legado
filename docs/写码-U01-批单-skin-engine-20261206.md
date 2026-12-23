# U01 可换皮肤引擎基础层 · 写码回执（20261206）

范围：`ui2/skin/` 四包 16 件 + 3 测试；未改旧 `ui/`，未 git 写，未本地编译，未联网。

## 16 件清单与行数
- model：SkinId(10) inline id 禁复用；SkinPalette(97) 26 槽 Long + missingSlots；SkinMaterial(20) 绢帛/模糊/纸纹/隆起；SkinMotion(52) 弹簧/时长/预算/reduced + normalized()。
- spec：SkinType(20) 字族字号阶梯；SkinSpec(57) 契约 + withDark/sanitized；SkinRegistry(30) all/default/byId/misses/resetMisses；BuiltinSkins(202) 三套内置全槽。
- compose：LocalSkin(10) staticCompositionLocalOf 缺省不抛；SkinProvider(70) Crossfade tween250，reduced 时长 0；SkinSwitcher(88) 圆点 paperRaised 填充/gold1 描边/选中 1.15/描述用名；SkinMissStats(31) monoid bump/snapshot/merge。
- modifier：SilkTexture(95) 经纬线密度>0.8 线距翻倍；FrostedGlass(77) blur+scrim，关模糊退纯 scrim；InkGlow(84) 暖冷径向辉光；InkStroke(74) hairline/strong 双描边。
- 主代码合计 1017 行；每个 public 组件配暗/亮/青瓷三套 @Preview。

## 色槽核验
- 26 槽（要求 ≥24）：ink1-5、gold1-3、paperBase/Raised/Sunken、surfaceOverlay、strokeHairline/Strong、textPrimary/Secondary/Tertiary、accent/warn/success/info、scrim、glowWarm/Cool、particleInk/Gold。
- 三套 missingSlots 均空；测试逐槽 alpha 非 0；暗亮文字/底色对比度 ≥4.5；组件内硬编码 ARGB 为 0（仅 BuiltinSkins 定义处填色）。

## 三套皮肤取向
- silkInkGold 绢帛墨金（暗）：绢底暖金、墨色五阶、描金三阶。
- celadonNightRain 青瓷夜雨（暗）：青瓷灰绿、雨雾冷光、青灰三线。
- ricePaperPure 宣纸素白（亮）：宣纸暖白、淡墨细描、金墨点题。

## 降级策略
- 纹理：密度>0.8 线距翻倍保帧率不删纹理；密度 0 不画线；透明度 0 全透。
- 模糊：blurEnabled=false 退纯 scrim 不留白；半径负夹 0；低端机关模糊不砍叠层。
- 动效：reduced/animate=false 时长归 0；低端粒子预算 < 常规；辉光强度夹 0..2。
- 数据：缺槽/越界回落默认返回修正副本，不抛异常、不留空白态。

## 测试条数（org.junit，禁 kotlin.test）
- SkinPaletteTest 14 条；SkinRegistryTest 13 条；SkinMotionTest 13 条；合计 40 条。

## 未验证项
- Compose 渲染、@Preview 出图、真机帧率与模糊辉光待云端 CI 与真机（本地禁编译）；字族解析、粒子层、隆起层由后续单消费，本单只留参数位。

RECEIPT: U01 | 新建 16 | 测试 40 条 | 判废 0 | 对照组 0
CI: 待云端（本地禁编译）
OUT: docs/写码-U01-批单-skin-engine-20261206.md
