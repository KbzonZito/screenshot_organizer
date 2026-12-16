package dev.martinvergara.capturas.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.martinvergara.capturas.Graph
import dev.martinvergara.capturas.R
import dev.martinvergara.capturas.index.CustomCategory
import dev.martinvergara.capturas.model.CategoryIcon
import dev.martinvergara.capturas.model.CategoryKey
import dev.martinvergara.capturas.model.allCategories
import kotlinx.coroutines.launch

/** Sheet to choose a category, or create one on the spot. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CategoryPicker(current: String?, onPick: (String) -> Unit, onDismiss: () -> Unit) {
    val custom by Graph.db.categories().custom().collectAsStateWithLifecycle(emptyList())
    var creating by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val tick = rememberTick()

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
                .padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(stringResource(R.string.pick_category), style = MaterialTheme.typography.titleLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                allCategories(custom).forEach { c ->
                    FilterChip(
                        selected = c.key == current,
                        onClick = { tick(); onPick(c.key) },
                        label = { Text(c.name) },
                        leadingIcon = { Icon(c.icon, null, Modifier.size(18.dp)) },
                    )
                }
                AssistChip(
                    onClick = { creating = true },
                    label = { Text(stringResource(R.string.new_category)) },
                    leadingIcon = { Icon(Icons.Outlined.Add, null, Modifier.size(18.dp)) },
                )
            }
        }
    }
    if (creating) {
        CategoryEditor(
            initial = null,
            onSave = { name, icon ->
                creating = false
                scope.launch {
                    val id = Graph.db.categories().insert(CustomCategory(name = name, icon = icon.name))
                    onPick(CategoryKey.custom(id))
                }
            },
            onDismiss = { creating = false },
        )
    }
}

/** Dialog to create or rename a custom category and pick its icon. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CategoryEditor(initial: CustomCategory?, onSave: (String, CategoryIcon) -> Unit, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var icon by remember {
        mutableStateOf(CategoryIcon.entries.firstOrNull { it.name == initial?.icon } ?: CategoryIcon.Label)
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (initial == null) R.string.new_category else R.string.edit_category)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(40) },
                    label = { Text(stringResource(R.string.category_name)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    CategoryIcon.entries.forEach { option ->
                        IconToggleButton(checked = option == icon, onCheckedChange = { icon = option }) {
                            Icon(
                                option.icon,
                                contentDescription = option.name,
                                tint = if (option == icon) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(name.trim(), icon) }, enabled = name.isNotBlank()) { Text(stringResource(R.string.save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}
