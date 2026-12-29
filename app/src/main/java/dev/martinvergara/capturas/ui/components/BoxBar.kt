package dev.martinvergara.capturas.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.martinvergara.capturas.R
import dev.martinvergara.capturas.ui.theme.insideBox

/** The box: the solid block at the bottom of every screen where all the main actions live. */
@Composable
fun BoxBar(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    MaterialTheme(colorScheme = MaterialTheme.colorScheme.insideBox()) {
        Surface(modifier.fillMaxWidth(), shape = RectangleShape) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Column(Modifier.widthIn(max = 640.dp).fillMaxWidth().navigationBarsPadding(), content = content)
            }
        }
    }
}

/** The box of a screen opened over another: Back on the side of the thumb, then what the screen does. */
@Composable
fun BackBox(onBack: () -> Unit, actions: @Composable RowScope.() -> Unit = {}) = BoxBar {
    HandRow(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        IconButton(onClick = onBack, modifier = Modifier.size(56.dp)) {
            Icon(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.back))
        }
        actions()
    }
}

@Composable
fun SolidButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null, enabled: Boolean = true) =
    Button(onClick, modifier.heightIn(min = 56.dp), enabled, shape = MaterialTheme.shapes.small) { ButtonContent(text, icon) }

@Composable
fun LineButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null, enabled: Boolean = true) =
    OutlinedButton(onClick, modifier.heightIn(min = 52.dp), enabled, shape = MaterialTheme.shapes.small) { ButtonContent(text, icon) }

@Composable
private fun ButtonContent(text: String, icon: ImageVector?) {
    if (icon != null) Icon(icon, null, Modifier.padding(end = 8.dp).size(20.dp))
    Text(text, textAlign = TextAlign.Center)
}
