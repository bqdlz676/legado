package io.legado.app.audio

/**
 * D27 全 App 响应音效资产键位常量。
 *
 * 键位表对照 docs/落文-规格切片/切片-23-全App音效.md:15 至 :28（14 行触发点，
 * 其中气泡消失 / 放大镜消失两项明确无声）；preload 骨架映射见
 * docs/落文-规格切片/切片-23-全App音效.md:52 至 :63。
 *
 * 命名对齐 D26 `help/audio/bgm/BgmAssetKeys.kt`：BGM 值前缀 `bgm.`，音效值前缀
 * `sfx.`，常量前缀 `SFX_`，两套管线互不混键
 * （docs/落文-模块契约索引.md:33 实例与调用面分离）。
 *
 * 占位期边界：真实素材未入库，键位先登记；缺资产 / 解码失败一律静默降级，
 * 不下载、不伪造音频文件（docs/路线-D27-全App音效.md:153 至 :159）。
 *
 * 待登记组（收藏 / 星宿两事件键已按 §6.7 AUDIO-SFX-01 补登进 [PLAYABLE]；其余推演新语义
 * 当前无随包 wav，专用键只在映射层归并近义键或返回 null 静音）：
 * 推演新语义（设伏 / 攻城 / 溃散 / 撤退 / 部署）当前无随包 wav，专用键只在
 * `engine/SfxCueMap.kt` 映射层归并到既有近义键或返回 null 静音；日后若为某语义
 * 立专用键，必须同批落随包 wav、同批登记注册表、同批校准 12/2/14 计数断言与
 * landed 资产数，缺资产不得挂进可播表做无声占位（回源结论 2）。
 */
object SfxAssetKeys {

    /** 点按钮/图标：极短促的木鱼单敲（20ms）（docs/落文-规格切片/切片-23-全App音效.md:15）。 */
    const val SFX_TAP_BUTTON = "sfx.tap_button"

    /** 翻页：宣纸轻擦声两层——掀角纸面摩擦（80ms）+ 纸落闷响（40ms）（切片-23:16）。 */
    const val SFX_PAGE_TURN = "sfx.page_turn"

    /** 气泡墨爆：墨落水面闷响（60ms）+ 金粉飞溅细碎响（30ms）（切片-23:17）。 */
    const val SFX_BUBBLE_INK = "sfx.bubble_ink"

    /** 气泡消失：无声（切片-23:18）；登记键仅作静音标记，不挂播放资产。 */
    const val SFX_BUBBLE_DISMISS = "sfx.bubble_dismiss"

    /** 半屏 Sheet 弹起：竹简展开轻擦声（100ms）（切片-23:19）。 */
    const val SFX_SHEET_OPEN = "sfx.sheet_open"

    /** 半屏 Sheet 关闭：同上反向（80ms）（切片-23:20）。 */
    const val SFX_SHEET_CLOSE = "sfx.sheet_close"

    /** 长按放大镜出现：极轻玻璃嗡鸣（50ms）（切片-23:21）。 */
    const val SFX_MAGNIFIER = "sfx.magnifier"

    /** 放大镜消失：无声（切片-23:22）；登记键仅作静音标记，不挂播放资产。 */
    const val SFX_MAGNIFIER_DISMISS = "sfx.magnifier_dismiss"

    /** 胶囊 Tab 切换：短促金石相叩声（15ms）（切片-23:23）。 */
    const val SFX_TAB_SWITCH = "sfx.tab_switch"

    /** 成功（保存/导出完成）：一声极短编钟单音（80ms）（切片-23:24）。 */
    const val SFX_SUCCESS = "sfx.success"

    /** 失败/错误：极短促低音木鱼（30ms），不刺耳（切片-23:25）。 */
    const val SFX_ERROR = "sfx.error"

    /** 删除（右滑碎墨）：墨滴碎开细碎声（40ms），与碎墨动画同步（切片-23:26）。 */
    const val SFX_DELETE = "sfx.delete"

    /** 推演交战：大鼓重击（120ms）（切片-23:27）。 */
    const val SFX_BATTLE_CLASH = "sfx.battle_clash"

    /** 推演渡口闪光：极轻水波拍岸（50ms）（切片-23:28）。 */
    const val SFX_RIVER_CROSS = "sfx.river_cross"

    /** 收藏成功：一记轻编钟尾音，与通用成功音区分（§6.7 AUDIO-SFX-01 收藏事件）。 */
    const val SFX_FAVORITE = "sfx.favorite"

    /** 点击星宿 / 星官 / 地图点：极轻玉磬一点（§6.7 AUDIO-SFX-01 星宿事件）。 */
    const val SFX_STAR_CLICK = "sfx.star_click"

    /** 十四可播键全表（两项静音键不在此表）；只追加既有键，不改名。 */
    val PLAYABLE: List<String> = listOf(
        SFX_TAP_BUTTON,
        SFX_PAGE_TURN,
        SFX_BUBBLE_INK,
        SFX_SHEET_OPEN,
        SFX_SHEET_CLOSE,
        SFX_MAGNIFIER,
        SFX_TAB_SWITCH,
        SFX_SUCCESS,
        SFX_ERROR,
        SFX_DELETE,
        SFX_BATTLE_CLASH,
        SFX_RIVER_CROSS,
        SFX_FAVORITE,
        SFX_STAR_CLICK,
    )

    /** 两项明确无声键；`play` 命中即安全 no-op，不触达底层池（切片-23:18/:22）。 */
    val SILENT: List<String> = listOf(
        SFX_BUBBLE_DISMISS,
        SFX_MAGNIFIER_DISMISS,
    )

    /** 全表（16 项 = 14 可播 + 2 静音），供遍历与计数断言。 */
    val ALL: List<String> = PLAYABLE + SILENT
}
