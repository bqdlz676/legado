package io.legado.app.ui.book.read.view

import io.legado.app.ui.book.read.host.ThemeHost2Kind
import io.legado.app.ui.book.read.host.ThemeHost2State

/**
 * FU-259 四主题切换面板视觉排布纯函数（乙-1 阅读页视觉层）。
 *
 * 本件不持 Compose 注解、不触 View、不持有色值；四主题顺序与展示名取自宿主枚举
 * [ThemeHost2Kind]，ARGB 色值由宿主解析器从 `colors_ink.xml` 既有资源取，本层只做
 *  chips 排布与稳定 key 决策。切换只重绘不重建：Composable 以 [ThemePanelPlan.stableKey]
 *  作为内容 key，主题 id 不变则复用同一组节点。
 *
 * 三态落点：
 *  - 无数据：[ThemeRender.DISABLED] —— 尚未装载任何主题，骨架占位；
 *  - 加载：[ThemeRender.SKELETON] —— 色值解析中，不触碰上一主题色值；
 *  - 失败：[ThemeRender.FAILURE] —— 未知主题或解析异常，保留上一主题并登记原因。
 */

/** 主题面板渲染落点枚举。 */
enum class ThemeRender {
    /** 无数据：空占位。 */
    DISABLED,

    /** 解析中：骨架占位。 */
    SKELETON,

    /** 失败：原因提示，上一主题保留。 */
    FAILURE,

    /** 已载态：四个主题 chips 可点选。 */
    READY
}

/** 单个主题 chip 排布决策。 */
data class ThemeChipPlan(
    val id: String,
    val name: String,
    val active: Boolean
)

/**
 * 主题面板排布决策（不可变）。
 *
 * @param render 渲染落点
 * @param enabled 面板是否可交互
 * @param activeId 当前生效主题 id；无数据态为空串
 * @param chips 四个主题 chip，顺序固定为纸白 / 墨玉 / 暖金 / 夜青
 * @param stableKey 内容稳定 key；无数据态回退固定占位键，禁止空 key 触发重建
 * @param errorText 失败原因；非失败态为 null
 */
data class ThemePanelPlan(
    val render: ThemeRender,
    val enabled: Boolean,
    val activeId: String,
    val chips: List<ThemeChipPlan>,
    val stableKey: String,
    val errorText: String?
)

/** 主题视觉排布计算入口。 */
object ThemeVisualPlan {

    /** 无数据态稳定 key 占位。 */
    const val FALLBACK_KEY = "theme-default"

    /** 失败原因空白兜底文案。 */
    const val FALLBACK_ERROR = "主题色解析失败"

    /** 四主题固定顺序（与 [ThemeHost2Kind.entries] 声明顺序一致）。 */
    val KINDS: List<ThemeHost2Kind> = ThemeHost2Kind.entries

    /**
     * 由宿主状态推导面板排布决策。
     *
     * 优先级：失败 > 无数据 > 解析中 > 已载态。chip 列表恒为四主题全量，active 标记按
     * id 全等匹配；未知 id 落失败态时 activeId 保留宿主上一主题。
     */
    fun plan(state: ThemeHost2State, resolving: Boolean): ThemePanelPlan {
        val reason = state.error?.ifBlank { FALLBACK_ERROR }
        return when {
            state.isFailure -> failure(state, reason ?: FALLBACK_ERROR)
            state.isNoData -> disabled()
            resolving -> skeleton(state)
            else -> ready(state)
        }
    }

    private fun disabled(): ThemePanelPlan = ThemePanelPlan(
        render = ThemeRender.DISABLED,
        enabled = false,
        activeId = "",
        chips = chipsOf(""),
        stableKey = FALLBACK_KEY,
        errorText = null
    )

    private fun skeleton(state: ThemeHost2State): ThemePanelPlan = ThemePanelPlan(
        render = ThemeRender.SKELETON,
        enabled = false,
        activeId = state.id,
        chips = chipsOf(state.id),
        stableKey = stableKeyOf(state.id),
        errorText = null
    )

    private fun failure(state: ThemeHost2State, reason: String): ThemePanelPlan = ThemePanelPlan(
        render = ThemeRender.FAILURE,
        enabled = true,
        activeId = state.id,
        chips = chipsOf(state.id),
        stableKey = stableKeyOf(state.id),
        errorText = reason
    )

    private fun ready(state: ThemeHost2State): ThemePanelPlan = ThemePanelPlan(
        render = ThemeRender.READY,
        enabled = true,
        activeId = state.id,
        chips = chipsOf(state.id),
        stableKey = stableKeyOf(state.id),
        errorText = null
    )

    private fun chipsOf(activeId: String): List<ThemeChipPlan> = KINDS.map { kind ->
        ThemeChipPlan(
            id = kind.id,
            name = kind.displayName,
            active = kind.id == activeId
        )
    }

    private fun stableKeyOf(id: String): String = id.ifBlank { FALLBACK_KEY }
}
