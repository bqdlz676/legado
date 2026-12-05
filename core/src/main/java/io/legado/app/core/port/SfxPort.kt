package io.legado.app.core.port

/**
 * FU-705 音效触发端口（core 纯 JVM 接缝；接口只给签名与契约，零实现）。
 *
 * 为什么需要它：全 App 瞬时 UI 短音效（点按 / 翻页 / 气泡 / Sheet / 反馈等）若由视觉件
 * 直连底层音效池实例，纯 JVM 单测无法固定「触发 id 是否钉死、调用顺序与漏触发」。
 * 本端口把「按枚举标识触发一次音效」抽象出去：生产实现桥到仓内既有音效池，测试实现落
 * 内存触发记录；调用方只认 [SfxPort]。
 *
 * 分工冻结（与仓内既有音频件并存，R5 对照组，互不吞并）：
 *  - `AudioPort` 管曲目播放 / 停止 / 状态查询；
 *  - `core/audio/SfxPriorityPolicy.kt` 只管打断 / 排队 / 丢弃的名次裁决；
 *  - 本端口只管触发面：把一个已登记的 [SfxId] 交给既有池播放；不申请长持有焦点，
 *    不压 BGM 音量（ducking 时间窗归 [DuckWindowPort]）。
 *
 * 枚举钉死口径：可触发的音效标识共 13 个，由 [SfxId] 封闭枚举锁死；漏登记任何一个判红，
 * 测试断言 `SfxId.entries.size == 13`。枚举不开放新增条目，扩展须改本契约件。
 *
 * 零平台包依赖（不引用 android / androidx / ui 包）。
 */
interface SfxPort {

    /**
     * 触发一次指定音效。
     *
     * @param id 音效稳定标识；取值见 [SfxId]，不接受裸字符串键。
     */
    fun trigger(id: SfxId)
}

/**
 * 可触发音效封闭枚举（13 项，钉死）。
 *
 * [assetKey] 与仓内既有键位表 `app/audio/SfxAssetKeys.kt` 取值逐字对齐；本枚举只引用
 * 既有键值，不另造新键。两项明确静音键之一登记为静音标记，命中即安全 no-op。
 */
enum class SfxId(val assetKey: String) {
    /** 点按钮 / 图标：极短促木鱼单敲。 */
    TAP_BUTTON("sfx.tap_button"),

    /** 翻页：宣纸轻擦声两层。 */
    PAGE_TURN("sfx.page_turn"),

    /** 气泡墨爆：墨落水面闷响 + 金粉飞溅细碎响。 */
    BUBBLE_INK("sfx.bubble_ink"),

    /** 气泡消失：明确无声键，登记仅作静音标记，命中 no-op。 */
    BUBBLE_DISMISS("sfx.bubble_dismiss"),

    /** 半屏 Sheet 弹起：竹简展开轻擦声。 */
    SHEET_OPEN("sfx.sheet_open"),

    /** 半屏 Sheet 关闭：展开反向轻擦声。 */
    SHEET_CLOSE("sfx.sheet_close"),

    /** 长按放大镜出现：极轻玻璃嗡鸣。 */
    MAGNIFIER("sfx.magnifier"),

    /** 放大镜消失：明确无声键，登记仅作静音标记，命中 no-op。 */
    MAGNIFIER_DISMISS("sfx.magnifier_dismiss"),

    /** 胶囊 Tab 切换：短促金石相叩声。 */
    TAB_SWITCH("sfx.tab_switch"),

    /** 成功（保存 / 导出完成）：极短编钟单音。 */
    SUCCESS("sfx.success"),

    /** 失败 / 错误：极短促低音木鱼，不刺耳。 */
    ERROR("sfx.error"),

    /** 删除（右滑碎墨）：墨滴碎开细碎声。 */
    DELETE("sfx.delete"),

    /** 推演交战：大鼓重击。 */
    BATTLE_CLASH("sfx.battle_clash"),
}

/**
 * 一次音效触发记录（不可变 DTO，不携底层池句柄）。
 *
 * @param id 被触发的音效标识。
 * @param atMs 登记时单调毫秒时间戳；`0L` 表示未挂时钟（纯桩场景）。
 */
data class SfxTrigger(
    val id: SfxId,
    val atMs: Long = 0L,
)

/**
 * 内存假件：登记触发序列，不接触底层音效池 / 资产文件。
 */
class FakeSfxPort : SfxPort {

    private val _triggers = mutableListOf<SfxId>()

    override fun trigger(id: SfxId) {
        _triggers += id
    }

    /** 已登记的触发序列（对照用；测试 / 编排不依赖本访问器）。 */
    fun triggers(): List<SfxId> = _triggers.toList()

    /** 已触发次数。 */
    fun size(): Int = _triggers.size
}
