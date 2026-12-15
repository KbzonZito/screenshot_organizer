package dev.martinvergara.capturas.ui.temporary

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.HourglassEmpty
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import dev.martinvergara.capturas.R
import dev.martinvergara.capturas.ui.components.EmptyState
import dev.martinvergara.capturas.ui.components.TabPage

@Composable
fun TemporaryScreen() {
    TabPage(stringResource(R.string.temporary_title)) {
        EmptyState(
            icon = Icons.Outlined.HourglassEmpty,
            title = stringResource(R.string.temporary_empty_title),
            body = stringResource(R.string.temporary_empty_body),
        )
    }
}
