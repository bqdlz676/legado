package io.legado.app.ui.book.read.host

import io.legado.app.R

/**
 * FU-259 四主题切换宿主（乙-1 阅读页）。
 *
 * 命名说明：仓内既有 `constant.Theme` 枚举与 `lib.theme.ThemeStore`，本件按查重纪律
 * 以 `Host2` 后缀并存为对照组，不改既有件。四主题为纸白 / 墨玉 / 暖金 / 夜青，
 * 色值一律取自既有 `res/values/colors_ink.xml` 资源，本文件不新造裸 `#RRGGBB` 字面量。
 *
 * 宿主层只持有不可变 [ThemeHost2State] 与 [ThemeHost2Action]；切换只触发重绘副作用，
 * 不重建整个阅读页；不持 View、不 startActivity。
 */

/** 主题色解析器：把资源色 id 解析为 ARGB Long。主接线层用 ContextCompat 实现，测试注入假实现。 */
fun interface ThemeColorResolver {
    fun resolve(resId: Int): Long
}

/** 四主题枚举：id / 展示名 / 背景·前景·强调三色资源 id，全部指向 colors_ink.xml。 */
enum class ThemeHost2Kind(
    val id: String,
    val displayName: String,
    val bgRes: Int,
    val fgRes: Int,
    val accentRes: Int
) {
    /** 纸白：绢帛浅底 + 墨色正文 + 朱红强调。 */
    PAPER_WHITE(
        id = "paper-white",
        displayName = "纸白",
        bgRes = R.color.ink_bg_page,
        fgRes = R.color.ink_text_primary,
        accentRes = R.color.ink_text_accent
    ),

    /** 墨玉：深墨底 + 绢帛正文 + 金强调。 */
    INK_JADE(
        id = "ink-jade",
        displayName = "墨玉",
        bgRes = R.color.ink_text_primary,
        fgRes = R.color.ink_bg_page,
        accentRes = R.color.ink_brand_gold
    ),

    /** 暖金：暖绢底 + 褐灰正文 + 金强调。 */
    WARM_GOLD(
        id = "warm-gold",
        displayName = "暖金",
        bgRes = R.color.ink_shelf_surface,
        fgRes = R.color.ink_text_secondary,
        accentRes = R.color.ink_brand_gold
    ),

    /** 夜青：暗色叠层底 + 浅绢正文 + 青光点缀。 */
    NIGHT_CYAN(
        id = "night-cyan",
        displayName = "夜青",
        bgRes = R.color.ink_bg_overlay,
        fgRes = R.color.ink_bg_surface,
        accentRes = R.color.ink_color_glow
    );

    companion object {
        /** 按 id 查主题；未知 id 返回 null。 */
        fun byId(id: String): ThemeHost2Kind? =
            entries.firstOrNull { it.id == id.trim() }
    }
}

/**
 * 四主题宿主状态（不可变）。
 *
 * @param id 主题 id（对应 [ThemeHost2Kind.id]）
 * @param bgArgb 背景色 ARGB Long
 * @param fgArgb 前景色 ARGB Long
 * @param accentArgb 强调色 ARGB Long
 * @param name 主题展示名
 * @param error 失败原因；null 表示无失败态
 */
data class ThemeHost2State(
    val id: String,
    val bgArgb: Long,
    val fgArgb: Long,
    val accentArgb: Long,
    val name: String,
    val error: String? = null
) {
    /** 无数据态：尚未装载任何主题。 */
    val isNoData: Boolean
        get() = id.isBlank() && error == null

    val isFailure: Boolean
        get() = error != null
}

/** 四主题宿主动作。 */
sealed interface ThemeHost2Action {
    /** 请求切换到指定 id 的主题。 */
    data class Switch(val id: String) : ThemeHost2Action
}

/**
 * 四主题 Store：状态持有 + 副作用登记。
 *
 * 三态落点：
 *  - 无数据：构造后未 [initTheme]，状态为空占位，界面展示骨架；
 *  - 加载：[switchTheme] 解析色值期间 [resolving] 为 true；
 *  - 失败：未知主题 id 或解析器异常时落失败态，保留上一主题，登记明确原因。
 */
class ThemeHost2Store(
    private val resolver: ThemeColorResolver = ThemeColorResolver { 0L },
    private val onRepaint: () -> Unit = {}
) {
    var state: ThemeHost2State = ThemeHost2State("", 0L, 0L, 0L, "")
        private set

    /** 色值解析进行中标记。 */
    var resolving: Boolean = false
        private set

    /** 装载默认主题（纸白），落地已载态。 */
    fun initTheme() {
        applyKind(ThemeHost2Kind.PAPER_WHITE)
    }

    /** 动作分发入口。 */
    fun dispatch(action: ThemeHost2Action) {
        when (action) {
            is ThemeHost2Action.Switch -> switchTheme(action.id)
        }
    }

    /** 请求切换主题：未知 id 落失败态；已知 id 进入解析加载态。 */
    fun switchTheme(id: String) {
        val kind = ThemeHost2Kind.byId(id) ?: run {
            state = state.copy(error = "未知主题：$id")
            return
        }
        prepareSwitch(kind)
        applyKind(kind)
    }

    /** 进入加载态：登记解析中，视觉层展示骨架；不触碰上一主题色值。 */
    fun prepareSwitch(kind: ThemeHost2Kind) {
        resolving = true
        state = state.copy(error = null)
    }

    private fun applyKind(kind: ThemeHost2Kind) {
        try {
            val bg = resolver.resolve(kind.bgRes)
            val fg = resolver.resolve(kind.fgRes)
            val accent = resolver.resolve(kind.accentRes)
            resolving = false
            state = ThemeHost2State(
                id = kind.id,
                bgArgb = bg,
                fgArgb = fg,
                accentArgb = accent,
                name = kind.displayName
            )
            onRepaint()
        } catch (t: Throwable) {
            resolving = false
            state = state.copy(error = "主题色解析失败：${t.message ?: "未知原因"}")
        }
    }
}
