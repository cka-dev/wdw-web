package net.winedownwednesday.web.composables

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import org.jetbrains.compose.resources.Font
import wdw_web.composeapp.generated.resources.CormorantGaramond_Bold
import wdw_web.composeapp.generated.resources.CormorantGaramond_Regular
import wdw_web.composeapp.generated.resources.Res

@Composable
fun displayFontFamily(): FontFamily {
    val regular = Font(Res.font.CormorantGaramond_Regular, weight = FontWeight.Normal)
    val bold = Font(Res.font.CormorantGaramond_Bold, weight = FontWeight.Bold)
    return remember(regular, bold) { FontFamily(regular, bold) }
}
