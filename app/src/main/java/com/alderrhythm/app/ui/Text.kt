package com.alderrhythm.app.ui

import androidx.compose.material3.LocalTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.material3.Text as MaterialText
import com.alderrhythm.app.i18n.tr

/**
 * Every text in this package goes through here, so it is shown in the chosen language.
 * Pass [translate] = false for text the user typed, which must stay exactly as written.
 * Files here must not import Material's own Text, which would stay in English.
 */
@Composable
internal fun Text(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    fontSize: TextUnit = TextUnit.Unspecified,
    fontWeight: FontWeight? = null,
    textDecoration: TextDecoration? = null,
    textAlign: TextAlign? = null,
    overflow: TextOverflow = TextOverflow.Clip,
    maxLines: Int = Int.MAX_VALUE,
    style: TextStyle = LocalTextStyle.current,
    translate: Boolean = true,
) {
    MaterialText(
        if (translate) tr(text) else text, modifier, color = color, fontSize = fontSize, fontWeight = fontWeight,
        textDecoration = textDecoration, textAlign = textAlign, overflow = overflow, maxLines = maxLines,
        style = style,
    )
}
