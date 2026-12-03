@file:OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)

package org.samillimed.app.ui.theme

import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import org.samillimed.app.R

/** One weight of a variable font file. Phones older than Android 8 show the font's default weight. */
private fun variable(res: Int, weight: Int) = Font(
    resId = res,
    weight = FontWeight(weight),
    style = FontStyle.Normal,
    variationSettings = FontVariation.Settings(FontVariation.weight(weight)),
)

/** Handwriting. Headings only, never body text, buttons or numbers. */
val NotebookHand = FontFamily(
    variable(R.font.caveat_variable, 500),
    variable(R.font.caveat_variable, 700),
)

/** Sentences and figures. */
val NotebookSerif = FontFamily(
    variable(R.font.literata_variable, 400),
    variable(R.font.literata_variable, 600),
    variable(R.font.literata_variable, 700),
)

/** Labels, stamps and receipt lines. */
val NotebookMono = FontFamily(
    Font(R.font.plexmono_regular, FontWeight.Normal),
    Font(R.font.plexmono_semibold, FontWeight.SemiBold),
)
