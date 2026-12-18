package io.legado.app.ui.map.crossing.engine

import io.legado.app.audio.SfxAssetKeys

/**
 * 推演反馈语义 → 既有可播音效键 纯映射（纯 JVM，不引 Android / Compose 类型）。
 *
 * 背景：GAP 审计「单10 推演音效键位」受阻——`SfxAssetKeys` 只有 12 个可播键与 2 个静音键，
 * 硬断言「无资产不能进 PLAYABLE」。本单不新增键、不新增资产、不接 UI，只把推演侧已有反馈
 * 语义归并到既有 12 键，作为后续接线（事件 → 播放）的单源映射；键名一律取自基线
 * [SfxAssetKeys.PLAYABLE]，贴不上的语义返回 null（静音），绝不发明新键。
 *
 * 推演新语义口径（设伏 / 攻城 / 溃散 / 撤退 / 部署）：优先并入既有近义 Cue 档，缺资产的
 * 专用键列入待登记组，映射层不为此扩 PLAYABLE / SILENT / ALL，也不改 12/2/14 计数断言；
 * 进可播表必须同批落随包 wav、同批登记注册表、同批校准计数与 landed 资产数（回源结论 2）。
 *
 * 适用条件：消费方只读本映射结果，按场景自行决定是否触发播放；映射层不做防抖、不查音量、
 * 不触达音效池。
 */
object SfxCueMap {

    /**
     * 推演反馈语义（本文件私有枚举，不进公共模型层）。
     * 口径与引擎已有事实对齐：行军推进 / 接敌交战 / 单军大损 / 士气降档 / 据点易主 / 终局胜 /
     * 终局负，外加设伏 / 攻城 / 溃散 / 撤退 / 部署五档推演新语义。
     */
    enum class Cue {
        /** 行军推进（含渡河机动）。 */
        MARCH,

        /** 接敌交战。 */
        ENGAGE,

        /** 单军遭受重大损失。 */
        HEAVY_LOSS,

        /** 士气降一档（动摇 / 溃散倾向）。 */
        MORALE_DROP,

        /** 据点归属易主。 */
        STRIFE_CHANGE,

        /** 终局获胜。 */
        VICTORY,

        /** 终局战败。 */
        DEFEAT,

        /** 设伏：预设阵地待敌踏入后爆发接敌。 */
        AMBUSH,

        /** 攻城：攻坚坚城的高强度交战。 */
        ASSAULT,

        /** 溃散：单军士气崩盘至崩溃出局（区别于一般兵力损失）。 */
        ROUT,

        /** 撤退：主动有序脱离接触，非战败出局。 */
        RETREAT,

        /** 部署：布阵 / 排兵调度，回合初组织动作，未接战。 */
        DEPLOY,
    }

    /**
     * 语义 → 既有键；值为 null 表示该语义刻意静音。
     * 映射取舍：
     * - [Cue.ENGAGE] → [SfxAssetKeys.SFX_BATTLE_CLASH]：推演交战大鼓重击（切片-23:27），口径最贴。
     * - [Cue.MARCH] → [SfxAssetKeys.SFX_RIVER_CROSS]：12 键内仅有的另一支推演专用音（渡口水波拍岸，
     *   切片-23:28）；平地行军与渡河机动在映射层共用此键，是否播由调用侧按具体事件触发。
     * - [Cue.HEAVY_LOSS] → [SfxAssetKeys.SFX_BUBBLE_INK]：墨爆闷响 + 金粉飞溅，与损兵爆墨视觉同步。
     * - [Cue.MORALE_DROP] → null：士气降档是渐变弱反馈，12 键中无低烈度氛围键；复用木鱼 / 金石音
     *   会与界面点击混淆，故留空静音，待专用氛围键入库后再追加（本映射不为此新增键）。
     * - [Cue.STRIFE_CHANGE] → [SfxAssetKeys.SFX_TAB_SWITCH]：金石相叩短音，语义即「归属切档」；
     *   不叠 Sheet 弹起音，那是 UI 层级展开声。
     * - [Cue.VICTORY] → [SfxAssetKeys.SFX_SUCCESS]：编钟单音（切片-23:24 成功口径）。
     * - [Cue.DEFEAT] → [SfxAssetKeys.SFX_ERROR]：低音木鱼（切片-23:25 失败口径），不刺耳。
     * - [Cue.AMBUSH] → [SfxAssetKeys.SFX_BATTLE_CLASH]：设伏触发即接敌，伏击爆发与交战同属
     *   接敌重击，大鼓口径复用；不另立伏击专用键（12 键内无第二支重鼓）。
     * - [Cue.ASSAULT] → [SfxAssetKeys.SFX_BATTLE_CLASH]：攻城是攻坚交战，12 键内唯一重鼓重击
     *   复用；无攻城专用槌击 / 撞城声，缺资产前不发明新键。
     * - [Cue.ROUT] → [SfxAssetKeys.SFX_BUBBLE_INK]：溃散并入重大损失档，爆墨闷响与崩兵视觉同步；
     *   士气崩盘的低烈度氛围音仍留待专用氛围键，本档不为此挂木鱼 / 金石。
     * - [Cue.RETREAT] → [SfxAssetKeys.SFX_RIVER_CROSS]：撤退为有序脱离接触，属机动而非交战 / 败北；
     *   与行军共用水波机动键，是否播由调用侧按具体事件触发。
     * - [Cue.DEPLOY] → null：部署属调度组织反馈，既非交战、损兵也非胜负；12 键内无低烈度布阵
     *   氛围键，复用木鱼 / 金石会与界面点击混淆，故留空静音，待专用键入库后再追加（不为此新增键）。
     */
    private val cueToKey: Map<Cue, String?> = mapOf(
        Cue.MARCH to SfxAssetKeys.SFX_RIVER_CROSS,
        Cue.ENGAGE to SfxAssetKeys.SFX_BATTLE_CLASH,
        Cue.HEAVY_LOSS to SfxAssetKeys.SFX_BUBBLE_INK,
        Cue.MORALE_DROP to null,
        Cue.STRIFE_CHANGE to SfxAssetKeys.SFX_TAB_SWITCH,
        Cue.VICTORY to SfxAssetKeys.SFX_SUCCESS,
        Cue.DEFEAT to SfxAssetKeys.SFX_ERROR,
        Cue.AMBUSH to SfxAssetKeys.SFX_BATTLE_CLASH,
        Cue.ASSAULT to SfxAssetKeys.SFX_BATTLE_CLASH,
        Cue.ROUT to SfxAssetKeys.SFX_BUBBLE_INK,
        Cue.RETREAT to SfxAssetKeys.SFX_RIVER_CROSS,
        Cue.DEPLOY to null,
    )

    /**
     * 取某语义对应的既有可播键名；刻意静音或入参为 null 时返回 null。
     * @return [SfxAssetKeys.PLAYABLE] 中的既有键名；null 表示不播。不抛异常。
     */
    fun keyFor(cue: Cue?): String? = cue?.let { cueToKey[it] }

    /**
     * 标签串 → 语义键位兜底入口；供尚未落到 [Cue] 枚举的事件标签调用。
     * 匹配前做 trim + lowercase；空串、未知标签一律返回 null（不抛、不猜默认键）。
     */
    fun keyForLabel(label: String?): String? = keyFor(fromLabel(label))

    /** 标签串解析为 [Cue]；未知 / 空返回 null（不猜默认语义，对齐引擎 fromLabel 兜底口径）。 */
    private fun fromLabel(label: String?): Cue? = when (label?.trim()?.lowercase()) {
        "march", "move", "advance" -> Cue.MARCH
        "engage", "clash", "battle", "contact" -> Cue.ENGAGE
        "heavy_loss", "decimate" -> Cue.HEAVY_LOSS
        "morale_drop", "morale_down", "morale" -> Cue.MORALE_DROP
        "strife_change", "capture", "hold_change", "transfer" -> Cue.STRIFE_CHANGE
        "victory", "win" -> Cue.VICTORY
        "defeat", "lose" -> Cue.DEFEAT
        "ambush", "trap", "ambuscade" -> Cue.AMBUSH
        "assault", "siege", "storm" -> Cue.ASSAULT
        "rout", "routed", "collapse" -> Cue.ROUT
        "retreat", "withdraw", "fall_back", "fallback" -> Cue.RETREAT
        "deploy", "deployment", "array", "muster" -> Cue.DEPLOY
        else -> null
    }
}
