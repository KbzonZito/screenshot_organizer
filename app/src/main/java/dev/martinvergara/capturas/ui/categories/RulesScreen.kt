package dev.martinvergara.capturas.ui.categories

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Label
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.martinvergara.capturas.Graph
import dev.martinvergara.capturas.R
import dev.martinvergara.capturas.index.Rule
import dev.martinvergara.capturas.model.categoryInfo
import dev.martinvergara.capturas.ui.components.HandRow
import dev.martinvergara.capturas.ui.Navigator
import dev.martinvergara.capturas.ui.components.CategoryPicker
import dev.martinvergara.capturas.ui.components.EmptyState
import dev.martinvergara.capturas.work.Reclassify
import kotlinx.coroutines.launch

/** "Whenever… then…" rules. Changing them re-sorts every screenshot not sorted by hand. */
@Composable
fun RulesScreen(navigator: Navigator) {
    val rules by Graph.db.categories().rules().collectAsStateWithLifecycle(null)
    val custom by Graph.db.categories().custom().collectAsStateWithLifecycle(emptyList())
    val scope = rememberCoroutineScope()
    var adding by remember { mutableStateOf(false) }
    fun changed() = scope.launch { Reclassify.run() }

    Column(Modifier.fillMaxSize()) {
        LazyColumn(
            Modifier.weight(1f).fillMaxWidth().statusBarsPadding(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.Bottom),
        ) {
            item {
                Text(stringResource(R.string.rules), style = MaterialTheme.typography.headlineMedium)
                Text(
                    stringResource(R.string.rules_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            val list = rules
            if (list != null && list.isEmpty()) {
                item { EmptyState(Icons.AutoMirrored.Outlined.Label, stringResource(R.string.rules_none), stringResource(R.string.rules_none_body)) }
            }
            items(list.orEmpty(), key = { it.id }) { rule ->
                val category = categoryInfo(rule.category, custom)
                Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.animateItem()) {
                    Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Icon(if (rule.field == "app") Icons.Outlined.Apps else Icons.Outlined.TextFields, null)
                        Column(Modifier.weight(1f)) {
                            Text(
                                stringResource(if (rule.field == "app") R.string.rule_app else R.string.rule_text, rule.value),
                                style = MaterialTheme.typography.bodyLarge,
                            )
                            Text("→ ${category?.name ?: "?"}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
                        }
                        Switch(checked = rule.enabled, onCheckedChange = { on ->
                            scope.launch { Graph.db.categories().updateRule(rule.copy(enabled = on)); Reclassify.run() }
                        })
                        IconButton(onClick = { scope.launch { Graph.db.categories().deleteRule(rule); Reclassify.run() } }) {
                            Icon(Icons.Outlined.Delete, stringResource(R.string.delete))
                        }
                    }
                }
            }
        }
        HandRow(
            Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            FilledTonalIconButton(onClick = navigator::back, modifier = Modifier.size(56.dp)) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.back))
            }
            Button(onClick = { adding = true }, modifier = Modifier.weight(1f).height(56.dp)) {
                Icon(Icons.Outlined.Add, null)
                Text(stringResource(R.string.rule_new), Modifier.padding(start = 8.dp))
            }
        }
    }
    if (adding) {
        RuleEditor(onSave = { rule ->
            adding = false
            scope.launch { Graph.db.categories().insertRule(rule); changed() }
        }, onDismiss = { adding = false })
    }
}

@Composable
private fun RuleEditor(onSave: (Rule) -> Unit, onDismiss: () -> Unit) {
    var field by remember { mutableStateOf("app") }
    var value by remember { mutableStateOf("") }
    var category by remember { mutableStateOf<String?>(null) }
    var picking by remember { mutableStateOf(false) }
    val apps by Graph.db.screenshots().apps().collectAsStateWithLifecycle(emptyList())
    val custom by Graph.db.categories().custom().collectAsStateWithLifecycle(emptyList())

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.rule_new)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    listOf("app" to R.string.rule_field_app, "text" to R.string.rule_field_text).forEachIndexed { i, (key, label) ->
                        SegmentedButton(
                            selected = field == key,
                            onClick = { field = key },
                            shape = SegmentedButtonDefaults.itemShape(i, 2),
                        ) { Text(stringResource(label)) }
                    }
                }
                OutlinedTextField(
                    value = value,
                    onValueChange = { value = it },
                    label = { Text(stringResource(if (field == "app") R.string.rule_field_app else R.string.rule_field_text)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (field == "app") {
                    androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        apps.take(8).forEach { a -> FilterChip(selected = value == a.sourceApp, onClick = { value = a.sourceApp }, label = { Text(a.sourceApp) }) }
                    }
                }
                TextButton(onClick = { picking = true }) {
                    Text(categoryInfo(category, custom)?.name?.let { "→ $it" } ?: stringResource(R.string.pick_category))
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onSave(Rule(field = field, value = value.trim(), category = category!!)) },
                enabled = value.isNotBlank() && category != null,
            ) { Text(stringResource(R.string.save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
    if (picking) CategoryPicker(current = category, onPick = { category = it; picking = false }, onDismiss = { picking = false })
}
