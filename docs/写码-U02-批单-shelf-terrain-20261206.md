# U02 书架立体地形视觉层 · 写码回执（20261206）

范围：`ui2/shelf/` 三包 12 件主代码 + 3 件 JUnit 测试；未改旧 `ui/`，未 git 写，未本地编译，未联网。

## 12 件清单与行数
- terrain：TerrainGrid(72) 自写 hash + 双线性插值值噪声，确定性禁 Random；TerrainLayout(26) 等距投影 x=(col-row)·w/2、y=(col+row)·h/2−height·depthScale；TerrainShading(24) 高度五阶墨色分层，返回带 alpha ARGB；TerrainLod(41) 精度档 step/阴影开关 + legFor 静态分类。
- parallax：ParallaxLayer(16) 纵深+倍率线性位移；ParallaxStack(42) 三层表 + factorOf 分段线性夹取；ScrollDamping(15) 一阶低通默认阻尼 0.18；DepthFade(16) 越深越淡，下限 0.35。
- spine：SpineGeometry(28) 宽高厚独立 + shadowSkew 左右对称 ±0.12；SpineShadow(83) 软阴影 ink2 α0.16 + 接触阴影 ink1 α0.28 封顶；SpineHighlight(68) 上缘 0.5dp gold2 高光线，暗皮降到 0.35；SpineGild(79) gold3 描边 + glowWarm 轻发光，enabled=false 只剩描边。
- 主代码合计 510 行；spine 三件各配绢帛墨金 / 宣纸素白两套 @Preview。

## 地形算法
- 格点高度 = 值噪声（四点整数 hash 双线性 + smoothstep）× relief（SkinMaterial.terrainRelief 0..1），输出夹到 0..1；sampleRow 逐列与 heightAt 一致。

## 三层视差参数
- 背景地形 depth 0 / 倍率 0.15；书脊 depth 1 / 倍率 0.4；浮层 depth 2 / 倍率 1.0；factorOf 越界夹两端，中间分段线性。

## 降级策略逐条
- LOD：fps<50，或 reduced/blurBudgetLowEnd 在位，或低端粒子预算 ≤ 常规 0.25，降一档；步长翻倍、关深度阴影，地形面本身不删。
- 纵深衰减：远层 alpha 下限 0.35，不消失、不留白。
- 烫金：关闭发光时保留描边，书名轮廓仍在。
- 边界：列行越界夹回；relief/damping/深度比越界夹区间，不抛异常、不留空白态。

## 测试条数（org.junit，禁 kotlin.test）
- TerrainGridTest 14；ParallaxTest 20；SpineGeometryTest 12；合计 46 条。

## 未验证项
- Compose 渲染、@Preview 出图、真机帧率与地形隆起观感待云端 CI 与真机（本地禁编译）；地形/视差/书脊与书架页编排的接消费由后续单完成，本单只留视觉层纯函数与 modifier。

RECEIPT: U02 | 新建 12 | 测试 46 条 | 判废 0 | 对照组 0
CI: 待云端（本地禁编译）
OUT: docs/写码-U02-批单-shelf-terrain-20261206.md
