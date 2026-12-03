package io.legado.app.ui.video

/**
 * 字幕样式预设的纯状态集合（不接播放器实例、不碰字幕解析器与 MediaPlayer / ExoPlayer 类型）。
 *
 * 〔为什么需要本文件〕接线层把用户对字号 / 底色档 / 竖直位置 / 单屏行数上限 / 描边开关的调整
 * 与预设的保存、删除、选中翻译成 [SubtitlePresetEvent]，「原始参数 → 校验 / 夹取取整 / 拒绝」
 * 与「预设集合按插入序留存」的裁决全部收口在 [SubtitlePresetMachine]；本文件只登记样式模型、
 * 预设条目、状态语义、拒绝原因码、事件集合与集中阈值，视觉 / 播放控制层不得自行改状态。
 * 纯 Kotlin，无平台依赖。
 *
 * 〔边界〕本文件不持有播放器、不读时钟、不做 IO、不落盘；预设集合仅存于内存快照，持久化归接线层。
 * 数值阈值集中在 [SubtitlePresetPolicy]，不在类型里散落魔法数。
 *
 * 〔职责边界〕字幕轨选择归 [SubtitleTrackSelector]，时序对齐归 [SubtitleSynchronizer]，
 * 单行折行归 [SubtitleWrapper]，字号 / 衬托 / 颜色档位与对比比闸归 WB63 [SubtitleStyleMachine]；
 * 本件只管「预设样式参数校验 + 命名预设集合的保存 / 删除 / 选中」，不管轨选择、不管时间轴同步。
 */

/**
 * 字幕样式预设集中阈值表；规格切片 01–27 与 `docs/落文-设计规格.md` 均无字幕字号 / 位置 / 行数 /
 * 预设名条文，下列数值为兜底档位（理由见各项 KDoc），B 段可用真机字幕样本复核后只改本表一处。
 */
object SubtitlePresetPolicy {

    /**
     * 字号下限（sp，含）：低于本值判字号越界拒绝。
     *
     * 兜底取值理由：规格无字幕字号条文；阅读正文 18sp 锚 `docs/落文-规格切片/切片-09-阅读页竖排.md:7`，
     * 注音小字 10sp 锚 `docs/落文-规格切片/切片-14-字体系统.md:7`；字幕下限取 12sp，略高于注音小字、
     * 保证上屏可读，B 段按真机样本复核。
     */
    const val FONT_SP_MIN: Int = 12

    /**
     * 字号上限（sp，含）：高于本值判字号越界拒绝。
     *
     * 兜底取值理由：规格无字幕字号条文；32sp 为大字号可读上界，再大易挤占画面与多行空间；
     * B 段按真机字幕样本复核。
     */
    const val FONT_SP_MAX: Int = 32

    /**
     * 竖直位置百分比下限（含，0 = 贴画面底边）；低于本值判位置越界拒绝。
     *
     * 兜底取值理由：规格无字幕竖直位置条文；百分比口径为距画面底边的高度占比，0–100 覆盖整条纵向
     * 安全区，下界 0 为贴底档，B 段按真机面板复核。
     */
    const val POSITION_PERCENT_MIN: Int = 0

    /**
     * 竖直位置百分比上限（含，100 = 贴画面顶边）；高于本值判位置越界拒绝。
     *
     * 兜底取值理由：同 [POSITION_PERCENT_MIN]，0–100 为纵向整幅占比的封闭区间，越界即输入非法。
     */
    const val POSITION_PERCENT_MAX: Int = 100

    /**
     * 单屏行数上限下限（含，最少保留 1 行）；低于本值判行数越界拒绝。
     *
     * 兜底取值理由：规格无字幕行数条文；折行层上屏排两行见 [SubtitleWrapState]，解析保真上限 4 行
     * 见 [SubtitleCueState]；预设行数下限取 1，避免空字幕档，B 段复核。
     */
    const val MAX_LINES_MIN: Int = 1

    /**
     * 单屏行数上限上限（含）；高于本值判行数越界拒绝。
     *
     * 兜底取值理由：同 [MAX_LINES_MIN]；5 行留于解析保真 4 行之上的少量余量，再多会压盖整幅画面，
     * B 段按真机样本复核。
     */
    const val MAX_LINES_MAX: Int = 5

    /**
     * 预设名最短长度（UTF-16 代码单元，含）：空白 / 空串判预设名空拒绝。
     *
     * 兜底取值理由：规格无预设名长度条文；面板短标签至少 1 个非空白字符方可标识一条预设。
     */
    const val NAME_MIN_LENGTH: Int = 1

    /**
     * 预设名最长长度（UTF-16 代码单元，含）：超长判预设名超长拒绝。
     *
     * 兜底取值理由：规格无预设名长度条文；12 个代码单元适配设置行 / 预设下拉短标签，避免名称挤压样式
     * 参数区，B 段按真机面板复核。
     */
    const val NAME_MAX_LENGTH: Int = 12

    /**
     * 兜底说明登记位：规格无字幕预设条文，上述阈值为派单规则下的兜底值，非产品规格原值；
     * 调参只改本对象一处。
     */
    @Suppress("unused")
    const val POLICY_FALLBACK_NOTE: String =
        "兜底档位：规格无字幕字号/位置/行数/预设名条文；字号区间 12–32sp、位置 0–100%、行数 1–5、名 1–12"
}

/**
 * 字幕底色档封闭枚举；`tokenName` 为底色档键名，与外挂字幕样式表的档名逐字对应。
 *
 * 本枚举只登记键名，不落 ARGB 色值：真正取色由接线层按档位去令牌层 / 调色板取，状态机内禁自造色值。
 * 与 WB63 [SubtitleBackdropTier]（衬托方式 × 对比比闸）分域：本件是预设内的底色档键名登记，
 * 不复用其常量，亦不反向依赖对比比口径。
 */
enum class PresetBackdropKey(val tokenName: String) {

    /** 无底色：文字直接压在视频画面上。 */
    NONE("none"),

    /** 半透明压暗底：垫底半透明暗色块，压住画面杂讯。 */
    DIM("dim"),

    /** 不透明底块：垫底纯色块，对比最强。 */
    BOX("box");

    companion object {

        /** 档表副本；顺序稳定，供测试对账与接线层遍历。 */
        val ordered: List<PresetBackdropKey> = entries.toList()

        /** 按档名查表；忽略大小写；表内未命中返回 null（交机器判非法底色档拒绝）。 */
        fun byName(name: String?): PresetBackdropKey? =
            entries.firstOrNull { it.tokenName.equals(name, ignoreCase = true) }
    }
}

/**
 * 一条已通过校验的字幕预设样式：字号 sp + 底色档 + 竖直位置百分比 + 单屏行数上限 + 描边开关。
 *
 * @param fontSp 字号（sp，落在 [SubtitlePresetPolicy.FONT_SP_MIN]…[SubtitlePresetPolicy.FONT_SP_MAX]）
 * @param backdrop 底色档键（见 [PresetBackdropKey]）
 * @param positionPercent 竖直位置百分比（距底边，0–100）
 * @param maxLines 单屏行数上限（1–5）
 * @param outline 是否描边（true = 文字外缘描边）
 */
data class PresetStyle(
    val fontSp: Int,
    val backdrop: PresetBackdropKey,
    val positionPercent: Int,
    val maxLines: Int,
    val outline: Boolean,
)

/**
 * 一条命名预设：`name` 为预设名（去空白后非空、长度在阈值内、集合内不重名），`style` 为保存时的样式快照。
 *
 * @param name 预设名，集合内唯一，区分大小写
 * @param style 保存时刻的样式快照，后续调整不回写本条
 */
data class NamedPreset(
    val name: String,
    val style: PresetStyle,
)

/**
 * 待校验的原始样式输入；浮点字号 / 位置与档名串由机器校验、夹取取整或拒绝，不直接落状态。
 *
 * @param fontSp 原始字号（sp，可为小数；越硬边界拒绝，边界内四舍五入取整）
 * @param backdropName 原始底色档键名（查表失败判非法档拒绝）
 * @param positionPercent 原始竖直位置百分比（可为小数；越硬边界拒绝，边界内四舍五入取整）
 * @param maxLines 原始单屏行数上限（整数；越界判行数拒绝）
 * @param outline 是否描边
 */
data class RawPresetStyle(
    val fontSp: Double,
    val backdropName: String?,
    val positionPercent: Double,
    val maxLines: Int,
    val outline: Boolean,
)

/**
 * 校验裁决结果：[Valid] 为校验通过并夹取取整后的样式；[Invalid] 为非法输入并携带原因码，不产生可落地样式。
 */
sealed class PresetResolve {

    /** 校验通过；[style] 为边界内四舍五入取整、再按硬边界安全夹取后的最终样式。 */
    data class Valid(val style: PresetStyle) : PresetResolve()

    /** 校验未过；[reason] 为拒绝原因码，边界输入不静默降级。 */
    data class Invalid(val reason: PresetRejectReason) : PresetResolve()
}

/**
 * 字幕预设裁决的封闭状态集合；分支覆盖派单要求的「空白 / 已应用 / 已保存预设 / 拒绝」。
 *
 * 〔共同口径〕每个可达状态都携带当前预设集合（按插入序稳定留存）；拒绝态保留拒绝前状态，
 * 不静默清空既有预设与既有样式；边界一律走显式分支，不用 null / 默认值兜底。
 */
sealed class SubtitlePresetState {

    /** 当前预设集合（按插入序，非 hash 序）；各状态快照各自持有一份不可变副本。 */
    abstract val presets: List<NamedPreset>

    /**
     * 空白态：尚无已应用样式；`presets` 为已保存预设集合（可为空）。
     */
    data class Empty(
        override val presets: List<NamedPreset>,
    ) : SubtitlePresetState()

    /**
     * 已应用：样式通过校验后生效；`selectedName` 为 null 表示本次为手动调整、未对应某条已存预设。
     */
    data class Applied(
        val style: PresetStyle,
        val selectedName: String?,
        override val presets: List<NamedPreset>,
    ) : SubtitlePresetState()

    /**
     * 已保存预设：当前生效样式来自某条命名预设；`presetName` 为该预设名，`style` 为其样式快照。
     */
    data class SavedApplied(
        val presetName: String,
        val style: PresetStyle,
        override val presets: List<NamedPreset>,
    ) : SubtitlePresetState()

    /**
     * 拒绝态：事件被拒绝；`reason` 为原因码，`previous` 为拒绝前状态（首屏无既有状态时为 null）。
     * 预设集合沿用拒绝前状态快照，拒绝不清空既有预设。
     */
    data class Rejected(
        val reason: PresetRejectReason,
        val previous: SubtitlePresetState?,
    ) : SubtitlePresetState() {
        override val presets: List<NamedPreset>
            get() = previous?.presets.orEmpty()
    }
}

/**
 * 拒绝 / 非法输入原因码封闭集合；边界用显式分支带可读细节，不用 null 兜底。
 */
sealed class PresetRejectReason {

    /** 字号越出硬边界（非有限值，或小于 [SubtitlePresetPolicy.FONT_SP_MIN] / 大于 [SubtitlePresetPolicy.FONT_SP_MAX]）；`attempted` 为被拒字号，`detail` 说明方向。 */
    data class FontOutOfBounds(val attempted: Double, val detail: String) : PresetRejectReason()

    /** 竖直位置越出硬边界（非有限值，或小于 [SubtitlePresetPolicy.POSITION_PERCENT_MIN] / 大于 [SubtitlePresetPolicy.POSITION_PERCENT_MAX]）；`attempted` 为被拒百分比，`detail` 说明方向。 */
    data class PositionOutOfBounds(val attempted: Double, val detail: String) : PresetRejectReason()

    /** 单屏行数上限越出硬边界（小于 [SubtitlePresetPolicy.MAX_LINES_MIN] / 大于 [SubtitlePresetPolicy.MAX_LINES_MAX]）；`attempted` 为被拒行数，`detail` 说明方向。 */
    data class LinesOutOfBounds(val attempted: Int, val detail: String) : PresetRejectReason()

    /** 底色档键名不在封闭档表内；`requested` 为被拒档名。 */
    data class UnknownBackdrop(val requested: String) : PresetRejectReason()

    /** 预设名为空（null / 空串 / 纯空白）。 */
    data object PresetNameBlank : PresetRejectReason()

    /** 预设名超长（超过 [SubtitlePresetPolicy.NAME_MAX_LENGTH] 个代码单元）；`attempted` 为被拒名称，`detail` 说明长度。 */
    data class PresetNameTooLong(val attempted: String, val detail: String) : PresetRejectReason()

    /** 预设重名：集合内已存在同名条目；`name` 为冲突名。 */
    data class DuplicateName(val name: String) : PresetRejectReason()

    /** 预设不存在：按名删除 / 选中的条目不在集合内；`name` 为被查名。 */
    data class PresetNotFound(val name: String) : PresetRejectReason()

    /** 无生效样式即请求保存：当前态尚未应用任何样式，无可快照内容；`detail` 说明当前态。 */
    data class NoActiveStyle(val detail: String) : PresetRejectReason()
}

/**
 * 状态迁移事件封闭集合；接线层只能把控件回调 / 注入值翻译成这里的对象，迁移规则全部归
 * [SubtitlePresetMachine]。
 */
sealed class SubtitlePresetEvent {

    /** 手动调整并应用样式：对 [RawPresetStyle] 做校验 / 夹取取整 / 拒绝。 */
    data class AdjustApply(val raw: RawPresetStyle) : SubtitlePresetEvent()

    /** 以当前生效样式保存命名预设；`name` 为预设名（空 / 超长 / 重名拒绝）。 */
    data class SaveAs(val name: String?) : SubtitlePresetEvent()

    /** 按名删除预设；条目不存在拒绝（重复删除同一不存在条目结果一致，幂等）。 */
    data class Delete(val name: String?) : SubtitlePresetEvent()

    /** 按名选中已存预设并套用其样式；条目不存在拒绝。 */
    data class Select(val name: String?) : SubtitlePresetEvent()
}
