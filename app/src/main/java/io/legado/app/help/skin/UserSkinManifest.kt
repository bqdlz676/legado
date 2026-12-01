package io.legado.app.help.skin

/**
 * 槽素材种类：决定读取方法与候选扩展名。
 */
enum class SlotKind {
    /** 位图槽：png/webp/jpg/jpeg。 */
    BITMAP,

    /** 字体槽：ttf/otf。 */
    TYPEFACE,

    /** JSON 槽：json。 */
    JSON,

    /** 位图或 JSON 双形态槽：消费方先试 json，失败再试位图。 */
    IMAGE_OR_JSON,

    /** 序列帧目录槽：目录内帧文件由消费方按序号约定读取。 */
    SEQUENCE
}

/**
 * 单条槽清单条目。清单与契约 `docs/统计-视觉与功能项目区分-2026-11-30.md` §五 表格逐行对应，
 * 供设置页展示与自测遍历；缺失降级策略即 [fallback]，内核只保证「取不到时返回 null」，
 * 内置兜底素材由各消费方自己持有。
 *
 * @param id 槽 id；族槽以 `/*` 或 `_*` 结尾表示通配族（如 `card_bg/*`、`cover_theme_*`）。
 * @param kind 素材种类，决定候选扩展名与读取方法。
 * @param purpose 用途（契约表原文）。
 * @param defaultPlaceholder 默认占位说明（契约表原文）。
 * @param suggested 建议尺寸/格式（契约表原文）。
 * @param fallback 缺失降级策略（契约表原文）。
 * @param relativePath 相对槽根的模板路径；`*` 为族成员名占位。
 */
data class SkinSlotSpec(
    val id: String,
    val kind: SlotKind,
    val purpose: String,
    val defaultPlaceholder: String,
    val suggested: String,
    val fallback: String,
    val relativePath: String
)

/**
 * 视觉槽清单常量表。条目覆盖契约 §五 表格全部槽 id，一个不漏；
 * 新增槽位必须先在本表登记，`UserSkinSlots.slotIds` 与自测遍历才看得到。
 */
object UserSkinManifest {

    /** 全部在册槽条目，顺序与契约表格行序一致。 */
    val slots: List<SkinSlotSpec> = listOf(
        SkinSlotSpec(
            id = "app_icon",
            kind = SlotKind.BITMAP,
            purpose = "启动图标",
            defaultPlaceholder = "现有 mipmap 27 张",
            suggested = "png/webp 自适应",
            fallback = "用 res 兜底图标",
            relativePath = "app_icon"
        ),
        SkinSlotSpec(
            id = "splash_frames/",
            kind = SlotKind.SEQUENCE,
            purpose = "启动序列帧",
            defaultPlaceholder = "无",
            suggested = "png 序列",
            fallback = "直接进主界面，不播动画",
            relativePath = "splash_frames"
        ),
        SkinSlotSpec(
            id = "shelf_cover_default",
            kind = SlotKind.BITMAP,
            purpose = "书架默认封面",
            defaultPlaceholder = "单色块",
            suggested = "png 4:3",
            fallback = "纯色块 + 书名首字",
            relativePath = "shelf_cover_default"
        ),
        SkinSlotSpec(
            id = "card_bg/*",
            kind = SlotKind.BITMAP,
            purpose = "12 类卡片底",
            defaultPlaceholder = "单色",
            suggested = "png 9:16 或 16:9",
            fallback = "纯色卡",
            relativePath = "card_bg/*"
        ),
        SkinSlotSpec(
            id = "icons/*",
            kind = SlotKind.BITMAP,
            purpose = "工具栏/画板/状态/文件/导航图标",
            defaultPlaceholder = "内置单色极简集",
            suggested = "svg/png 24dp",
            fallback = "内置兜底集",
            relativePath = "icons/*"
        ),
        SkinSlotSpec(
            id = "fonts/*",
            kind = SlotKind.TYPEFACE,
            purpose = "正文/标题/气泡/纪年/竖排五枚",
            defaultPlaceholder = "系统字体",
            suggested = "ttf/otf",
            fallback = "系统字体，不崩版",
            relativePath = "fonts/*"
        ),
        SkinSlotSpec(
            id = "ink_brush",
            kind = SlotKind.BITMAP,
            purpose = "画板笔刷",
            defaultPlaceholder = "无",
            suggested = "png 可平铺",
            fallback = "纯白纸 + 实心笔",
            relativePath = "ink/ink_brush"
        ),
        SkinSlotSpec(
            id = "ink_paper",
            kind = SlotKind.BITMAP,
            purpose = "画板纸纹",
            defaultPlaceholder = "无",
            suggested = "png 可平铺",
            fallback = "纯白纸 + 实心笔",
            relativePath = "ink/ink_paper"
        ),
        SkinSlotSpec(
            id = "map_terrain",
            kind = SlotKind.BITMAP,
            purpose = "地图壳贴图",
            defaultPlaceholder = "现有 assets/map 2.9M",
            suggested = "png/webp 大图",
            fallback = "纯色地形 + 线框",
            relativePath = "map/map_terrain"
        ),
        SkinSlotSpec(
            id = "map_lake",
            kind = SlotKind.BITMAP,
            purpose = "地图壳贴图",
            defaultPlaceholder = "现有 assets/map 2.9M",
            suggested = "png/webp 大图",
            fallback = "纯色地形 + 线框",
            relativePath = "map/map_lake"
        ),
        SkinSlotSpec(
            id = "starfield",
            kind = SlotKind.BITMAP,
            purpose = "地图壳贴图",
            defaultPlaceholder = "现有 assets/astro",
            suggested = "png/webp 大图",
            fallback = "纯色地形 + 线框",
            relativePath = "map/starfield"
        ),
        SkinSlotSpec(
            id = "chrono_dial",
            kind = SlotKind.BITMAP,
            purpose = "地图壳贴图",
            defaultPlaceholder = "现有 assets",
            suggested = "png/webp 大图",
            fallback = "纯色地形 + 线框",
            relativePath = "map/chrono_dial"
        ),
        SkinSlotSpec(
            id = "node_colors",
            kind = SlotKind.IMAGE_OR_JSON,
            purpose = "力导向配色",
            defaultPlaceholder = "token 默认",
            suggested = "json/png",
            fallback = "默认色环",
            relativePath = "node_colors"
        ),
        SkinSlotSpec(
            id = "link_styles",
            kind = SlotKind.IMAGE_OR_JSON,
            purpose = "力导向配色",
            defaultPlaceholder = "token 默认",
            suggested = "json/png",
            fallback = "默认色环",
            relativePath = "link_styles"
        ),
        SkinSlotSpec(
            id = "cover_theme_*",
            kind = SlotKind.IMAGE_OR_JSON,
            purpose = "横排四主题 + 书摘卡底",
            defaultPlaceholder = "token 默认",
            suggested = "json/png",
            fallback = "默认单主题",
            relativePath = "cover_theme/*"
        ),
        SkinSlotSpec(
            id = "marx_timeline",
            kind = SlotKind.IMAGE_OR_JSON,
            purpose = "马克思时间轴皮肤",
            defaultPlaceholder = "无",
            suggested = "png/json",
            fallback = "线条 + 单色块",
            relativePath = "marx_timeline"
        ),
        SkinSlotSpec(
            id = "base_area_polygon",
            kind = SlotKind.IMAGE_OR_JSON,
            purpose = "党史根据地配色",
            defaultPlaceholder = "无",
            suggested = "png/json",
            fallback = "线条 + 单色块",
            relativePath = "base_area_polygon"
        )
    )

    /** 清单全部槽 id（含族前缀），供设置页展示与自测遍历。 */
    val slotIds: List<String> = slots.map { it.id }

    /** 族前缀：`card_bg/*` → `card_bg`；`cover_theme_*` → `cover_theme`；非族槽返回 null。 */
    private fun familyPrefix(specId: String): String? = when {
        specId.endsWith("/*") -> specId.removeSuffix("/*")
        specId.endsWith("_*") -> specId.removeSuffix("_*")
        else -> null
    }

    /**
     * 按槽 id 查条目：先精确匹配，再按族前缀匹配。族成员 id 形如
     * `card_bg/bookshelf`、`icons/toolbar_back`、`cover_theme/sepia`、`cover_theme_sepia`。
     */
    fun specOf(slotId: String): SkinSlotSpec? {
        slots.firstOrNull { it.id == slotId }?.let { return it }
        return slots.firstOrNull { spec ->
            val prefix = familyPrefix(spec.id) ?: return@firstOrNull false
            slotId == prefix || slotId.startsWith("$prefix/") || slotId.startsWith("${prefix}_")
        }
    }
}
