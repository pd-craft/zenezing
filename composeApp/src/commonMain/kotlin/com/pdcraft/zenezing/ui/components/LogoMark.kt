package com.pdcraft.zenezing.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import com.pdcraft.zenezing.ui.resources.Res
import com.pdcraft.zenezing.ui.resources.logo
import com.pdcraft.zenezing.ui.resources.logo_background
import com.pdcraft.zenezing.ui.theme.AppTheme
import org.jetbrains.compose.resources.painterResource

/**
 * The mark's square in parts of the circle, as a round launcher icon shows it: 52.4 dp of the layer's visible 72 dp. Second site:
 * the inset in androidApp's `res/drawable/ic_launcher_foreground.xml`.
 */
private const val LOGO_SHARE_OF_CIRCLE = 0.728f

/** The logo in its own colours on its ground cut to a circle, at the About logo size; [description] names it, null when decorative. */
@Composable
internal fun LogoMark(description: String?, modifier: Modifier = Modifier) {
    Box(modifier.size(AppTheme.values.sizes.aboutLogo).clip(CircleShape), contentAlignment = Alignment.Center) {
        Image(painterResource(Res.drawable.logo_background), contentDescription = null, modifier = Modifier.fillMaxSize())
        Image(painterResource(Res.drawable.logo), contentDescription = description, modifier = Modifier.fillMaxSize(LOGO_SHARE_OF_CIRCLE))
    }
}
