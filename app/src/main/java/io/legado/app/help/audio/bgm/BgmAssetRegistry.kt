package io.legado.app.help.audio.bgm

/**
 * D26 推演 BGM 资产注册表（批 1 · 占位期）。
 *
 * 五段条目对照 docs/落文-规格切片/切片-22-推演BGM.md:39 至 :43；
 * 阶段用途对照 docs/落文-规格切片/切片-22-推演BGM.md:17 至 :21。
 * 本批五段全部为占位条目：不下载、不伪造音频文件，入库文件名与来源表条目号均留 null
 * （docs/路线-D26-推演BGM.md:165 至 docs/路线-D26-推演BGM.md:175）。
 */
object BgmAssetRegistry {

    /** 五段占位条目全表；只追加既有键，不改名（docs/路线-D26-推演BGM.md:172）。 */
    val ALL: List<BgmAssetEntry> = listOf(
        BgmAssetEntry(
            assetKey = BgmAssetKeys.DRUM_BASS,
            usagePhases = listOf(BgmPhase.DEPLOY, BgmPhase.MARCH),
            intendedInstrument = "太鼓 · 古筝单音",
            sourcePlan = "自编 MIDI → 太鼓音色采样合成",
            licenseType = "待登记（目标：自编 MIDI + 公版/CC0 采样合成；不用完整古人录音）",
            targetDurationLabel = "开场 15s（部署）；随回合持续（行军）",
            fileName = null,
            sourceTableEntry = null,
            status = BgmAssetStatus.PLACEHOLDER,
            countedInLicenseLedger = false,
        ),
        BgmAssetEntry(
            assetKey = BgmAssetKeys.PIPA_SCRATCH,
            usagePhases = listOf(BgmPhase.CLASH),
            intendedInstrument = "大鼓 · 镲 · 琵琶扫弦",
            sourcePlan = "自编 MIDI → 琵琶采样合成",
            licenseType = "待登记（目标：自编 MIDI + 公版/CC0 采样合成；不用完整古人录音）",
            targetDurationLabel = "交战场面 3-5s",
            fileName = null,
            sourceTableEntry = null,
            status = BgmAssetStatus.PLACEHOLDER,
            countedInLicenseLedger = false,
        ),
        BgmAssetEntry(
            assetKey = BgmAssetKeys.XIAO_ECHO,
            usagePhases = listOf(BgmPhase.POST_WIN, BgmPhase.FINALE),
            intendedInstrument = "箫（胜方悠远箫音；剧场收尾长箫）",
            sourcePlan = "自编 MIDI → 箫采样合成",
            licenseType = "待登记（目标：自编 MIDI + 公版/CC0 采样合成；不用完整古人录音）",
            targetDurationLabel = "收尾 8s（胜方分句）；收束 6s（剧场收尾）",
            fileName = null,
            sourceTableEntry = null,
            status = BgmAssetStatus.PLACEHOLDER,
            countedInLicenseLedger = false,
        ),
        BgmAssetEntry(
            assetKey = BgmAssetKeys.ERHU_SHORT_BOW,
            usagePhases = listOf(BgmPhase.MARCH),
            intendedInstrument = "琵琶轮指 · 二胡急促短弓",
            sourcePlan = "自编 MIDI → 二胡采样合成",
            licenseType = "待登记（目标：自编 MIDI + 公版/CC0 采样合成；不用完整古人录音）",
            targetDurationLabel = "随回合持续（行军）",
            fileName = null,
            sourceTableEntry = null,
            status = BgmAssetStatus.PLACEHOLDER,
            countedInLicenseLedger = false,
        ),
        BgmAssetEntry(
            assetKey = BgmAssetKeys.CELLO_PIZZICATO,
            usagePhases = listOf(BgmPhase.POST_LOSE),
            intendedInstrument = "大提琴拨弦（败方分句）",
            sourcePlan = "自编 MIDI → 弦乐采样合成",
            licenseType = "待登记（目标：自编 MIDI + 公版/CC0 采样合成；不用完整古人录音）",
            targetDurationLabel = "收尾 8s（败方分句）",
            fileName = null,
            sourceTableEntry = null,
            status = BgmAssetStatus.PLACEHOLDER,
            countedInLicenseLedger = false,
        ),
    )

    /** 按键位查条目；未知键返回 null，由调用方走静默 no-op 降级。 */
    fun entryFor(assetKey: String): BgmAssetEntry? =
        ALL.firstOrNull { it.assetKey == assetKey }

    /**
     * 五段台账总时长 / 来源校验（判据 22-7④：合计 <60s，逐段来源可溯）。
     * 超线 / 待核 / 零时长 / 缺出处逐条进 [BgmAssetLedger.Validation.problems] 可诊断；
     * 台账数据与逐段记录见 [BgmAssetLedger]，播放链路不重复求和。
     */
    fun ledgerValidation(): BgmAssetLedger.Validation = BgmAssetLedger.validate()

    /** 五段台账时长合计（秒，待核段不计入，不按 0 放行）。 */
    fun totalLedgerSeconds(): Double = BgmAssetLedger.totalDurationSeconds()

    /**
     * 素材在 assets 下的相对路径解析（键位 `bgm.<suffix>` → `bgm/<suffix>.ogg`）。
     * BGM 为长循环轨，用 Ogg Vorbis 控体积；音效短轨才走 WAV。键位非法返回 null。
     */
    fun assetPath(assetKey: String): String? {
        val dot = assetKey.indexOf('.')
        if (dot <= 0 || dot == assetKey.length - 1) return null
        val prefix = assetKey.substring(0, dot)
        val suffix = assetKey.substring(dot + 1)
        if (prefix != "bgm") return null
        return "$prefix/$suffix.ogg"
    }
}
