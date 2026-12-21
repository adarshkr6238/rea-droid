package com.example.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import com.example.data.model.CodeLanguage
import com.example.ui.theme.SyntaxColors
import com.example.ui.theme.TextPrimary

object SyntaxHighlighter {

  private val smaliKeywords = setOf(
    "public", "private", "protected", "static", "final", "synthetic", "bridge", "constructor",
    "return-void", "return-object", "return", "invoke-virtual", "invoke-direct", "invoke-static",
    "invoke-interface", "invoke-super", "const-string", "const/4", "const/16", "const",
    "iget-object", "iput-object", "sget-object", "sput-object", "new-instance", "check-cast",
    "move-result-object", "move-result", "if-eqz", "if-nez", "goto", "throw",
  )

  private val javaKeywords = setOf(
    "package", "import", "public", "private", "protected", "class", "interface", "extends",
    "implements", "static", "final", "void", "return", "new", "if", "else", "for", "while",
    "try", "catch", "throw", "throws", "boolean", "int", "long", "float", "double", "null",
    "true", "false", "super", "this", "override",
  )

  fun highlight(code: String, language: CodeLanguage): AnnotatedString {
    if (code.length > 45_000) {
      return AnnotatedString(code)
    }
    return buildAnnotatedString {
      append(code)
      when (language) {
        CodeLanguage.SMALI -> applySmaliHighlighting(code)
        CodeLanguage.JAVA -> applyJavaHighlighting(code)
        CodeLanguage.XML -> applyXmlHighlighting(code)
        CodeLanguage.TEXT -> Unit
      }
    }
  }

  private fun AnnotatedString.Builder.applySmaliHighlighting(text: String) {
    // Comments (# ...)
    Regex("""#.*$""", RegexOption.MULTILINE).findAll(text).forEach {
      addStyle(SpanStyle(color = SyntaxColors.Comment), it.range.first, it.range.last + 1)
    }
    // Directives (.method, .locals, .class, etc.)
    Regex("""\.[a-zA-Z0-9_-]+""").findAll(text).forEach {
      addStyle(SpanStyle(color = SyntaxColors.Directive, fontWeight = FontWeight.Medium), it.range.first, it.range.last + 1)
    }
    // Type descriptors (Landroid/os/Bundle;)
    Regex("""L[a-zA-Z0-9_/$]+;""").findAll(text).forEach {
      addStyle(SpanStyle(color = SyntaxColors.TypeOrClass), it.range.first, it.range.last + 1)
    }
    // Registers (v0, p1)
    Regex("""\b[vp]\d+\b""").findAll(text).forEach {
      addStyle(SpanStyle(color = SyntaxColors.RegisterOrVar), it.range.first, it.range.last + 1)
    }
    // Keywords/Opcodes
    Regex("""\b[a-z][a-z0-9/-]+\b""").findAll(text).forEach {
      if (it.value in smaliKeywords) {
        addStyle(SpanStyle(color = SyntaxColors.Keyword, fontWeight = FontWeight.Medium), it.range.first, it.range.last + 1)
      }
    }
    // Strings
    Regex(""""([^"\\]|\\.)*"""").findAll(text).forEach {
      addStyle(SpanStyle(color = SyntaxColors.StringLiteral), it.range.first, it.range.last + 1)
    }
  }

  private fun AnnotatedString.Builder.applyJavaHighlighting(text: String) {
    Regex("""\b[A-Za-z_][A-Za-z0-9_]*\b""").findAll(text).forEach {
      if (it.value in javaKeywords) {
        addStyle(SpanStyle(color = SyntaxColors.Keyword, fontWeight = FontWeight.Medium), it.range.first, it.range.last + 1)
      }
    }
    Regex("""@[A-Za-z_][A-Za-z0-9_]*""").findAll(text).forEach {
      addStyle(SpanStyle(color = SyntaxColors.Directive), it.range.first, it.range.last + 1)
    }
    Regex("""\b0x[0-9a-fA-F]+\b|\b\d+[fFlL]?\b""").findAll(text).forEach {
      addStyle(SpanStyle(color = SyntaxColors.NumberOrHex), it.range.first, it.range.last + 1)
    }
    Regex(""""([^"\\]|\\.)*"""").findAll(text).forEach {
      addStyle(SpanStyle(color = SyntaxColors.StringLiteral), it.range.first, it.range.last + 1)
    }
    Regex("""//.*$|/\*[\s\S]*?\*/""", RegexOption.MULTILINE).findAll(text).forEach {
      addStyle(SpanStyle(color = SyntaxColors.Comment), it.range.first, it.range.last + 1)
    }
  }

  private fun AnnotatedString.Builder.applyXmlHighlighting(text: String) {
    Regex("""</?[a-zA-Z0-9:_-]+|/?>""").findAll(text).forEach {
      addStyle(SpanStyle(color = SyntaxColors.XmlTag, fontWeight = FontWeight.Medium), it.range.first, it.range.last + 1)
    }
    Regex("""\b[a-zA-Z0-9:_-]+(?=\s*=)""").findAll(text).forEach {
      addStyle(SpanStyle(color = SyntaxColors.XmlAttr), it.range.first, it.range.last + 1)
    }
    Regex(""""[^"]*"""").findAll(text).forEach {
      addStyle(SpanStyle(color = SyntaxColors.StringLiteral), it.range.first, it.range.last + 1)
    }
    Regex("""<!--[\s\S]*?-->""").findAll(text).forEach {
      addStyle(SpanStyle(color = SyntaxColors.Comment), it.range.first, it.range.last + 1)
    }
  }

  fun lineColorFallback(): Color = TextPrimary
}
