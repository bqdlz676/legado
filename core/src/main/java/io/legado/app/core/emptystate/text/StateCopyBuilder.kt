package io.legado.app.core.emptystate.text

import io.legado.app.core.emptystate.EmptyState

/**
 * 兜底文案装配器：按态 + 口吻取模板，填入书名 / 关键词 / 年份，经 [CopySanitizer] 净化后出 [StateCopy]。
 *
 * 为什么用链式 builder：文案字段多且多为可选，直接传具名参数会让调用点难读；builder 只暴露
 * 缺省可省的占位参，态与口吻必给。模板表集中在本文件，新增边界态只补一行 when。
 *
 * 规格落点（§6.7 FEED-ERROR-01）：失败文案三要素 = 原因（说明）+ 下一步动作（动作键）+ 替代方案；
 * 替代方案独立成字段，不挤进动作键单出口。
 */
class StateCopyBuilder {

    private var state: EmptyState = EmptyState.NoData
    private var tone: CopyTone = CopyTone.Formal
    private var bookName: String? = null
    private var query: String? = null
    private var year: String? = null

    /** 设定当前边界态；不设默认走 [EmptyState.NoData]。 */
    fun state(value: EmptyState): StateCopyBuilder = apply { state = value }

    /** 设定文案口吻：书面 / 简短。 */
    fun tone(value: CopyTone): StateCopyBuilder = apply { tone = value }

    /** 书名占位；空白或 null 由净化层回落为「此书」。 */
    fun bookName(value: String?): StateCopyBuilder = apply { bookName = value }

    /** 关键词占位；空白或 null 回落为「相关内容」。 */
    fun query(value: String?): StateCopyBuilder = apply { query = value }

    /** 年份占位；空白或 null 回落为空串。 */
    fun year(value: String?): StateCopyBuilder = apply { year = value }

    /** 填参 + 净化，产出成品文案；不碰 Compose / IO / 时间。 */
    fun build(): StateCopy {
        val template = templates(state, tone)
        val title = CopySanitizer.sanitizeTitle(
            CopySanitizer.fill(template.title, bookName, query, year),
        )
        val description = CopySanitizer.sanitizeDescription(
            CopySanitizer.fill(template.description, bookName, query, year),
        )
        val actionLabel = CopySanitizer.sanitizeButton(
            CopySanitizer.fill(template.button, bookName, query, year),
        )
        val alternativePlan = CopySanitizer.sanitizeButton(
            CopySanitizer.fill(template.alternative, bookName, query, year),
        )
        return StateCopy(
            title = title,
            description = description,
            actionLabel = actionLabel,
            alternativePlan = alternativePlan,
        )
    }

    /** 单档模板四行：标题 / 说明 / 动作键 / 替代方案。 */
    private data class Template(
        val title: String,
        val description: String,
        val button: String,
        val alternative: String,
    )

    private fun templates(state: EmptyState, tone: CopyTone): Template = when (state) {
        EmptyState.Loading -> if (tone == CopyTone.Formal) {
            Template("正在加载", "内容正在回灌，请稍候片刻。", "等待", "")
        } else {
            Template("加载中", "正在回灌，请稍候。", "等待", "")
        }

        EmptyState.NetworkDown -> if (tone == CopyTone.Formal) {
            Template("网络断开", "未能连接到网络，可先查看本机留存的最近缓存。", "查看缓存", "换书源在线查看")
        } else {
            Template("网络断开", "暂无网络，可查看最近缓存。", "查看缓存", "换书源在线查看")
        }

        EmptyState.NoData -> if (tone == CopyTone.Formal) {
            Template("暂无{书名}的收录", "当前书库与筛选范围内没有可展示的条目。", "放宽筛选", "检查筛选条件")
        } else {
            Template("暂无{书名}", "当前范围没有收录条目。", "放宽筛选", "检查筛选条件")
        }

        EmptyState.SearchNoResult -> if (tone == CopyTone.Formal) {
            Template("未找到{关键词}", "换个书名或关键词再试，也可清空筛选条件查看全部。", "重新搜索", "清空筛选查看全部")
        } else {
            Template("未找到{关键词}", "换个关键词或清空筛选再试。", "重新搜索", "清空筛选查看全部")
        }

        EmptyState.YearMissing -> if (tone == CopyTone.Formal) {
            // 年份占位填不上时要能整句成立：{年份} 在句中做定语，缺失即整段走无占位模板。
            Template("年份暂缺", "成书或生卒年份未能解析出来，条目其余信息仍可查阅。", "查看条目", "")
        } else {
            Template("年份暂缺", "成书或生卒年份未能解析。", "查看条目", "")
        }

        EmptyState.DisambiguationFailed -> if (tone == CopyTone.Formal) {
            Template("同名人物待定", "存在多位同名候选，展开后由你确认归属哪一位。", "展开候选", "换关键词精确检索")
        } else {
            Template("同名待定", "同名候选多位，请展开确认。", "展开候选", "换关键词精确检索")
        }

        EmptyState.FrameDropped -> if (tone == CopyTone.Formal) {
            Template("画面掉帧", "当前帧率不稳，可降低粒子与画质档位以保证翻页流畅。", "降低画质", "关闭非核心特效")
        } else {
            Template("画面掉帧", "帧率不稳，可降画质保流畅。", "降低画质", "关闭非核心特效")
        }

        EmptyState.PermissionDenied -> if (tone == CopyTone.Formal) {
            Template("权限未开启", "必要的系统权限尚未授予，相关功能受限运行。", "开启权限", "在系统设置中授权")
        } else {
            Template("权限未开", "权限未授予，功能受限运行。", "开启权限", "在系统设置中授权")
        }

        EmptyState.Ready -> if (tone == CopyTone.Formal) {
            Template("内容就绪", "", "", "")
        } else {
            Template("就绪", "", "", "")
        }
    }
}
