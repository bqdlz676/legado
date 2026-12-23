# app / ui2/page 类清单（机检）

类 7 个，跨文件 5 个，其中简单类名在他处另有同名 3 个。

- `Corner` enum class，`ui2/page/curl/CurlGeometry.kt:8`，文件 89 行 ⚠同名3处 —— 可卷曲的四个页角。 *
- `CurlGeometry` data class，`ui2/page/curl/CurlGeometry.kt:19`，文件 89 行 ⚠同名2处 —— 翻页折角的几何快照：折起的角、锚点（该角在页面上的原始坐标）、卷起半径与折角弧度。 纯数据，零 Compose 依赖，可在单测里直接比对。 
- `Anchor` private data class，`ui2/page/curl/CurlGeometry.kt:33`，文件 89 行 ⚠同名6处 —— 四角锚点坐标表，顺序与判定一一对应。 *
- `Quadruple` private data class，`ui2/page/curl/CurlMesh.kt:49`，文件 54 行 —— 四条边方向分量的小载体，避免函数返回 Triple 装不下。 *
- `TurnThreshold` data class，`ui2/page/curl/TurnThreshold.kt:9`，文件 26 行 —— 翻页裁决阈值：拖拽距离（px）与甩动速度（px事件）任一达标即判翻页，防误触。 纯数值，零 Compose 依赖，可单测。
- `PageDragState` class，`ui2/page/gesture/PageDragState.kt:13`，文件 74 行 —— 翻页拖拽会话状态：是否在拖、当前指针位置、判定出的页角， 外加累计拖拽路程与最近一次甩动速度估计，供翻页裁决使用。 字段由拖拽修饰层回写，对
- `TurnAnim` data class，`ui2/page/gesture/TurnAnimator.kt:10`，文件 26 行 —— 翻页动画快照：折角弧度从 [from] 收到 [to]，时长 [durationMs]。 纯数据，可单测。
