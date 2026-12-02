package io.legado.app.ui.video

/**
 * 字幕多语言轨选择的纯状态集合（只做「候选轨表 × 主副轨指定 → 已选主副轨 / 仅主轨 / 非法拒绝」的
 * 选择裁决，不接播放器实例、不碰 MediaPlayer / ExoPlayer 类型）。
 *
 * 〔为什么需要本文件〕接线层把播放器上报的可用字幕轨与用户选中的主轨 / 副轨翻译成 [SubtitleTrackEvent]，
 * 「轨表合法性 × 主副轨关系 × 语种归一」的裁决全部收口在 [SubtitleTrackSelector]；本文件只登记轨模型、
 * 选择快照、状态语义、拒绝原因码、事件与集中阈值，播放 / 字幕上屏层不得自行改状态。纯 Kotlin，无平台依赖。
 *
 * 〔边界〕本文件不持有播放器、不读时钟、不做 IO；语种代码只做大小写与连字符归一，不查语言注册表；
 * 一条轨是否含听障（SDH/CC）标记只作登记，不参与主副轨裁决。
 *
 * 〔职责边界〕单轨正文解析归 [SubtitleCueParser]，段表偏移对齐归 [SubtitleSynchronizer]，折行排版归
 * [SubtitleWrapper]，字号 / 衬托 / 颜色档归 [SubtitleStyleMachine]；本件只管「多语言字幕轨的主轨 / 副轨
 * 选择与互斥校验」，互不重叠。
 */

/**
 * 字幕轨选择集中阈值表；规格切片 01–27、落文-原文 03–09 与功能 / 视觉规格均无字幕轨选择条文，下列数值
 * 为兜底档位（理由写在各项 KDoc），B 段可用真实片源样本复核后回改本表；调参只改本常量一处。
 */
object SubtitleTrackPolicy {

    /**
     * 一次可选候选轨表允许登记的最大轨数；超出整体拒绝为轨数超上限，不进入主副轨裁决。
     *
     * 兜底取值理由：规格无字幕轨条数档位；一部影片的内嵌 + 外挂字幕轨通常为个位数（常见 1–4 条），
     * 兜底取 8 条覆盖多语言配音 / 双语外挂拼贴场景，超出视为轨表拼贴异常或注入错误；B 段按真实片源复核。
     */
    const val MAX_TRACKS: Int = 8

    /**
     * 单条轨语种代码归一后允许保留的最大字符数；超出整体拒绝为语种代码超长。
     *
     * 兜底取值理由：规格无语种代码长度档位；BCP-47 标签常见形式为 `zh-CN` / `en-US` / `sr-Latn-RP`
     * （2–8 字符），兜底取 16 字符留出地区 / 脚本子标签余量，超出视为损坏语种键；B 段按真机轨表复核。
     */
    const val MAX_LANG_CODE_LENGTH: Int = 16

    /**
     * 兜底说明登记位：规格无字幕轨选择条文，以上两项为派单规则下的兜底档位，非产品规格原值。
     */
    @Suppress("unused")
    const val POLICY_FALLBACK_NOTE: String =
        "兜底档位：规格无字幕轨条数与语种代码长度条文，B 段按真实片源复核"
}

/**
 * 一条可用字幕轨：轨 id、语种代码、是否含听障标记。
 *
 * @param id 轨唯一标识；由接线层取自播放器轨索引 / 外挂文件名，表内不得重复
 * @param languageCode 语种代码（归一前原文，如 `zh-CN` / `ZH_cn`）；归一与校验归选择器
 * @param hearingImpaired 是否为听障轨（SDH / CC 等含角色说明与环境音的轨）；只登记不参与裁决
 */
data class SubtitleTrack(
    val id: String,
    val languageCode: String,
    val hearingImpaired: Boolean,
)

/**
 * 一组已通过校验的主副轨选择快照；拒绝态回退保留拒绝前快照，首屏无既有选择时为 null。
 *
 * @param primary 生效主轨；选择快照中必填
 * @param secondary 生效副轨；无副轨时为 null（仅主轨）
 */
data class SubtitleTrackSelection(
    val primary: SubtitleTrack,
    val secondary: SubtitleTrack?,
)

/**
 * 字幕轨选择裁决的封闭状态集合；三个分支覆盖「主副轨齐全 / 仅主轨 / 非法拒绝」。
 *
 * 〔共同口径〕状态内轨对象均为通过校验的合法轨；拒绝态显式携带原因码与拒绝前快照，不用 null /
 * 默认值静默兜底；结果顺序只依赖候选轨表给定顺序，不依赖 hash 序。
 */
sealed class SubtitleTrackState {

    /**
     * 已选中：主轨与副轨均通过校验，两轨语种归一后不同、且不是同一条轨。
     *
     * @param primary 生效主轨
     * @param secondary 生效副轨；本态必填（无副轨走 [PrimaryOnly]）
     */
    data class Selected(
        val primary: SubtitleTrack,
        val secondary: SubtitleTrack,
    ) : SubtitleTrackState()

    /**
     * 仅主轨：只选了主轨、无副轨；`primary` 为生效主轨。
     */
    data class PrimaryOnly(
        val primary: SubtitleTrack,
    ) : SubtitleTrackState()

    /**
     * 非法拒绝：轨表为空 / 超上限 / 轨 id 重复 / 语种代码空或超长 / 主副轨同轨 / 副轨与主轨同语种等；
     * `reason` 为拒绝原因码，`previous` 为拒绝前生效快照（首屏无既有选择时为 null）。
     */
    data class Rejected(
        val reason: TrackRejectReason,
        val previous: SubtitleTrackSelection?,
    ) : SubtitleTrackState()
}

/**
 * 拒绝 / 非法输入原因码封闭集合；边界用显式分支带可读细节，不用 null 兜底。
 */
sealed class TrackRejectReason {

    /** 候选轨表为空：一条可用轨都没有；无主副轨可选。 */
    data class EmptyRoster(val detail: String) : TrackRejectReason()

    /** 候选轨表条数超过 [SubtitleTrackPolicy.MAX_TRACKS]；`actual` 为实测条数，`limit` 为上限。 */
    data class TooManyTracks(val actual: Int, val limit: Int) : TrackRejectReason()

    /** 候选轨表内轨 id 重复；`trackId` 为第二次出现的重复 id，`detail` 说明首现位置。 */
    data class DuplicateTrackId(val trackId: String, val detail: String) : TrackRejectReason()

    /** 轨 id 为空白；`index` 为该轨在候选表中的 0 基位置。 */
    data class BlankTrackId(val index: Int) : TrackRejectReason()

    /** 语种代码为空白；`trackId` 为对应轨 id，`index` 为表内 0 基位置。 */
    data class EmptyLanguageCode(val trackId: String, val index: Int) : TrackRejectReason()

    /** 语种代码归一后长度超过 [SubtitleTrackPolicy.MAX_LANG_CODE_LENGTH]；`trackId` 为对应轨 id。 */
    data class OversizedLanguageCode(
        val trackId: String,
        val actualLength: Int,
        val limit: Int,
    ) : TrackRejectReason()

    /** 指定主轨 id 在候选表内找不到；`requested` 为被查主轨 id。 */
    data class PrimaryNotFound(val requested: String) : TrackRejectReason()

    /** 指定副轨 id 在候选表内找不到；`requested` 为被查副轨 id。 */
    data class SecondaryNotFound(val requested: String) : TrackRejectReason()

    /** 同一条轨被同时指定为主轨与副轨；`sharedId` 为该轨 id。 */
    data class SameTrackAsPrimaryAndSecondary(val sharedId: String) : TrackRejectReason()

    /** 副轨归一后语种与主轨相同；`primaryLang` / `secondaryLang` 为归一后的语种代码。 */
    data class SecondarySameLanguage(
        val primaryLang: String,
        val secondaryLang: String,
    ) : TrackRejectReason()
}

/**
 * 副轨切换回报：裁决后的新状态 + 切换前生效的上一副轨；切换禁止静默丢轨，上一副轨必须显式带出。
 *
 * @param state 切换裁决结果（[SubtitleTrackState.Selected] / [PrimaryOnly] / [Rejected]）
 * @param previousSecondary 切换前生效的副轨；切换前仅主轨或首屏无选择时为 null
 */
data class TrackSwitchReport(
    val state: SubtitleTrackState,
    val previousSecondary: SubtitleTrack?,
)

/**
 * 状态迁移事件封闭集合；接线层只能把播放器轨回调 / 用户选择翻译成这里的对象，裁决规则全部归
 * [SubtitleTrackSelector]。
 */
sealed class SubtitleTrackEvent {

    /**
     * 初次选择：在 `roster` 候选轨表内选定 `primaryId` 主轨，`secondaryId` 为副轨（null 表示仅主轨）。
     */
    data class Select(
        val roster: List<SubtitleTrack>,
        val primaryId: String,
        val secondaryId: String?,
    ) : SubtitleTrackEvent()

    /** 仅改选主轨：`roster` 为最新候选轨表，`primaryId` 为新主轨；既有副轨随主轨重校。 */
    data class SelectPrimary(
        val roster: List<SubtitleTrack>,
        val primaryId: String,
    ) : SubtitleTrackEvent()

    /** 切换副轨：`roster` 为最新候选轨表，`secondaryId` 为新副轨；裁决回报上一副轨。 */
    data class SelectSecondary(
        val roster: List<SubtitleTrack>,
        val secondaryId: String,
    ) : SubtitleTrackEvent()

    /** 清除副轨：保留当前主轨，回到仅主轨态；`roster` 用于复核主轨仍在表内。 */
    data class ClearSecondary(
        val roster: List<SubtitleTrack>,
    ) : SubtitleTrackEvent()
}
