package io.legado.app.ui.card

/**
 * 卡片族数据面统一出口（切片-25 验收判据：默认 / 空 / 加载 / 错误四态齐备）。
 *
 * 分层口径：本出口描述「数据到没到、能不能点」，与基座交互观感 [CardState]
 * （默认 / 悬浮 / 点击 / 骨架 / 禁用）正交；渲染层经 [CardContentStateResolver] 把数据态
 * 折算成基座态与可见性标志。十二类卡片共用同一套出口，不在各卡内自造第二套空 / 错判定。
 *
 * - [Ready]：数据齐备，渲染正文，允许交互。
 * - [Empty]：数据位为空（书目 / 条目 / 引文缺源），渲染待核占位文案，不补假数据；不压淡、不阻止读。
 * - [Loading]：数据未到，基座骨架灰块 + 暖金斜光带；不渲染正文，阻止交互。
 * - [Error]：加载失败；[reason] 供宿主日志 / 重试文案取用，整卡不可点，落禁用观感占位。
 */
sealed interface CardContentState {

    /** 默认（就绪）：有数据可渲染。 */
    data object Ready : CardContentState

    /** 空：无数据槽位，走空态 / 待核文案出口。 */
    data object Empty : CardContentState

    /** 加载中：骨架占位，正文不闪现。 */
    data object Loading : CardContentState

    /** 错误：加载失败，带原因串；reason 为空串时仍按错误出口处理。 */
    data class Error(val reason: String) : CardContentState
}

/**
 * 数据态 → 基座态 / 可见性折算器；纯 JVM 无 Compose 依赖，单测可直接驱动。
 *
 * 折算规则与 [EmptyStateCard] 既有六态口径对齐：Loading 不压淡但阻止事件；Error 落禁用观感；
 * Empty 不压淡、允许读，仅不补假数据。色值 / 圆角 / 间距一律不经过本件，仍只取 [CardTokens]。
 */
object CardContentStateResolver {

    /** 数据态对应的基座交互态；渲染层把结果透传给 [CardBase]。 */
    fun toCardState(state: CardContentState): CardState = when (state) {
        CardContentState.Ready -> CardState.Default
        CardContentState.Empty -> CardState.Default
        CardContentState.Loading -> CardState.Loading
        is CardContentState.Error -> CardState.Disabled
    }

    /** 是否渲染正文内容；仅 Loading 骨架态不渲染，避免未到数据时文字闪现。 */
    fun showContent(state: CardContentState): Boolean = state !is CardContentState.Loading

    /** 是否允许交互；仅 Ready 允许点击 / 长按 / 跳转。 */
    fun interactive(state: CardContentState): Boolean = state is CardContentState.Ready

    /** 是否持有可展示数据；Ready 为 true，其余三态为 false。 */
    fun hasData(state: CardContentState): Boolean = state is CardContentState.Ready
}
