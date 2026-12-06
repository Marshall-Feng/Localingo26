package com.localingo.ui.theme

// ui/theme/AppText.kt
//
// Theme plumbing: how Compose reads the XML themes; treat as a black box. A page never needs to open ui/theme/: it
// reads its text styles with rememberAppText(), a color with colorResource(R.color.<name>), and draws with the
// parts of ui/ (ClayKey, Card, Chip, ...). Every color, font and shape itself lives in res/values/theme_*.xml.
//
// What this file does: it gives Compose the app's text styles: the nine styles of res/values/type.xml, read from the
// page's theme. So a line has the theme's font, size, line height, weight, letter spacing and color, in all five
// themes, and follows the phone's text size. It also says whether the theme writes key labels in capitals (Comic).
//
// How it fits: a part calls rememberAppText() and gives BasicText one of its styles, for example
// BasicText(text = line, style = text.body). A part may change a style's color with copy, but never its weight: the
// font is given to Compose already at its weight. For bold text a part uses a bold style of this file (bodyBold,
// smallBold, captionBold).

import android.content.Context
import android.content.res.Configuration
import android.content.res.TypedArray
import android.graphics.Typeface
import android.util.TypedValue
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.localingo.R
import java.util.Locale

/**
 * One Compose text style for each text style of type.xml, the bold versions the parts use, and whether key labels are
 * written in capitals ([buttonAllCaps], from the theme).
 */
class AppTextStyles(
    val big: TextStyle,
    val question: TextStyle,
    val title: TextStyle,
    val phrase: TextStyle,
    val cardTitle: TextStyle,
    val body: TextStyle,
    val bodySoft: TextStyle,
    val small: TextStyle,
    val smallSoft: TextStyle,
    val caption: TextStyle,
    val button: TextStyle,
    val bodyBold: TextStyle,
    val smallBold: TextStyle,
    val captionBold: TextStyle,
    val buttonAllCaps: Boolean,
)

/** The app's text styles in the page's theme, read once and kept until the theme or the phone's settings change. */
@Composable
fun rememberAppText(): AppTextStyles {
    val context: Context = LocalContext.current
    val configuration: Configuration = LocalConfiguration.current
    val styles: AppTextStyles = remember(context, configuration) {
        readAppText(context)
    }
    return styles
}

/**
 * The words of a key as the theme writes them: [words] in capitals when the theme asks for it ([styles], Comic),
 * else unchanged.
 */
fun keyWords(words: String, styles: AppTextStyles): String {
    if (styles.buttonAllCaps) {
        return words.uppercase(Locale.getDefault())
    }
    return words
}

// Reads every style of type.xml with [context]'s theme.
private fun readAppText(context: Context): AppTextStyles {
    return AppTextStyles(
        big = readTextStyle(context, R.style.Text_Big, bold = false),
        question = readTextStyle(context, R.style.Text_Question, bold = false),
        title = readTextStyle(context, R.style.Text_Title, bold = false),
        phrase = readTextStyle(context, R.style.Text_Phrase, bold = false),
        cardTitle = readTextStyle(context, R.style.Text_CardTitle, bold = false),
        body = readTextStyle(context, R.style.Text_Body, bold = false),
        bodySoft = readTextStyle(context, R.style.Text_Body_Soft, bold = false),
        small = readTextStyle(context, R.style.Text_Small, bold = false),
        smallSoft = readTextStyle(context, R.style.Text_Small_Soft, bold = false),
        caption = readTextStyle(context, R.style.Text_Caption, bold = false),
        button = readTextStyle(context, R.style.Text_Button, bold = false),
        bodyBold = readTextStyle(context, R.style.Text_Body, bold = true),
        smallBold = readTextStyle(context, R.style.Text_Small, bold = true),
        captionBold = readTextStyle(context, R.style.Text_Caption, bold = true),
        buttonAllCaps = readThemeBoolean(context, R.attr.buttonAllCaps),
    )
}

// The Compose text style of the Android text style [styleId] (a style of type.xml), read with [context]'s theme: its
// font, size, line height, color, weight and letter spacing; with [bold] true, in bold whatever the style's own weight.
private fun readTextStyle(context: Context, styleId: Int, bold: Boolean): TextStyle {
    val fontSize: TextUnit = readSp(context, styleId, android.R.attr.textSize)
    val lineHeight: TextUnit = readSp(context, styleId, android.R.attr.lineHeight)
    val color: Color = readColor(context, styleId)
    var fontWeight: FontWeight = readFontWeight(context, styleId)
    if (bold) {
        fontWeight = FontWeight.Bold
    }
    val fontFamily: FontFamily? = readFontFamily(context, styleId, fontWeight)
    val letterSpacing: TextUnit = readLetterSpacing(context, styleId)
    return TextStyle(
        color = color,
        fontSize = fontSize,
        fontWeight = fontWeight,
        fontFamily = fontFamily,
        letterSpacing = letterSpacing,
        lineHeight = lineHeight,
    )
}

// Opens the one [attribute] of the style [styleId], resolved through [context]'s theme (a ?attr/... value is looked
// up there). The caller must recycle the array it gets back.
private fun openAttribute(context: Context, styleId: Int, attribute: Int): TypedArray {
    val wanted: IntArray = intArrayOf(attribute)
    return context.obtainStyledAttributes(styleId, wanted)
}

// A size of the style (the text size or the line height), in sp as dimens.xml writes it ("16sp"), so the phone's text
// size scales it. TextUnit.Unspecified when the style has no such size.
private fun readSp(context: Context, styleId: Int, attribute: Int): TextUnit {
    val array: TypedArray = openAttribute(context, styleId, attribute)
    var size: TextUnit = TextUnit.Unspecified
    // peekValue gives the value as written, with its unit, instead of pixels.
    val value: TypedValue? = array.peekValue(0)
    if (value != null && value.type == TypedValue.TYPE_DIMENSION) {
        size = TypedValue.complexToFloat(value.data).sp
    }
    array.recycle()
    return size
}

// The style's text color. A color of the app is a selector that names a theme attribute; the theme resolves it, and
// its color for the plain state is used. Black when the style names none (every style of type.xml names one).
private fun readColor(context: Context, styleId: Int): Color {
    val array: TypedArray = openAttribute(context, styleId, android.R.attr.textColor)
    val argb: Int = array.getColor(0, android.graphics.Color.BLACK)
    array.recycle()
    return Color(argb)
}

// The style's font (a font of the theme, such as ?attr/fontBody) at [weight], or null for the phone's default font.
private fun readFontFamily(context: Context, styleId: Int, weight: FontWeight): FontFamily? {
    val array: TypedArray = openAttribute(context, styleId, android.R.attr.fontFamily)
    val typeface: Typeface? = array.getFont(0)
    array.recycle()
    if (typeface == null) {
        return null
    }
    // Compose draws a typeface it is given as it is, so the face of the font's family at this weight is chosen here
    // (Barlow's bold file for bold; a Chinese letter comes from the phone's own Chinese font at the same weight).
    val atWeight: Typeface = Typeface.create(typeface, weight.weight, false)
    return FontFamily(androidx.compose.ui.text.font.Typeface(atWeight))
}

// The style's weight: textFontWeight when the style sets it (Text.Big: 900), else bold for textStyle bold, else normal.
private fun readFontWeight(context: Context, styleId: Int): FontWeight {
    val weightArray: TypedArray = openAttribute(context, styleId, android.R.attr.textFontWeight)
    // -1 stands for "not set".
    val weight: Int = weightArray.getInt(0, -1)
    weightArray.recycle()
    if (weight > 0) {
        return FontWeight(weight)
    }
    val styleArray: TypedArray = openAttribute(context, styleId, android.R.attr.textStyle)
    val textStyle: Int = styleArray.getInt(0, Typeface.NORMAL)
    styleArray.recycle()
    // textStyle is a set of bits (bold 1, italic 2): "and" keeps the bold bit. Only bold is used by the app's styles.
    if ((textStyle and Typeface.BOLD) != 0) {
        return FontWeight.Bold
    }
    return FontWeight.Normal
}

// The style's letter spacing, in em as Android writes it (a share of the text size: -0.01 is 1 percent tighter).
private fun readLetterSpacing(context: Context, styleId: Int): TextUnit {
    val array: TypedArray = openAttribute(context, styleId, android.R.attr.letterSpacing)
    val spacing: Float = array.getFloat(0, 0f)
    array.recycle()
    return spacing.em
}
