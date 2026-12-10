package io.legado.app.help.audio.sound

/**
 * D27 全 App 响应音效事件目录（切片-23 §音效设计；口径 F-34）。
 *
 * 每个事件对应一条「事件 → 音效」归宿：
 * - [silent] = true 的事件为规格显式无声项（气泡消失、放大镜消失），不绑定资源、永不发声；
 * - 其余事件绑定一个公版合成采样资源，[durationMs] 为规格时长上限（毫秒，验收 ±20%）。
 *
 * 注册表字段（[volume] / [priority] / [stackable]）：规格未逐项指定，按通道惯例取实现缺省值
 * （音量 0–1、优先级越大越先抢占、是否允许与其他流叠加）；后续规格细化后在本枚举内调整，
 * 不在调用方各自传参（F-73 待规格项）。
 */
enum class SoundEffect(
    val eventKey: String,
    val rawResourceName: String?,
    val durationMs: Int,
    val silent: Boolean,
    val volume: Float,
    val priority: Int,
    val stackable: Boolean,
) {

    /** 点按钮/图标：极短促木鱼单敲 20ms，像指尖轻叩桌面，不是机械 click。 */
    TAP_BUTTON("tap_button", "ink_tap", 20, false, volume = 1f, priority = 1, stackable = true),

    /** 翻页：宣纸两层——掀角纸面摩擦 80ms + 纸落轻微闷响 40ms，合计 120ms。 */
    PAGE_TURN("page_turn", "ink_page_turn", 120, false, volume = 1f, priority = 1, stackable = false),

    /** 气泡墨爆：浓墨落水闷响 60ms + 金粉飞溅细碎响 30ms，合计 90ms。 */
    BUBBLE_INK("bubble_ink", "ink_bubble", 90, false, volume = 1f, priority = 1, stackable = true),

    /** 气泡消失：规格显式无声，不提。 */
    BUBBLE_DISMISS("bubble_dismiss", null, 0, true, volume = 1f, priority = 1, stackable = false),

    /** 半屏 Sheet 弹起：竹简展开轻擦 100ms。 */
    SHEET_OPEN("sheet_open", "ink_sheet_open", 100, false, volume = 1f, priority = 1, stackable = false),

    /** 半屏 Sheet 关闭：竹简卷回 80ms。 */
    SHEET_CLOSE("sheet_close", "ink_sheet_close", 80, false, volume = 1f, priority = 1, stackable = false),

    /** 长按放大镜出现：极轻玻璃嗡鸣 50ms，像手指在玻璃上划。 */
    MAGNIFIER_SHOW("magnifier", "ink_magnifier", 50, false, volume = 0.8f, priority = 1, stackable = true),

    /** 放大镜消失：规格显式无声。 */
    MAGNIFIER_HIDE("magnifier_hide", null, 0, true, volume = 1f, priority = 1, stackable = false),

    /** 胶囊 Tab 切换：短促金石相叩 15ms，像两枚铜钱轻碰。 */
    TAB_SWITCH("tab_switch", "ink_tab", 15, false, volume = 1f, priority = 1, stackable = true),

    /** 成功（保存/导出完成）：极短编钟单音 80ms，像玉器轻击。 */
    SUCCESS("success", "ink_success", 80, false, volume = 1f, priority = 2, stackable = true),

    /** 失败/错误：极短促低音木鱼 30ms，不刺耳。 */
    ERROR("error", "ink_error", 30, false, volume = 1f, priority = 1, stackable = true),

    /** 删除（右滑碎墨）：墨滴碎开细碎声 40ms，跟碎墨动画同步。 */
    DELETE("delete", "ink_delete", 40, false, volume = 1f, priority = 1, stackable = true),

    /** 推演交战：大鼓重击 120ms（沿用 F-26 配乐那条保留）。 */
    BATTLE_CLASH("battle_clash", "ink_battle", 120, false, volume = 1f, priority = 3, stackable = false),

    /** 推演渡口闪光：极轻水波拍岸 50ms。 */
    RIVER_CROSS("river_cross", "ink_river", 50, false, volume = 0.9f, priority = 1, stackable = true);

    /** 是否可发声：显式无声事件之外均可发声。 */
    val audible: Boolean get() = !silent

    companion object {
        private val byKey: Map<String, SoundEffect> = entries.associateBy { it.eventKey }

        /**
         * 按规格 `play(name)` 的事件名查归宿；未登记名返回 null，
         * 调用方按静默 no-op 处理（验收判据 8：资产/命名缺失不崩）。
         */
        fun byEventKey(name: String): SoundEffect? = byKey[name]
    }
}
