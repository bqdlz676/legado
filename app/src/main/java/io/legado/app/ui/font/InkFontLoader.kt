package io.legado.app.ui.font

import android.content.Context
import android.graphics.Typeface
import io.legado.app.constant.AppLog
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * 首屏角色可观测加载状态。
 *
 * 缺失 / 超体积 / 构造失败一律落成具体状态并携带 [reason]（失败保留原始 [cause]），
 * 不上抛 UI；取用侧在状态未就绪期间回落系统兜底字体。
 */
sealed interface FontRoleState {

    /** 后台预载已排队 / 进行中；取用侧先落系统兜底，不阻塞首帧。 */
    object Pending : FontRoleState

    /** 子集命中并注入成功。 */
    data class Loaded(
        val handle: Any,
        val assetName: String,
        val bytes: Long,
    ) : FontRoleState

    /** 资产目录内无候选命中；[candidates] 为按序候选文件名，[reason] 为人读原因。 */
    data class Missing(
        val candidates: List<String>,
        val reason: String,
    ) : FontRoleState

    /** 超出体积红线被拒。 */
    data class RejectedOversize(
        val assetName: String,
        val bytes: Long,
        val budgetBytes: Long,
        val reason: String,
    ) : FontRoleState

    /** 资产可读但构造 / 解析失败；[cause] 保留原始异常供观测。 */
    data class Failed(
        val assetName: String?,
        val reason: String,
        val cause: Throwable?,
    ) : FontRoleState
}

/**
 * U9 字体系统 Android 收口（切片-14）。
 *
 * 职责：
 *  - 启动早期 [init] 只挂接上下文与资产源；首屏两角色（[FontLoadStrategy.PRELOAD_SWAP] /
 *  [FontLoadStrategy.BLOCKING_TITLE]）子集改后台线程预载，主线程取用先落系统兜底字体，
 *  后台加载完成后经 [states] 状态流通知替换；注音小字延迟、数字 / 等宽按需，首次取用才解析；
 *  - 内置子集命中 → 注入资产 Typeface；缺失 / 超体积 / 损坏 → 回落系统字体，不崩、不出空白态；
 *  - 每个角色只探测一次，结果缓存在 [FontRegistry]。
 *
 * 不做的事：不硬编码平台字体名；不在本层下载字体；不引入 Material 组件；颜色走语义 token。
 *
 * 与阅读页既有注入点 `InkFonts`（其他模块域）的关系：本类产出的 Typeface 可由阅读层
 * 回调注入；本类不反向修改阅读层代码。
 */
object InkFontLoader {

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var source: FontAssetSource? = null

    @Volatile
    private var handleLoader: FontHandleLoader = FontHandleLoader { _, assetPath, _ ->
        val assets = appContext?.assets ?: error("InkFontLoader not initialized")
        // Typeface 只能从资产路径 / fd 构造，字节流仅用于体积校验。
        Typeface.createFromAsset(assets, assetPath)
    }

    private val scope = CoroutineScope(SupervisorJob())

    /** 后台预载线程；测试可注入受控 dispatcher。 */
    @Volatile
    internal var backgroundDispatcher: CoroutineDispatcher = Dispatchers.IO

    private val _states = MutableStateFlow<Map<FontRole, FontRoleState>>(emptyMap())

    /** 各首屏角色最新可观测状态（Pending / Loaded / Missing / RejectedOversize / Failed）。 */
    val states: StateFlow<Map<FontRole, FontRoleState>> = _states

    /**
     * 挂接宿主上下文与资产源，并把首屏两角色丢后台预载。应在宿主 Activity `onCreate`
     * 早期调用一次；重复调用幂等。主线程不做资产 IO，字体问题不阻断阅读页启动。
     */
    fun init(context: Context) {
        if (appContext != null) return
        val ctx = context.applicationContext
        appContext = ctx
        source = AndroidFontSource(ctx)
        preloadRoles().forEach { role ->
            _states.update { it + (role to FontRoleState.Pending) }
            scope.launch(backgroundDispatcher) { preload(role) }
        }
    }

    /** 取指定角色当前状态；尚未进入预载队列返回 null。 */
    fun stateOf(role: FontRole): FontRoleState? = _states.value[role]

    /**
     * 取指定角色 Typeface：命中内置子集用子集，否则回落系统兜底族。
     *
     * 首屏角色在后台预载未完成期间直接回落兜底，不在主线程阻塞等待；
     * 按需 / 延迟角色首次取用才同步解析（与既有编排一致）。
     */
    fun typefaceFor(role: FontRole): Typeface {
        val src = source ?: return fallbackTypeface(role)
        val result = FontRegistry.cachedResult(role) ?: when (role.strategy) {
            FontLoadStrategy.PRELOAD_SWAP,
            FontLoadStrategy.BLOCKING_TITLE -> return fallbackTypeface(role)
            FontLoadStrategy.LAZY,
            FontLoadStrategy.ON_DEMAND -> FontRegistry.resolve(role, src, handleLoader)
        }
        return when (result) {
            is FontLoadResult.Loaded -> result.handle as? Typeface ?: fallbackTypeface(role)
            is FontLoadResult.MissingAsset -> fallbackTypeface(role)
            is FontLoadResult.RejectedOversize -> {
                AppLog.putDebug(
                    "字体子集超出体积红线被拒：${role.name} ${result.assetName} " +
                        "${result.bytes}B > ${result.budgetBytes}B，回落系统字体",
                )
                fallbackTypeface(role)
            }
            is FontLoadResult.LoadFailed -> {
                AppLog.putDebug(
                    "字体子集加载失败：${role.name} ${result.assetName}，回落系统字体",
                    result.cause,
                )
                fallbackTypeface(role)
            }
        }
    }

    /** 正文宋体（预载；缺失回落系统 serif）。 */
    val bodySerif: Typeface get() = typefaceFor(FontRole.BODY_SERIF)

    /** 标题宋体 SemiBold（预载；缺失回落系统 serif 加粗）。 */
    val titleSerif: Typeface get() = typefaceFor(FontRole.TITLE_SERIF)

    /** 注音小字无衬线（延迟加载；缺失回落系统 sans）。 */
    val labelSans: Typeface get() = typefaceFor(FontRole.LABEL_SANS)

    /** 数字 / 年份等宽数字（按需；缺失回落系统 sans）。 */
    val numberTabular: Typeface get() = typefaceFor(FontRole.NUMBER_TABULAR)

    /** 编号 / ID 等宽（按需；缺失回落系统 monospace）。 */
    val mono: Typeface get() = typefaceFor(FontRole.MONO)

    /** 某角色内置子集是否已成功注入（仅供状态展示 / 测试断言）。 */
    fun isLoaded(role: FontRole): Boolean =
        FontRegistry.cachedResult(role) is FontLoadResult.Loaded

    private fun preload(role: FontRole) {
        val src = source ?: run {
            emitState(
                role,
                FontRoleState.Missing(role.candidateAssets, "font source unavailable"),
            )
            return
        }
        val result = FontRegistry.resolve(role, src, handleLoader)
        emitState(role, result.toState())
    }

    private fun emitState(role: FontRole, state: FontRoleState) {
        _states.update { it + (role to state) }
    }

    internal fun FontLoadResult.toState(): FontRoleState = when (this) {
        is FontLoadResult.Loaded -> FontRoleState.Loaded(handle, assetName, bytes)
        is FontLoadResult.MissingAsset -> FontRoleState.Missing(
            role.candidateAssets,
            "no candidate asset under ${FontRole.ASSET_DIR}",
        )
        is FontLoadResult.RejectedOversize -> FontRoleState.RejectedOversize(
            assetName = assetName,
            bytes = bytes,
            budgetBytes = budgetBytes,
            reason = "subset $bytes B exceeds budget $budgetBytes B",
        )
        is FontLoadResult.LoadFailed -> FontRoleState.Failed(
            assetName = assetName,
            reason = cause.message ?: cause.javaClass.simpleName,
            cause = cause,
        )
    }

    private fun preloadRoles(): List<FontRole> = FontRole.entries.filter {
        it.strategy == FontLoadStrategy.PRELOAD_SWAP ||
            it.strategy == FontLoadStrategy.BLOCKING_TITLE
    }

    /** 测试缝：注入假资产源 / 假句柄构造器与受控 dispatcher，复用同一预载编排。 */
    internal fun setupForTest(
        source: FontAssetSource,
        loader: FontHandleLoader,
        dispatcher: CoroutineDispatcher,
    ) {
        this.source = source
        this.handleLoader = loader
        this.backgroundDispatcher = dispatcher
        _states.update { emptyMap() }
        preloadRoles().forEach { role ->
            _states.update { it + (role to FontRoleState.Pending) }
            scope.launch(dispatcher) { preload(role) }
        }
    }

    /** 测试缝：清挂接与状态，注册表缓存仍由 [FontRegistry.resetForTest] 收口。 */
    internal fun resetForTest() {
        appContext = null
        source = null
        _states.update { emptyMap() }
    }

    private fun fallbackTypeface(role: FontRole): Typeface = when (role.fallback) {
        FontFallbackKind.SERIF -> Typeface.SERIF
        FontFallbackKind.SERIF_BOLD -> Typeface.create(Typeface.SERIF, Typeface.BOLD, false)
        FontFallbackKind.SANS -> Typeface.SANS_SERIF
        FontFallbackKind.SANS_TABULAR -> Typeface.SANS_SERIF
        FontFallbackKind.MONO -> Typeface.MONOSPACE
    }
}
