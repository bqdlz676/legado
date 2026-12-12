package io.legado.app.audio

/**
 * D27 全 App 响应音效资产注册表（批 0/1 · 占位期）。
 *
 * 十四行条目对照 docs/落文-规格切片/切片-23-全App音效.md:15 至 :28；
 * 其中 :18 气泡消失、:22 放大镜消失两项明确无声，登记为 [SfxAssetEntry.silent]，
 * 不挂播放资产。本批全部为占位条目：不下载、不伪造音频文件，入库文件名与来源表
 * 条目号均留 null（docs/路线-D27-全App音效.md:153 至 :159）。
 *
 * 项数口径留痕：切片-23:76 与契约索引 :222 散文称「13 项」，触发点表实为 14 行
 * （含 2 项无声）；写码以表内 14 行 + 12 个可播键为准，项数差异待裁决层确认
 * （docs/路线-D27-全App音效.md:82；docs/锚点/D27-音效.md:50）。
 *
 * 资产落档（patch2xx-音效可听）：12 个可播条目的 [SfxAssetEntry.fileName] 已回填
 * `ink_*.ogg`，对应文件随包落在 `app/src/main/res/raw/`（合成脚本见
 * `patch2xx-音效可听/repro/gen_sfx.py`，12 段合计 45.4 KiB）。两项静音条目
 * fileName 仍为 null —— 它们按规格**本就没有音频**，不是缺资产。
 * 状态位仍为 [SfxAssetStatus.PLACEHOLDER]：合成音是「能出声、时长对齐」的占位素材，
 * 不是 CC0 成品，不计入授权台账；成品素材入库时同名覆盖 `ink_*.ogg` 即可，代码零改动。
 */
object SfxAssetRegistry {

    /** 十四行占位条目全表，顺序与切片-23:15 至 :28 表序一致；只追加既有键，不改名。 */
    val ALL: List<SfxAssetEntry> = listOf(
        SfxAssetEntry(
            assetKey = SfxAssetKeys.SFX_TAP_BUTTON,
            triggerPoint = "点按钮/图标",
            soundLabel = "极短促的木鱼单敲（20ms）",
            durationLabel = "20ms",
            silent = false,
            fileName = "ink_tap.ogg",
            sourceTableEntry = null,
            status = SfxAssetStatus.PLACEHOLDER,
            countedInLicenseLedger = false,
        ),
        SfxAssetEntry(
            assetKey = SfxAssetKeys.SFX_PAGE_TURN,
            triggerPoint = "翻页",
            soundLabel = "宣纸轻擦声，分两层——掀角时纸面摩擦（80ms）+ 纸落下时轻微闷响（40ms）",
            durationLabel = "80ms + 40ms",
            silent = false,
            fileName = "ink_page_turn.ogg",
            sourceTableEntry = null,
            status = SfxAssetStatus.PLACEHOLDER,
            countedInLicenseLedger = false,
        ),
        SfxAssetEntry(
            assetKey = SfxAssetKeys.SFX_BUBBLE_INK,
            triggerPoint = "气泡墨爆",
            soundLabel = "一滴浓墨落入水面的闷响（60ms）+ 金粉飞溅的极细碎响（30ms）",
            durationLabel = "60ms + 30ms",
            silent = false,
            fileName = "ink_bubble.ogg",
            sourceTableEntry = null,
            status = SfxAssetStatus.PLACEHOLDER,
            countedInLicenseLedger = false,
        ),
        SfxAssetEntry(
            assetKey = SfxAssetKeys.SFX_BUBBLE_DISMISS,
            triggerPoint = "气泡消失",
            soundLabel = "无声",
            durationLabel = "0ms",
            silent = true,
            fileName = null,
            sourceTableEntry = null,
            status = SfxAssetStatus.PLACEHOLDER,
            countedInLicenseLedger = false,
        ),
        SfxAssetEntry(
            assetKey = SfxAssetKeys.SFX_SHEET_OPEN,
            triggerPoint = "半屏 Sheet 弹起",
            soundLabel = "竹简展开的轻擦声（100ms）",
            durationLabel = "100ms",
            silent = false,
            fileName = "ink_sheet_open.ogg",
            sourceTableEntry = null,
            status = SfxAssetStatus.PLACEHOLDER,
            countedInLicenseLedger = false,
        ),
        SfxAssetEntry(
            assetKey = SfxAssetKeys.SFX_SHEET_CLOSE,
            triggerPoint = "半屏 Sheet 关闭",
            soundLabel = "同上反向（80ms）",
            durationLabel = "80ms",
            silent = false,
            fileName = "ink_sheet_close.ogg",
            sourceTableEntry = null,
            status = SfxAssetStatus.PLACEHOLDER,
            countedInLicenseLedger = false,
        ),
        SfxAssetEntry(
            assetKey = SfxAssetKeys.SFX_MAGNIFIER,
            triggerPoint = "长按放大镜出现",
            soundLabel = "极轻的玻璃嗡鸣（50ms）",
            durationLabel = "50ms",
            silent = false,
            fileName = "ink_magnifier.ogg",
            sourceTableEntry = null,
            status = SfxAssetStatus.PLACEHOLDER,
            countedInLicenseLedger = false,
        ),
        SfxAssetEntry(
            assetKey = SfxAssetKeys.SFX_MAGNIFIER_DISMISS,
            triggerPoint = "放大镜消失",
            soundLabel = "无声",
            durationLabel = "0ms",
            silent = true,
            fileName = null,
            sourceTableEntry = null,
            status = SfxAssetStatus.PLACEHOLDER,
            countedInLicenseLedger = false,
        ),
        SfxAssetEntry(
            assetKey = SfxAssetKeys.SFX_TAB_SWITCH,
            triggerPoint = "胶囊 Tab 切换",
            soundLabel = "短促的金石相叩声（15ms）",
            durationLabel = "15ms",
            silent = false,
            fileName = "ink_tab.ogg",
            sourceTableEntry = null,
            status = SfxAssetStatus.PLACEHOLDER,
            countedInLicenseLedger = false,
        ),
        SfxAssetEntry(
            assetKey = SfxAssetKeys.SFX_SUCCESS,
            triggerPoint = "成功（保存/导出完成）",
            soundLabel = "一声极短的编钟单音（80ms）",
            durationLabel = "80ms",
            silent = false,
            fileName = "ink_success.ogg",
            sourceTableEntry = null,
            status = SfxAssetStatus.PLACEHOLDER,
            countedInLicenseLedger = false,
        ),
        SfxAssetEntry(
            assetKey = SfxAssetKeys.SFX_ERROR,
            triggerPoint = "失败/错误",
            soundLabel = "极短促的低音木鱼（30ms）",
            durationLabel = "30ms",
            silent = false,
            fileName = "ink_error.ogg",
            sourceTableEntry = null,
            status = SfxAssetStatus.PLACEHOLDER,
            countedInLicenseLedger = false,
        ),
        SfxAssetEntry(
            assetKey = SfxAssetKeys.SFX_DELETE,
            triggerPoint = "删除（右滑碎墨）",
            soundLabel = "墨滴碎开的细碎声（40ms）",
            durationLabel = "40ms",
            silent = false,
            fileName = "ink_delete.ogg",
            sourceTableEntry = null,
            status = SfxAssetStatus.PLACEHOLDER,
            countedInLicenseLedger = false,
        ),
        SfxAssetEntry(
            assetKey = SfxAssetKeys.SFX_BATTLE_CLASH,
            triggerPoint = "推演交战",
            soundLabel = "大鼓重击（120ms）",
            durationLabel = "120ms",
            silent = false,
            fileName = "ink_battle.ogg",
            sourceTableEntry = null,
            status = SfxAssetStatus.PLACEHOLDER,
            countedInLicenseLedger = false,
        ),
        SfxAssetEntry(
            assetKey = SfxAssetKeys.SFX_RIVER_CROSS,
            triggerPoint = "推演渡口闪光",
            soundLabel = "极轻的水波拍岸（50ms）",
            durationLabel = "50ms",
            silent = false,
            fileName = "ink_river.ogg",
            sourceTableEntry = null,
            status = SfxAssetStatus.PLACEHOLDER,
            countedInLicenseLedger = false,
        ),
    )

    /** 按键位查条目；未知键返回 null，由调用面走静默 no-op 降级。 */
    // 键 → 条目预建索引（I1 播放热路径）：play() 每次都要查一次键，
    // 原先 entryFor 走 ALL.firstOrNull 线性扫 14 项，每次播放都要跑一遍谓词；
    // 这里在类初始化时建一次哈希表，调用路径退化为一次哈希查找，行为与顺序完全不变
    // （ALL 仍是唯一真源，索引只是派生缓存，不新增第二份数据）。
    private val byKey: Map<String, SfxAssetEntry> by lazy { ALL.associateBy { it.assetKey } }

    fun entryFor(assetKey: String): SfxAssetEntry? = byKey[assetKey]

    /**
     * 素材在 assets 下的相对路径解析（键位 `sfx.<suffix>` → `sfx/<suffix>.wav`）。
     * 与 D26 `help/audio/bgm/BgmAssetRegistry.assetPath` 同族口径；音效短轨走 WAV。
     * 键位前缀非法 / 缺段返回 null，由调用面走资产缺失降级。
     */
    fun assetPath(assetKey: String): String? {
        val dot = assetKey.indexOf('.')
        if (dot <= 0 || dot == assetKey.length - 1) return null
        val prefix = assetKey.substring(0, dot)
        val suffix = assetKey.substring(dot + 1)
        if (prefix != "sfx") return null
        return "$prefix/$suffix.wav"
    }
}
