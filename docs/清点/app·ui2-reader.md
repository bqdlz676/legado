# app / ui2/reader 类清单（机检）

类 13 个，跨文件 12 个，其中简单类名在他处另有同名 0 个。

- `GestureIntent` sealed interface，`ui2/reader/gesture/GestureIntent.kt:9`，文件 76 行 —— 阅读页手势意图：点按  滑动经 [GestureIntent.from] 裁决后的纯结果，渲染层不回读指针状态。 为何用 sealed 接口
- `GestureSettings` data class，`ui2/reader/gesture/GestureSettings.kt:10`，文件 40 行 —— 阅读手势开关与边带比例。纯数据类，零 Compose 依赖，可序列化回写设置层。 @property tapZoneEnabled 点按分区
- `SwipeAxis` enum class，`ui2/reader/gesture/SwipeAxis.kt:12`，文件 44 行 —— 滑动主轴分类：横向翻页、纵向滚动、未达阈值 [None]。 本类只判「往哪条轴滑」，不判方向正负；方向（上下、左右）由点按区或上层指针轨迹补
- `TapZone` enum class，`ui2/reader/gesture/TapZone.kt:8`，文件 51 行 —— 阅读屏横向点按分区：左区上一页、右区下一页、中央开菜单；[None] 为非法几何兜底。 分区只判横向三段，纵向不切；纵向滑动另由 [Swip
- `BrightnessModel` object，`ui2/reader/menu/BrightnessModel.kt:9`，文件 26 行 —— 屏幕亮度纯数值模型：档位夹在 [MIN]..[MAX]，增量叠加后再夹取。 为何不直接取系统亮度值：阅读页亮度走应用内叠层（dim 层 al
- `MenuActions` object，`ui2/reader/menu/MenuActions.kt:10`，文件 44 行 —— 各页签条目文案表：只给展示标签，动作绑定由渲染层按下标回连， 本对象不持有回调、不读皮肤，纯函数可单测。 每档 4–6 条：少于 4 条页签
- `MenuTab` enum class，`ui2/reader/menu/ReaderMenuState.kt:8`，文件 37 行 —— 阅读菜单页签：主题  字体  目录  设置。 顺序固定对应底部四段导航；新增页签时同步补 [MenuActions.itemsFor] 全分
- `ReaderMenuState` data class，`ui2/reader/menu/ReaderMenuState.kt:17`，文件 37 行 —— 阅读菜单显隐与页签状态。状态不可变，变更一律走 [toggle]  [show]  [hide] 返回新副本， 便于 Compose 状态比
- `ReaderMotion` object，`ui2/reader/menu/ReaderMotion.kt:17`，文件 33 行 —— 阅读菜单与书页入场动效档。 时长写死不读皮肤 `motion` 预算：菜单滑入是固定节奏 240ms，书页淡入只做淡入不做位移动画， 避免翻
- `TurnDirection` enum class，`ui2/reader/turn/TurnDirection.kt:9`，文件 30 行 —— 翻页方向：相对当前页的前进  后退  不动。 方向由页号差推导，与具体手势解耦：手势层给意图，调度层落页号，方向只看页号差， 这样目录跳章、
- `TurnGuard` class，`ui2/reader/turn/TurnGuard.kt:7`，文件 25 行 —— 翻页合法性守卫：在调度之前先挡掉越界  原地  空目录的请求， 与 [TurnScheduler] 分开——守卫只判能不能翻，调度才定怎么翻
- `TurnRequest` data class，`ui2/reader/turn/TurnRequest.kt:12`，文件 18 行 —— 一次翻页请求：从 [from] 页翻到 [to] 页（均 0 基），[animated] 为 true 时按 [durationMs] 播过
- `TurnScheduler` class，`ui2/reader/turn/TurnScheduler.kt:11`，文件 48 行 —— 翻页调度：把「想去第 to 页」的裸意图裁决成 [TurnRequest]，负责越界夹取、动画档位与连点合并。 分层理由：裁决规则集中在本类
