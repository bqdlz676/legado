package io.legado.app.ui2.reader.gesture

/**
 * 阅读页手势意图：点按 / 滑动经 [GestureIntent.from] 裁决后的纯结果，渲染层不回读指针状态。
 *
 * 为何用 sealed 接口而不是枚举：后续可能挂章节号、滚动比例等负载，密封集合可扩子类；
 * 现阶段全部为 object，零 Compose 依赖，可直接单测。
 */
sealed interface GestureIntent {

    /** 上一页。 */
    object PrevPage : GestureIntent

    /** 下一页。 */
    object NextPage : GestureIntent

    /** 呼出 / 收起阅读菜单。 */
    object OpenMenu : GestureIntent

    /** 打开目录。 */
    object OpenToc : GestureIntent

    /** 向下滚动（内容上移）。 */
    object ScrollDown : GestureIntent

    /** 向上滚动（内容下移）。 */
    object ScrollUp : GestureIntent

    /** 未识别 / 关闭手势后忽略。 */
    object None : GestureIntent

    companion object {

        /**
         * 触控九宫 core 桥（并行观测；可见三带裁决仍以 [TapZone] 为准）。
         * 桥为纯 JVM 薄封装，状态 / 统计经只读访问器回读。
         */
        internal val tapZoneBridge = TapZoneBridge()

        /**
         * 手势 → 意图全组合裁决表（[tapZoneEnabled] 为 false 时一切归 [None]）：
         *
         * | 点按区 \ 主轴 | 无滑动 None | 横向 Horizontal | 纵向 Vertical |
         * |---|---|---|---|
         * | Left 左区 | PrevPage | PrevPage | ScrollUp |
         * | Center 中央 | OpenMenu | OpenToc | OpenMenu |
         * | Right 右区 | NextPage | NextPage | ScrollDown |
         * | None | None | None | None |
         *
         * 轴方向正负暂不在本表拆分：纵向上下 / 横向左右由后续指针轨迹单回灌，
         * 本表只保证 4×3 组合逐条有定义、不抛异常。
         */
        fun from(
            tap: TapZone,
            swipe: SwipeAxis,
            tapZoneEnabled: Boolean,
        ): GestureIntent {
            if (!tapZoneEnabled) return None
            tapZoneBridge.setConfig(0.3f)
            // 三带 → core 九宫探测点：左 / 中 / 右分别取代表横坐标；None 不带坐标，不进 core。
            val probeX = when (tap) {
                TapZone.Left -> 10f
                TapZone.Center -> 50f
                TapZone.Right -> 90f
                TapZone.None -> null
            }
            if (probeX != null) {
                tapZoneBridge.tap(probeX, 50f, 100f, 100f, System.currentTimeMillis())
            }
            return when (swipe) {
                SwipeAxis.None -> when (tap) {
                    TapZone.Left -> PrevPage
                    TapZone.Center -> OpenMenu
                    TapZone.Right -> NextPage
                    TapZone.None -> None
                }
                SwipeAxis.Horizontal -> when (tap) {
                    TapZone.Left -> PrevPage
                    TapZone.Center -> OpenToc
                    TapZone.Right -> NextPage
                    TapZone.None -> None
                }
                SwipeAxis.Vertical -> when (tap) {
                    TapZone.Left -> ScrollUp
                    TapZone.Center -> OpenMenu
                    TapZone.Right -> ScrollDown
                    TapZone.None -> None
                }
            }
        }
    }
}
