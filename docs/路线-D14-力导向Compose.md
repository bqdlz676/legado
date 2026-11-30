# 路线 · D14 人物关系力导向图改 Compose Canvas（总控出，非写码方）

> 为什么这份由总控出：用户 2026-11-29 口径「技术路线不许写码代理出」——让实施者定自己的路线等于自评代验收。本页是 D14 派单的**输入附件**，写码代理只能按此路线实现，路线分歧须回传总控裁定，不得自行改路线。
> 现状事实（回源）：`app/src/main/assets/relation/cytoscape.min.js`、`app/src/main/assets/relation/index.html` 与 `app/src/main/java/io/legado/app/ui/main/RelationActivity.kt` 构成 WebView + cytoscape 的现役实现；规格裁决里 WebView 已作废，故该实现是「现役违规格」而非「未实现」。

## 一、决策

**自研 Compose Canvas 力导向，不引第三方图库，不复用 WebView。** 一期只做「当前人物 + 直连一层」，不做全图炸裂。

## 二、为什么不是引库

- 现成库（cytoscape/KG 图库/JS 桥）要么仍走 WebView 违规格，要么引入新依赖与授权台账，还要吃 APK 包体预算（包体现已超 25MB 待收）。
- 本项目已有 `InkTokens`/`ComponentPalette` 与 Canvas 绘制先例（星空层 `SkyStarSpritePainter`、沙盘 `SoftwareRasterizer`），自研延用现有视觉与帧预算口径，不新开一套设计语言。
- 部队规模：一层展开时节点上界可控（当前人 + 直连 < 60），自研足够撑 60fps；上全图才需要图库级优化，而全图不在本期。

## 三、算法与预算（写码判据，须逐条可测）

1. 力模型：斥力（库仑，k 按节点数归一）+ 弹簧（边自然长度按共现权重收缩：weight 高的强共现对弹簧更短）+ 向心（防飞散）；每帧 O(n²) 但 n<60，纯 Kotlin 计算在 16ms 预算内。〔2026-11-29 D14 验收缺陷修复 R4 回写：本句原写「随度归一」，最终口径定为按边 weight 收缩；取舍理由（观感分层、收敛速度、一层拓扑度分布）见 `docs/修复-D14-验收缺陷修复-2026-11-29.md` §R4。〕
2. 积分：速度 Verlet + 阻尼 0.85；连续 30 帧位移 < 0.5px 判收敛，停计算、只重绘。
3. 布局与交互回源规格：①点节点→成新中心、旧节点收回、新展开一层；②双击节点→弹人物半屏（复用既有 `PersonSheet` 口径）；③节点数上限 60，超限按共现权重截断并在角标说明。
4. 视觉：节点用墨色圆 + 名物徽标；边用暖金细线（`ComponentPalette` 内 token，禁造新色）；选中态用既有高亮 style。
5. 性能守卫：帧时间 P90 ≤ 16ms（Debug 允许 ≤ 24ms），首帧到可交互 ≤ 300ms；布局计算在主线程外协程，绘制在主线程。
6. 测试：JVM 层测力模型收敛与截断规则（纯函数可测）；Robolectric 层测「点击→换中心→旧节点收回」状态迁移；golden 截图 1 张（一层展开态）。

## 四、边界（不做什么）

- 不做全图、不做社区发现、不做时间轴演化（规格未要求）。
- 不动人物数据层（`PersonProfile`/`PersonDirectory`/共现边抽取）。
- 不清 WebView 资产：先接好 Compose 路径、验收通过后再在单独提交里删 `assets/relation/*` 与 WebView 壳（「先接好再删旧」）。
- 不顺手改 D11/D13 的渲染与缓存。

## 五、交付判据（验收用）

- `grep -rn "cytoscape" app/src/main` 归零；`RelationActivity` 不再加载 WebView。
- 三条交互可用 + 帧预算达标证据（bench 或日志采样）。
- 单测覆盖收敛/截断/状态迁移；golden 截图入档。
- 清单 D14 行从「⚠️违规格临时候选」转「🟢已修·待验证」，且备注写明旧 WebView 资产已删的提交号。
