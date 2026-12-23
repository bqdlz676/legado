package io.legado.app.core.share.target

import io.legado.app.core.share.content.ShareKind

/**
 * 分享去向目标：相册 / 剪贴板 / 文件 / 第三方 四类，各带支持的内容形态集合。
 *
 * 为什么归 core：目标与形态的支持关系是纯口径枚举，不碰系统分享面板 / 存储 / 网络；
 * 本件不读时钟、不读全局状态，不 import `android.*` 与 `io.legado.app.ui.*`
 * （纯度闸 `data_scripts/check-core-purity.py` 机械判红）。系统 Intent、相册写入、
 * 剪贴板服务归接线层，本件只列目标口径与形态白名单。
 *
 * 〔口径冻结〕
 * - 四类互斥：一条分享记录只归一个目标；可用性判定（含长度闸）在 [TargetEnable]，
 *   本枚举不判可用 / 不可用。
 * - [supports] 为形态白名单：不在白名单的形态交 [TargetEnable] 落 `KIND_UNSUPPORTED`。
 * - 枚举顺序即分享面板建议顺序；新增目标只追加，禁插序，避免旧配置口径错位。
 */
enum class ShareTarget(
    /** 目标人话标签；接线层可直接展示，本件不做国际化。 */
    val label: String,
    /** 支持的内容形态白名单；判定只读本集合。 */
    val supports: Set<ShareKind>,
) {

    /** 相册：承接长图 / 九宫格两类图片形态；纯文本与卡片不入相册。 */
    Album("相册", setOf(ShareKind.LongImage, ShareKind.Grid)),

    /** 剪贴板：承接纯文本 / 卡片两类文字形态；长图 / 九宫格不入剪贴板。 */
    Clipboard("剪贴板", setOf(ShareKind.PlainText, ShareKind.Card)),

    /** 文件：四类形态均可落文件；长度闸由 [TargetEnable] 按文件通道口径另判。 */
    File("文件", ShareKind.entries.toSet()),

    /** 第三方：四类形态均可走第三方分享；超长受第三方通道长度闸约束。 */
    ThirdParty("第三方", ShareKind.entries.toSet()),
}
