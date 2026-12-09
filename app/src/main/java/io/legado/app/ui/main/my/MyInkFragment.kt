package io.legado.app.ui.main.my

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import io.legado.app.R
import io.legado.app.base.BaseFragment
import io.legado.app.constant.PreferKey
import io.legado.app.databinding.FragmentMyInkBinding
import io.legado.app.databinding.ItemInkMyBinding
import io.legado.app.help.coroutine.Coroutine
import io.legado.app.service.AutoTaskScheduler
import io.legado.app.service.McpService
import io.legado.app.service.WebService
import io.legado.app.ui.about.ReadRecordActivity
import io.legado.app.ui.about.checkAppUpdate
import io.legado.app.ui.autoTask.AutoTaskActivity
import io.legado.app.ui.book.bookmark.AllBookmarkActivity
import io.legado.app.ui.book.source.manage.BookSourceActivity
import io.legado.app.ui.book.toc.rule.TxtTocRuleActivity
import io.legado.app.ui.config.ConfigActivity
import io.legado.app.ui.config.ConfigTag
import io.legado.app.ui.dict.rule.DictRuleActivity
import io.legado.app.ui.file.FileManageActivity
import io.legado.app.ui.main.MainFragmentInterface
import io.legado.app.ui.map.globe.host.GlobeActivity
import io.legado.app.ui.map.inspect.AstroInspectHostActivity
import io.legado.app.ui.map.inspect.AstroInspectTarget
import io.legado.app.ui.map.chronicle.ChronicleHostActivity
import io.legado.app.ui.map.chronicle.ChronicleTarget
import io.legado.app.ui.map.projroute.ProjRouteHostActivity
import io.legado.app.ui.map.projroute.ProjRouteTarget
import io.legado.app.ui.replace.ReplaceRuleActivity
import io.legado.app.ui.skin.spec.SpecBookHostActivity
import io.legado.app.utils.getPrefBoolean
import io.legado.app.utils.putPrefBoolean
import io.legado.app.utils.showHelp
import io.legado.app.ui.widget.inkPress
import io.legado.app.utils.viewbindingdelegate.viewBinding

/**
 * 落文 · 我的
 *
 * 整页自绘：朱砂短竖 + 宋体标题，下面是自己排的列表行，
 * 不用 androidx Preference 那套 Material 行。动作全部原地接回原有页面。
 */
class MyInkFragment() : BaseFragment(R.layout.fragment_my_ink), MainFragmentInterface {

    constructor(position: Int) : this() {
        arguments = Bundle().apply { putInt("position", position) }
    }

    override val position: Int? get() = arguments?.getInt("position")

    private val binding by viewBinding(FragmentMyInkBinding::bind)

    private val ctx get() = requireContext()

    override fun onFragmentCreated(view: View, savedInstanceState: Bundle?) {
        binding.tvHelp.setOnClickListener { showHelp("appHelp") }
        binding.rvMy.layoutManager = LinearLayoutManager(ctx)
        binding.rvMy.adapter = Adapter(buildRows())
    }

    private fun open(cls: Class<*>) {
        startActivity(Intent(ctx, cls))
    }

    /** 星图天象对照面板统一启动口：Intent 仅由 [AstroInspectHostActivity.launchIntent] 构造，不自拼 extra。 */
    private fun launchAstroInspect(target: AstroInspectTarget) {
        startActivity(AstroInspectHostActivity.launchIntent(ctx, target))
    }

    /** 天象 / 谶兆编年查阅器启动口：面板目标经 [ChronicleRouter] 裁决，Intent 仅由 launchIntent 构造。 */
    private fun launchChronicle(target: ChronicleTarget) {
        startActivity(ChronicleHostActivity.launchIntent(ctx, target))
    }

    /** 地图投影 / 巡游路径查看器启动口：面板目标经 [ProjRouteRouter] 裁决，Intent 仅由 launchIntent 构造。 */
    private fun launchProjRoute(target: ProjRouteTarget) {
        startActivity(ProjRouteHostActivity.launchIntent(ctx, target))
    }

    private fun openConfig(tag: String) {
        startActivity(Intent(ctx, ConfigActivity::class.java).putExtra("configTag", tag))
    }

    private fun buildRows(): List<Row> {
        val rows = mutableListOf<Row>()

        rows += Row(Row.HEAD, "书 库")
        rows += Row(Row.NAV, "导入本地书", "从手机里选 txt / epub 进来", R.drawable.ic_folder) {
            startActivity(android.content.Intent(ctx, io.legado.app.ui.book.import.local.ImportBookActivity::class.java))
        }
        rows += Row(Row.NAV, "书签", "全部书籍的书签", R.drawable.ic_bookmark) {
            open(AllBookmarkActivity::class.java)
        }
        rows += Row(Row.NAV, "阅读记录", "读过什么、读了多少", R.drawable.ic_history) {
            open(ReadRecordActivity::class.java)
        }
        rows += Row(Row.NAV, "文件管理", "本地书籍与缓存文件", R.drawable.ic_folder) {
            open(FileManageActivity::class.java)
        }

        // 3D 地球仪：Compose 自绘宿主 GlobeActivity 接 GlobeController 门面，
        // 球面几何 / 大圆寻路 / LOD / 势力 / 回放 / 离线兜底全部走门面，断网走种子舆图。
        rows += Row(Row.NAV, "舆图地球仪", "球面战役 · 势力舆图 · 离线兜底", R.drawable.ic_cfg_other) {
            open(GlobeActivity::class.java)
        }

        // 星图天象与战役「查看 / 对比」面板：经 AstroInspectHostActivity 进入；
        // 只对照 core Host 快照，不替换地球仪既有渲染口径，也不替换 CombatResolver 损耗池结算口径。
        rows += Row(Row.HEAD, "星图天象")
        rows += Row(Row.NAV, "星等外观对照", "AstromarkHost · 半径 / 透明度 / 可见性", R.drawable.ic_cfg_other) {
            launchAstroInspect(AstroInspectTarget.MARK)
        }
        rows += Row(Row.NAV, "战损推演", "BattlelossHost · 平方律余量对照", R.drawable.ic_cfg_other) {
            launchAstroInspect(AstroInspectTarget.LOSS)
        }
        rows += Row(Row.NAV, "战功榜", "BattlerankHost · 加权排序对照", R.drawable.ic_cfg_other) {
            launchAstroInspect(AstroInspectTarget.RANK)
        }
        // 星图天象 / 战役域只读对照展览：编年事件与谶兆异象挂 ChronoscanHost / OmenreadHost，
        // 投影换算与巡游路径挂 MercprojHost / MapRouteHost；只做参数收集与 core 快照展示，
        // 不替换既有地球仪渲染与战役结算口径。
        rows += Row(Row.NAV, "编年事件查阅", "ChronoscanHost · 按年排布时间轴", R.drawable.ic_cfg_other) {
            launchChronicle(ChronicleTarget.CHRONICLE)
        }
        rows += Row(Row.NAV, "谶兆异象查阅", "OmenreadHost · 征兆词命中判定", R.drawable.ic_cfg_other) {
            launchChronicle(ChronicleTarget.OMEN)
        }
        rows += Row(Row.NAV, "投影换算", "MercprojHost · 经纬 ↔ 世界像素", R.drawable.ic_cfg_other) {
            launchProjRoute(ProjRouteTarget.PROJ)
        }
        rows += Row(Row.NAV, "巡游路径", "MapRouteHost · 航点成线与游标", R.drawable.ic_cfg_other) {
            launchProjRoute(ProjRouteTarget.ROUTE)
        }

        rows += Row(Row.HEAD, "外 观")
        rows += Row(Row.VALUE, "主题模式", "日间 / 夜间 / 跟随系统", R.drawable.ic_cfg_theme, "", "跟随系统") {
            openConfig(ConfigTag.THEME_CONFIG)
        }
        // 装帧规格：core 皮肤装饰几何 Host 只读对照展览（回纹 / 烫银 / 装订 / 拱架 / 托架倾角），
        // 快照经 SpecBookBridge 调 core，不替换既有皮肤渲染口径。
        rows += Row(Row.NAV, "装帧规格", "回纹 / 烫银 / 装订 / 拱架构造规格对照", R.drawable.ic_cfg_other) {
            open(SpecBookHostActivity::class.java)
        }
        // Q-280：旧关于页拆除后，崩溃日志 / 三份合规文档迁移至「其他设置」分区，由此入口可达。
        rows += Row(Row.NAV, "其他设置", "崩溃日志、隐私协议与更多选项", R.drawable.ic_settings) {
            openConfig(ConfigTag.OTHER_CONFIG)
        }

        rows += Row(Row.HEAD, "数 据")
        rows += Row(Row.NAV, "备份与恢复", "WebDAV 与本地备份", R.drawable.ic_cfg_backup) {
            openConfig(ConfigTag.BACKUP_CONFIG)
        }

        rows += Row(Row.HEAD, "关 于")
        rows += Row(Row.NAV, "关于落文", "版本、开源许可", R.drawable.ic_cfg_about) {
            open(io.legado.app.ui.about.AboutInkActivity::class.java)
        }
        rows += Row(Row.NAV, "检查更新", "看看有没有新版本", R.drawable.ic_update) {
            checkAppUpdate()
        }
        rows += Row(Row.NAV, "退出", "", R.drawable.ic_exit) {
            activity?.finish()
        }
        return rows
    }

    private data class Row(
        val kind: Int,
        val title: String,
        val sub: String = "",
        val icon: Int = 0,
        val key: String = "",
        val valueText: String = "",
        val action: (() -> Unit)? = null
    ) {
        companion object {
            const val HEAD = 0
            const val NAV = 1
            const val SWITCH = 2
            const val VALUE = 3
        }
    }

    private inner class Adapter(private val rows: List<Row>) :
        RecyclerView.Adapter<RecyclerView.ViewHolder>() {

        override fun getItemViewType(position: Int): Int =
            if (rows[position].kind == Row.HEAD) 1 else 0

        override fun getItemCount(): Int = rows.size

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
            return if (viewType == 1) {
                val tv = android.widget.TextView(ctx).apply {
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    )
                    textSize = 14f
                    letterSpacing = 0.16f
                    setTextColor(0xFF5A6B72.toInt())
                    setPadding(dp(20), dp(22), dp(20), dp(6))
                    typeface = android.graphics.Typeface.SANS_SERIF
                }
                HeadHolder(tv)
            } else {
                val v = LayoutInflater.from(ctx).inflate(R.layout.item_ink_my, parent, false)
                RowHolder(ItemInkMyBinding.bind(v))
            }
        }

        override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
            val row = rows[position]
            if (holder is HeadHolder) {
                holder.tv.text = row.title
                return
            }
            holder as RowHolder
            val b = holder.b
            b.root.background = ctx.getDrawable(R.drawable.bg_ink_row_line)
            b.root.inkPress()
            b.tvTitle.text = row.title
            b.tvSub.text = row.sub
            b.tvSub.visibility = if (row.sub.isEmpty()) View.GONE else View.VISIBLE

            if (row.icon != 0) {
                b.ivIcon.setImageResource(row.icon)
                b.ivIcon.setColorFilter(0xFF8B6914.toInt())
                b.ivIcon.visibility = View.VISIBLE
            } else {
                b.ivIcon.visibility = View.GONE
            }

            b.swToggle.visibility = View.GONE
            b.tvValue.visibility = View.GONE
            b.tvArrow.visibility = View.GONE

            when (row.kind) {
                Row.SWITCH -> {
                    b.swToggle.visibility = View.VISIBLE
                    val v = ctx.getPrefBoolean(row.key, false)
                    b.swToggle.setInitial(v)
                    b.swToggle.onCheckedChanged = { checked ->
                        ctx.putPrefBoolean(row.key, checked)
                        when (row.key) {
                            PreferKey.webService ->
                                if (checked) WebService.start(ctx) else WebService.stop(ctx)

                            PreferKey.mcpService ->
                                if (checked) McpService.start(ctx) else McpService.stop(ctx)

                            PreferKey.autoTaskService -> {
                                val app = ctx.applicationContext
                                if (checked) Coroutine.async {
                                    AutoTaskScheduler.refresh(app)
                                } else AutoTaskScheduler.cancelAll(app)
                            }
                        }
                    }
                    b.root.setOnClickListener {
                        b.swToggle.checked = !b.swToggle.checked
                        b.swToggle.onCheckedChanged?.invoke(b.swToggle.checked)
                    }
                }

                Row.VALUE -> {
                    b.tvValue.visibility = View.VISIBLE
                    b.tvValue.text = row.valueText
                    b.tvArrow.visibility = View.VISIBLE
                    b.root.setOnClickListener { row.action?.invoke() }
                }

                else -> {
                    b.tvArrow.visibility = View.VISIBLE
                    b.root.setOnClickListener { row.action?.invoke() }
                }
            }
        }

        inner class HeadHolder(val tv: android.widget.TextView) : RecyclerView.ViewHolder(tv)
        inner class RowHolder(val b: ItemInkMyBinding) : RecyclerView.ViewHolder(b.root)
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()
}
