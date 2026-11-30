package com.adamfoerster.mdhabits.core.designsystem.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.adamfoerster.mdhabits.core.designsystem.theme.Paper

/** Numbered clay circle used for objectives (26dp in onboarding). */
@Composable
fun NumberCircle(number: Int, size: androidx.compose.ui.unit.Dp = 26.dp, fontSize: androidx.compose.ui.unit.TextUnit = 12.sp) {
    Box(
        Modifier.size(size).clip(CircleShape).background(Paper.clay),
        contentAlignment = Alignment.Center,
    ) {
        Text(number.toString(), style = sansStyle(fontSize, Paper.onDark, FontWeight.Bold))
    }
}
