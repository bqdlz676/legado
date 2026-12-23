# U17 阅读器手势与翻页调度 · 写码回执（20261206）

范围：`ui2/reader/` 三包 12 件主代码 + 3 件 JUnit 测试；与既有 `ui2/reading/`（页面骨架）分开，只新增，未改旧 `ui/`，未 git 写，未本地编译，未联网。

## 12 件清单与行数
- gesture（纯 Kotlin，可单测）：TapZone(50) 左/中/右/None，width≤0 归 None；SwipeAxis(43) 横/纵/None，取主轴绝对值大者；GestureIntent(75) 七态 sealed + from 全组合裁决；GestureSettings(39) 双开关 + edgeRatio，clamped 夹 0.15..0.45。
- turn：TurnRequest(17) from/to/animated/durationMs；TurnScheduler(47) 越界夹取、相邻才动画、跳章瞬时、连点合并留末次；TurnGuard(24) canTurn/isSamePage；TurnDirection(29) Prev/Next/None 按页号差推导。
- menu：ReaderMenuState(36) visible+tab，toggle/show/hide；MenuActions(43) 四页签各 5 条；BrightnessModel(25) clamp 0.1..1.0、apply 叠加再夹；ReaderMotion(32) 菜单滑入 240ms、书页淡入 180ms。
- 主代码合计 460 行；无 material3，本批不含取色组件故无硬编码色值，测试仅 org.junit。

## 手势映射表（tapZoneEnabled=false 一律 None）
- 无滑动：Left→PrevPage，Center→OpenMenu，Right→NextPage，None→None。
- 横向：Left→PrevPage，Center→OpenToc，Right→NextPage，None→None。
- 纵向：Left→ScrollUp，Center→OpenMenu，Right→ScrollDown，None→None。
- 轴只判横/纵，方向正负留待指针轨迹回灌；4 区 ×3 轴逐条有定义、不抛。

## 翻页调度规则
- 页号夹回 [0,total-1]；total≤0 两号落 0，不抛异常。
- 相邻（差≤1）且换页才 animated，时长 220ms；跳章 / 同页 animated=false、时长 0。
- coalesce 连发请求只留末次；空列表返回 null。
- 守卫：目录空、当前/目标越界、同页均拒绝翻页。

## 测试条数（org.junit，禁 kotlin.test）
- GestureIntentTest 25；TurnSchedulerTest 18；ReaderMenuTest 15；合计 58 条。

## 未验证项
- Compose 渲染、@Preview、真机手势链路与帧率待云端 CI（本地禁编译）；本批未接 pointerInput 修饰层，方向正负与甩动速度未回灌；菜单条目动作绑定待渲染单回连。

## 判重
DUP: 旧 core/gesture、compute 翻页与旧 ui 有同名概念；包名不同、职责分层不同，同名+同包职责+同语义三项未全确凿，按唯有直写，未封存、判废 0。

RECEIPT: U17 | 新建 12 | 测试 58 条 | 判废 0 | 对照组 0
CI: 待云端（本地禁编译）
OUT: docs/写码-U17-批单-reader-gesture-20261206.md
