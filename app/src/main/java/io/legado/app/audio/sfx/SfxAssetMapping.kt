package io.legado.app.audio.sfx

import io.legado.app.audio.SfxAssetEntry
import io.legado.app.audio.SfxAssetKeys
import io.legado.app.audio.SfxAssetRegistry

/**
 * 音效资产键 → 资源槽位描述（纯 JVM 映射层，不引用 R.raw）。
 *
 * 基线资产表 [SfxAssetRegistry] 十四行条目当前全部为占位状态（fileName 为 null，
 * 真实素材未入库）；本层只登记每个可播键预期落位的 raw 槽位名，不伪造资源引用、
 * 不下载音频文件。资产入库后 [bound] 随条目 fileName 落档翻为 true，槽位名再交
 * 播放层装载；接通归资产批次，本层不假设资源已存在。
 *
 * 槽位命名对照切片-23 预加载骨架（路线-D27 §1.2 十二键）：木鱼 / 翻页 / 墨爆 /
 * Sheet 开合 / 放大镜 / Tab / 成功 / 失败 / 删除 / 交战 / 渡口。
 */
data class SfxResourceDescriptor(
    /** 资产键位，取值见 [SfxAssetKeys]。 */
    val assetKey: String,
    /** 预期 raw 槽位名；占位期只作登记标签，非 R 引用。 */
    val rawSlotName: String?,
    /** 是否已绑定真实资产：条目 fileName 已落档为 true，否则 false。 */
    val bound: Boolean,
)

/**
 * 资源 → 音效映射收口对象；查表与条目状态同源 [SfxAssetRegistry]，不另造第二份键表。
 */
object SfxAssetMapping {

    /** 可播键 → 预期 raw 槽位名；只登记基线十二可播键，两项静音键不入槽位表。 */
    private val SLOT_NAMES: Map<String, String> = mapOf(
        SfxAssetKeys.SFX_TAP_BUTTON to "ink_tap",
        SfxAssetKeys.SFX_PAGE_TURN to "ink_page_turn",
        SfxAssetKeys.SFX_BUBBLE_INK to "ink_bubble",
        SfxAssetKeys.SFX_SHEET_OPEN to "ink_sheet_open",
        SfxAssetKeys.SFX_SHEET_CLOSE to "ink_sheet_close",
        SfxAssetKeys.SFX_MAGNIFIER to "ink_magnifier",
        SfxAssetKeys.SFX_TAB_SWITCH to "ink_tab",
        SfxAssetKeys.SFX_SUCCESS to "ink_success",
        SfxAssetKeys.SFX_ERROR to "ink_error",
        SfxAssetKeys.SFX_DELETE to "ink_delete",
        SfxAssetKeys.SFX_BATTLE_CLASH to "ink_battle",
        SfxAssetKeys.SFX_RIVER_CROSS to "ink_river",
    )

    /**
     * 按键位查资源槽位描述；未登记键返回 null，由调用面走未知资产降级。
     */
    fun descriptorFor(assetKey: String): SfxResourceDescriptor? {
        val entry: SfxAssetEntry = SfxAssetRegistry.entryFor(assetKey) ?: return null
        return SfxResourceDescriptor(
            assetKey = assetKey,
            rawSlotName = SLOT_NAMES[assetKey],
            bound = entry.fileName != null,
        )
    }

    /**
     * 十二可播键的槽位描述全表；顺序与 [SfxAssetKeys.PLAYABLE] 对齐。
     */
    fun playableDescriptors(): List<SfxResourceDescriptor> =
        SfxAssetKeys.PLAYABLE.mapNotNull { descriptorFor(it) }

    /**
     * 槽位名反查键位；未知槽位名返回 null，供资产入库回填时对齐键表。
     */
    fun keyForSlot(rawSlotName: String): String? =
        SLOT_NAMES.entries.firstOrNull { it.value == rawSlotName }?.key
}
