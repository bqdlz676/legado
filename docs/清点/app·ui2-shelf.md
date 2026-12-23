# app / ui2/shelf 类清单（机检）

类 6 个，跨文件 6 个，其中简单类名在他处另有同名 2 个。

- `ParallaxLayer` data class，`ui2/shelf/parallax/ParallaxLayer.kt:9`，文件 17 行 —— 书架页单个视差层。 @param depth 纵深次序：越小越靠后（远景），越大越靠前（近景）。 @param parallaxFactor
- `ParallaxStack` object，`ui2/shelf/parallax/ParallaxStack.kt:11`，文件 43 行 —— 书架页三层视差表： - [background] 背景地形，纵深 0，倍率 0.15（最慢，最远）； - [spine] 书脊，纵深 1，倍
- `SpineGeometry` data class，`ui2/shelf/spine/SpineGeometry.kt:10`，文件 29 行 —— 书脊几何：宽  高  厚度（dp 语义）。 厚度只决定侧立面宽度，不参与高度计算；宽高厚三者字段互相独立，便于单测对照。
- `TerrainGrid` class，`ui2/shelf/terrain/TerrainGrid.kt:12`，文件 73 行 ⚠同名2处 —— 书架立体地形网格：列行划分的等距隆起面。 起伏由自写整数 hash + 双线性插值（值噪声）确定性生成，不依赖 [kotlin.random
- `TerrainLayout` data class，`ui2/shelf/terrain/TerrainLayout.kt:13`，文件 27 行 —— 等距地形布局：格宽  格高（px 语义）与隆起压深比。 投影口径（等距轴测）： x = (col - row) * cellWidth  2
- `TerrainLod` data class，`ui2/shelf/terrain/TerrainLod.kt:13`，文件 42 行 ⚠同名2处 —— 地形精度档。 - level 0：全精度，逐格采样，深度阴影开启。 - level 1：降精度——格子步长翻倍（[step] = 2）、深度
