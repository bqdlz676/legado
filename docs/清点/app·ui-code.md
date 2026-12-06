# app / ui/code 类清单（机检）

类 12 个，跨文件 11 个，其中简单类名在他处另有同名 1 个。

- `CodeEditActivity` class，`ui/code/CodeEditActivity.kt:65`，文件 1052 行
- `CodeEditViewModel` class，`ui/code/CodeEditViewModel.kt:29`，文件 296 行
- `CodeTextActions` internal class，`ui/code/CodeTextActions.kt:25`，文件 193 行 —— Long presses use Android actions; ordinary selection keeps Sora's tool
- `CodeTextTransfer` object，`ui/code/CodeTextTransfer.kt:8`，文件 31 行 —— Keeps large editor drafts out of Activity IntentBundle transactions. *
- `CurlAnalyzeUrlConverter` object，`ui/code/CurlAnalyzeUrlConverter.kt:13`，文件 637 行 —— Converts shared request fields using POSIX shell syntax; runtime defau
- `CurlAnalyzeUrlDialog` class，`ui/code/CurlAnalyzeUrlDialog.kt:19`，文件 173 行
- `RuntimeObjectCompletionLanguage` internal class，`ui/code/RuntimeObjectCompletionLanguage.kt:14`，文件 266 行
- `SafeEditorContent` internal data class，`ui/code/SafeEditorResultCodec.kt:6`，文件 66 行
- `SafeEditorResultCodec` internal object，`ui/code/SafeEditorResultCodec.kt:41`，文件 66 行
- `TextMateColorScheme2` class，`ui/code/TextMateColorScheme2.kt:8`，文件 40 行
- `ChangeThemeDialog` class，`ui/code/config/ChangeThemeDialog.kt:21`，文件 106 行
- `SettingsDialog` class，`ui/code/config/SettingsDialog.kt:24`，文件 112 行 ⚠同名2处
