@file:Suppress("unused")

package io.legado.app.ui.widget.code

import io.legado.app.R
import splitties.init.appCtx
import splitties.resources.color
import java.util.regex.Pattern

val legadoPattern: Pattern = Pattern.compile("\\|\\||&&|%%|@js:|@Json:|@css:|@@|@XPath:|@webjs:")
val jsonPattern: Pattern = Pattern.compile("\"[A-Za-z0-9]*?\"\\:|\"|\\{|\\}|\\[|\\]")
val wrapPattern: Pattern = Pattern.compile("\\\\n")
val operationPattern: Pattern =
    Pattern.compile(":|==|>|<|!=|>=|<=|->|=|%|-|-=|%=|\\+|\\-|\\-=|\\+=|\\^|\\&|\\|::|\\?|\\*")
val jsPattern: Pattern = Pattern.compile(
    "\\b(?:var|let|const|function|return|if|else|for|while|do|break|continue|switch|case|default|" +
        "try|catch|finally|throw|new|delete|typeof|instanceof|in|of|void|this|true|false|null|undefined)\\b"
)

fun CodeView.addLegadoPattern() {
    addSyntaxPattern(legadoPattern, appCtx.color(R.color.legacy_syntax_keyword))
}

fun CodeView.addJsonPattern() {
    addSyntaxPattern(jsonPattern, appCtx.color(R.color.legacy_syntax_string))
}

fun CodeView.addJsPattern() {
    addSyntaxPattern(wrapPattern, appCtx.color(R.color.legacy_syntax_number))
    addSyntaxPattern(operationPattern, appCtx.color(R.color.legacy_syntax_keyword))
    addSyntaxPattern(jsPattern, appCtx.color(R.color.legacy_syntax_js))
}

