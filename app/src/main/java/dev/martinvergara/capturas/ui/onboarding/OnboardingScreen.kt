package dev.martinvergara.capturas.ui.onboarding

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.HourglassBottom
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.martinvergara.capturas.R
import dev.martinvergara.capturas.ui.components.TabPage
import dev.martinvergara.capturas.work.Jobs
import kotlinx.coroutines.delay

/** First screen until the app can read screenshots: what it does, then one button for access. */
@Composable
fun OnboardingScreen(onGranted: () -> Unit) {
    val context = LocalContext.current
    var denied by remember { mutableStateOf(false) }
    val permissions = buildList {
        add(if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_IMAGES else Manifest.permission.READ_EXTERNAL_STORAGE)
        if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
    }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if (Jobs.hasMediaAccess(context)) onGranted() else denied = true
    }

    TabPage(stringResource(R.string.welcome_title)) {
        Text(
            stringResource(R.string.welcome_body),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.fillMaxWidth(),
        )
        Feature(0, Icons.Outlined.Search, R.string.welcome_search)
        Feature(1, Icons.Outlined.AutoAwesome, R.string.welcome_sort)
        Feature(2, Icons.Outlined.HourglassBottom, R.string.welcome_temporary)
        Feature(3, Icons.Outlined.Lock, R.string.welcome_private)
        if (denied) {
            Text(
                stringResource(if (Jobs.hasPartialAccessOnly(context)) R.string.welcome_partial else R.string.welcome_denied),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        Button(
            onClick = {
                if (denied) {
                    // After a "don't ask again" the system dialog won't show: app settings instead
                    context.startActivity(
                        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)),
                    )
                } else {
                    launcher.launch(permissions.toTypedArray())
                }
            },
            modifier = Modifier.fillMaxWidth().height(56.dp).navigationBarsPadding(),
        ) {
            Text(stringResource(if (denied) R.string.welcome_open_settings else R.string.welcome_grant))
        }
    }
}

@Composable
private fun Feature(index: Int, icon: ImageVector, text: Int) {
    val appear = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        delay(120L + index * 90L)
        appear.animateTo(1f, tween(380, easing = FastOutSlowInEasing))
    }
    Row(
        Modifier.fillMaxWidth().graphicsLayer {
            alpha = appear.value
            translationX = (1f - appear.value) * 40.dp.toPx()
        },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Box(
            Modifier.size(48.dp).clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
        }
        Column { Text(stringResource(text), style = MaterialTheme.typography.bodyLarge) }
    }
}
