package com.valterc.ki2.karoo.datatypes.views

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceModifier
import androidx.glance.LocalContext
import androidx.glance.appwidget.background
import androidx.glance.color.ColorProvider
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.padding
import androidx.glance.preview.ExperimentalGlancePreviewApi
import androidx.glance.preview.Preview
import androidx.glance.text.FontFamily
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.valterc.ki2.R
import io.hammerhead.karooext.models.ViewConfig

@OptIn(ExperimentalGlancePreviewApi::class)
@Preview(widthDp = 100, heightDp = 50)
@Composable
fun Waiting(
    dataAlignment: ViewConfig.Alignment = ViewConfig.Alignment.RIGHT,
    fontSize: Int = 20,
    transparentBackground: Boolean = false
) {
    Box(
        modifier = GlanceModifier
            .fillMaxSize()
            .padding(5.dp, 0.dp),
        contentAlignment = Alignment(
            vertical = Alignment.Vertical.CenterVertically,
            horizontal = when (dataAlignment) {
                ViewConfig.Alignment.LEFT -> Alignment.Horizontal.Start
                ViewConfig.Alignment.CENTER,
                ViewConfig.Alignment.RIGHT,
                    -> Alignment.Horizontal.End
            },
        ),
    ) {
        Text(
            text = LocalContext.current.getString(R.string.text_short_waiting_for_data),
            style = TextStyle(
                ColorProvider(Color.Black, Color.White),
                fontSize = fontSize.sp,
                fontFamily = FontFamily.SansSerif
            ),
            modifier = if (transparentBackground) GlanceModifier else
                GlanceModifier.background(Color.White, Color.Black)
        )
    }
}