package com.stopscroll.app

import androidx.compose.foundation.Image
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.layout.size

/**
 * Logo de l'app = l'image res/drawable-nodpi/logo.png.
 * Remplace ce fichier PNG pour changer le logo (app, icône, notifications).
 */
@Composable
fun StopScrollLogo(logoSize: Dp, modifier: Modifier = Modifier) {
    Image(
        painter = painterResource(R.drawable.logo),
        contentDescription = "StopScroll",
        contentScale = ContentScale.Crop,
        modifier = modifier
            .size(logoSize)
            .clip(RoundedCornerShape(logoSize * 0.22f))
    )
}
