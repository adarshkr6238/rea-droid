package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// Dark Slate IDE Workbench Palette
val DeepSlate = Color(0xFF0B0F17)
val ObsidianInk = Color(0xFF080C12)
val MidnightSlate = Color(0xFF131A26)
val RaisedSlate = Color(0xFF1A2332)
val SlateHover = Color(0xFF212C3F)
val SlateBorder = Color(0xFF232E42)
val SlateBorderBright = Color(0xFF33415C)

// Text Hierarchy
val TextPrimary = Color(0xFFE6EDF7)
val TextSecondary = Color(0xFF94A3B8)
val TextMuted = Color(0xFF64748B)

// Primary & Semantic Accents
val ElectricCyan = Color(0xFF38BDF8)
val ElectricCyanDim = Color(0xFF0EA5E9)
val CyanContainer = Color(0xFF112A3E)

val SoftViolet = Color(0xFFA78BFA)
val VioletContainer = Color(0xFF241B42)

val EmeraldSignal = Color(0xFF34D399)
val EmeraldContainer = Color(0xFF0E2B23)

val AmberSignal = Color(0xFFFBBF24)
val AmberContainer = Color(0xFF2E230E)

val CoralError = Color(0xFFF87171)
val CoralContainer = Color(0xFF361519)

// Syntax Highlighting Tokens (Java, Smali, XML, Logcat)
object SyntaxColors {
  val Keyword = Color(0xFF38BDF8)      // .method, public, class, invoke-*
  val Directive = Color(0xFFA78BFA)    // .locals, .registers, .line, @Override
  val StringLiteral = Color(0xFF34D399)// "strings"
  val RegisterOrVar = Color(0xFFFBBF24)// v0, p0, this
  val NumberOrHex = Color(0xFFFB923C)  // 0x1, 42
  val Comment = Color(0xFF64748B)      // # comment, // comment
  val TypeOrClass = Color(0xFF7DD3FC)  // Ljava/lang/String;
  val XmlTag = Color(0xFF60A5FA)
  val XmlAttr = Color(0xFFC084FC)
}
