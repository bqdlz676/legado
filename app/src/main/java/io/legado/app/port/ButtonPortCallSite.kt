package io.legado.app.port

/**
 * [ButtonPort] 调用方改造点登记（FU-201）。
 *
 * 〔口径〕本件只登记「哪些既有调用点将来把直连 InkButton 换成认 [ButtonPort] 接口」；
 * R3 约束：本单不改既有文件调用行，改造由后续接线单逐点落实。验收口径（R4）：改造后
 * 调用方目录 grep 不到实现类名（测试与 Adapter 自身除外）。
 *
 * 〔清单来源〕2026-12-05 基线 `grep -rln "InkButton(" app/src/main --include=*.kt`，
 * 排除实现件自身 `ui/components/InkButton.kt`；条目路径相对仓库根。
 */
object ButtonPortCallSite {

    /**
     * 一处待改造调用点。
     *
     * @param file 既有源文件相对仓库路径
     * @param entry 入口 / 按钮用途标识（对话标识，不做业务解释）
     */
    data class CallSite(val file: String, val entry: String)

    /** 既有 InkButton 调用点清单（45 处）；现状均为直连 InkButton 主重载。 */
    val sites: List<CallSite> = listOf(
        CallSite("app/src/main/java/io/legado/app/ui/about/AppLogDialog.kt", "应用日志弹窗按钮"),
        CallSite("app/src/main/java/io/legado/app/ui/about/CrashLogsDialog.kt", "崩溃日志弹窗按钮"),
        CallSite("app/src/main/java/io/legado/app/ui/about/ReadRecordActivity.kt", "阅读记录页按钮"),
        CallSite("app/src/main/java/io/legado/app/ui/about/ReadRecordEditDialog.kt", "记录编辑弹窗按钮"),
        CallSite("app/src/main/java/io/legado/app/ui/about/UpdateDialog.kt", "更新提示弹窗按钮"),
        CallSite("app/src/main/java/io/legado/app/ui/association/AddToBookshelfDialog.kt", "加入书架弹窗按钮"),
        CallSite("app/src/main/java/io/legado/app/ui/association/AssociationImportHost.kt", "关联导入宿主按钮"),
        CallSite("app/src/main/java/io/legado/app/ui/association/FileAssociationActivity.kt", "文件关联页按钮"),
        CallSite("app/src/main/java/io/legado/app/ui/association/ImportDataDialog.kt", "数据导入弹窗按钮"),
        CallSite("app/src/main/java/io/legado/app/ui/association/OnLineImportActivity.kt", "在线导入页按钮"),
        CallSite("app/src/main/java/io/legado/app/ui/association/OpenUrlConfirmDialog.kt", "打开链接确认按钮"),
        CallSite("app/src/main/java/io/legado/app/ui/association/VerificationCodeDialog.kt", "验证码弹窗按钮"),
        CallSite("app/src/main/java/io/legado/app/ui/autoTask/AutoTaskEditScreen.kt", "自动任务编辑按钮"),
        CallSite("app/src/main/java/io/legado/app/ui/autoTask/AutoTaskScreen.kt", "自动任务列表按钮"),
        CallSite("app/src/main/java/io/legado/app/ui/autoTask/ImportAutoTaskDialog.kt", "导入任务弹窗按钮"),
        CallSite("app/src/main/java/io/legado/app/ui/book/read/HighlightNoteDialog.kt", "划线批注弹窗按钮"),
        CallSite("app/src/main/java/io/legado/app/ui/book/read/ShadowEditDialog.kt", "阴影编辑弹窗按钮"),
        CallSite("app/src/main/java/io/legado/app/ui/book/read/UnderlineEditDialog.kt", "下划线编辑弹窗按钮"),
        CallSite("app/src/main/java/io/legado/app/ui/book/read/ink/InkContentEditFooter.kt", "内容编辑底栏按钮"),
        CallSite("app/src/main/java/io/legado/app/ui/book/read/ink/InkContentEditInputs.kt", "内容编辑输入区按钮"),
        CallSite("app/src/main/java/io/legado/app/ui/book/read/ink/InkContentEditSheet.kt", "内容编辑 Sheet 按钮"),
        CallSite("app/src/main/java/io/legado/app/ui/book/source/edit/BookSourceEditActivity.kt", "书源编辑页按钮"),
        CallSite("app/src/main/java/io/legado/app/ui/book/source/edit/SourceEditScreen.kt", "源编辑屏按钮"),
        CallSite("app/src/main/java/io/legado/app/ui/book/source/manage/SourceManageScreen.kt", "源管理屏按钮"),
        CallSite("app/src/main/java/io/legado/app/ui/book/source/manage/SourceManageSheets.kt", "源管理 Sheet 按钮"),
        CallSite("app/src/main/java/io/legado/app/ui/components/HandleFileSheet.kt", "文件处理 Sheet 按钮"),
        CallSite("app/src/main/java/io/legado/app/ui/components/InkEmptyState.kt", "空态行动按钮"),
        CallSite("app/src/main/java/io/legado/app/ui/config/BottomBarSkinActivity.kt", "底栏皮肤页按钮"),
        CallSite("app/src/main/java/io/legado/app/ui/config/BottomBarSkinAssignActivity.kt", "皮肤分配页按钮"),
        CallSite("app/src/main/java/io/legado/app/ui/config/CheckSourceConfig.kt", "源校验配置按钮"),
        CallSite("app/src/main/java/io/legado/app/ui/config/CoverRuleConfigDialog.kt", "封面规则弹窗按钮"),
        CallSite("app/src/main/java/io/legado/app/ui/config/DirectLinkUploadConfig.kt", "直链上传配置按钮"),
        CallSite("app/src/main/java/io/legado/app/ui/config/ThemeListDialog.kt", "主题列表弹窗按钮"),
        CallSite("app/src/main/java/io/legado/app/ui/config/sections/BackupSection.kt", "备份分区按钮"),
        CallSite("app/src/main/java/io/legado/app/ui/config/sections/ThemeSection.kt", "主题分区按钮"),
        CallSite("app/src/main/java/io/legado/app/ui/config/sections/WelcomeSection.kt", "欢迎分区按钮"),
        CallSite("app/src/main/java/io/legado/app/ui/config/settings/SettingSheets.kt", "设置 Sheet 按钮"),
        CallSite("app/src/main/java/io/legado/app/ui/dict/DictDialog.kt", "词典弹窗按钮"),
        CallSite("app/src/main/java/io/legado/app/ui/dict/DictRichContent.kt", "词典富内容按钮"),
        CallSite("app/src/main/java/io/legado/app/ui/dict/rule/DictRuleScreen.kt", "词典规则屏按钮"),
        CallSite("app/src/main/java/io/legado/app/ui/file/FileManageScreen.kt", "文件管理屏按钮"),
        CallSite("app/src/main/java/io/legado/app/ui/file/FilePickerDialog.kt", "文件选择弹窗按钮"),
        CallSite("app/src/main/java/io/legado/app/ui/main/bookshelf/BookshelfScreen.kt", "书架屏按钮"),
        CallSite("app/src/main/java/io/legado/app/ui/replace/ReplaceRuleScreen.kt", "替换规则屏按钮"),
        CallSite("app/src/main/java/io/legado/app/ui/replace/edit/ReplaceEditScreen.kt", "替换编辑屏按钮"),
    )
}
