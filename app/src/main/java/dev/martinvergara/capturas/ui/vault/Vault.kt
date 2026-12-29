package dev.martinvergara.capturas.ui.vault

import android.app.Activity
import android.content.Context
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricManager.Authenticators.BIOMETRIC_WEAK
import android.hardware.biometrics.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import android.hardware.biometrics.BiometricPrompt
import android.os.CancellationSignal
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.withResumed
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.paging.compose.collectAsLazyPagingItems
import dev.martinvergara.capturas.R
import dev.martinvergara.capturas.actions.KeepActions
import dev.martinvergara.capturas.index.ThumbQuery
import dev.martinvergara.capturas.ui.Navigator
import dev.martinvergara.capturas.ui.components.BackBox
import dev.martinvergara.capturas.ui.components.EmptyState
import dev.martinvergara.capturas.ui.components.SelectionBar
import dev.martinvergara.capturas.ui.components.SolidButton
import dev.martinvergara.capturas.ui.components.ThumbGrid
import dev.martinvergara.capturas.ui.components.ThumbPages
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Whether the vault is open. Fingerprint, face or the phone's own lock opens it, and leaving the
 * app closes it. It hides screenshots inside Shoebox; it does not encrypt or move the files.
 */
object Vault {
    private const val ALLOWED = BIOMETRIC_WEAK or DEVICE_CREDENTIAL

    var unlocked by mutableStateOf(false)
        private set

    fun lock() {
        unlocked = false
    }

    /** False when the phone has no screen lock at all. */
    fun available(context: Context): Boolean =
        context.getSystemService(BiometricManager::class.java).canAuthenticate(ALLOWED) == BiometricManager.BIOMETRIC_SUCCESS

    fun unlock(context: Context) {
        if (unlocked || !available(context)) return
        BiometricPrompt.Builder(context)
            .setTitle(context.getString(R.string.vault_unlock_title))
            .setAllowedAuthenticators(ALLOWED)
            .build()
            .authenticate(
                CancellationSignal(), context.mainExecutor,
                object : BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult?) {
                        unlocked = true
                    }
                },
            )
    }
}

/** Keeps the screen out of screenshots and of the recent apps list while this is shown. */
@Composable
fun PrivateScreen() {
    val activity = LocalActivity.current ?: return
    DisposableEffect(activity) {
        SecureWindow.add(activity)
        onDispose { SecureWindow.remove(activity) }
    }
}

/** Counted: while going from the vault to one of its screenshots, both are on screen for a moment. */
private object SecureWindow {
    private var users = 0

    fun add(activity: Activity) {
        if (users++ == 0) activity.window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
    }

    fun remove(activity: Activity) {
        if (--users == 0) activity.window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
    }
}

class VaultViewModel : ViewModel() {
    val pages = ThumbPages(ThumbQuery.VAULT, viewModelScope)
}

@Composable
fun VaultScreen(navigator: Navigator, vm: VaultViewModel = viewModel()) {
    PrivateScreen()
    if (!Vault.unlocked) {
        Locked(navigator::back)
        return
    }
    val items = vm.pages.items.collectAsLazyPagingItems()
    val count by vm.pages.count.collectAsStateWithLifecycle()
    var selected by rememberSaveable { mutableStateOf(emptySet<Long>()) }
    BackHandler(enabled = selected.isNotEmpty()) { selected = emptySet() }

    Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
            if (count == 0) {
                Box(Modifier.padding(20.dp)) { EmptyState(Icons.Outlined.LockOpen, stringResource(R.string.vault_empty), stringResource(R.string.vault_body)) }
            } else {
                ThumbGrid(
                    items = items,
                    selected = selected,
                    onOpen = { vm.pages.open(navigator, it.id, "vault") },
                    onSelect = { selected = it },
                    modifier = Modifier.fillMaxSize(),
                    header = {
                        Column(Modifier.statusBarsPadding().padding(top = 20.dp)) {
                            Text(stringResource(R.string.vault), style = MaterialTheme.typography.headlineMedium)
                            Text(
                                stringResource(R.string.vault_body),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    },
                )
            }
        }
        AnimatedContent(selected.isNotEmpty(), label = "bottom") { selecting ->
            if (selecting) SelectionBar(selected, onClear = { selected = emptySet() }, inVault = true) else BackBox(navigator::back)
        }
    }
}

/** In place of anything from the vault while it is closed. Asks right away, and again with the button. */
@Composable
fun Locked(onBack: () -> Unit) {
    val context = LocalContext.current
    val available = Vault.available(context)
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    // Only the screen in front asks: not one on its way out after putting its screenshot in the vault
    LaunchedEffect(lifecycle) { lifecycle.withResumed { Vault.unlock(context) } }
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f).fillMaxWidth().padding(20.dp), contentAlignment = Alignment.BottomCenter) {
            EmptyState(
                Icons.Outlined.Lock,
                stringResource(R.string.vault_locked),
                stringResource(if (available) R.string.vault_body else R.string.vault_needs_lock),
            )
        }
        BackBox(onBack) {
            SolidButton(stringResource(R.string.vault_unlock), { Vault.unlock(context) }, Modifier.weight(1f), Icons.Outlined.LockOpen, enabled = available)
        }
    }
}

/** Says what the vault does and doesn't do before putting anything in it. */
@Composable
fun VaultConfirm(ids: Set<Long>, onDone: () -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val available = remember { Vault.available(context) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.vault_put)) },
        text = { Text(stringResource(if (available) R.string.vault_explain else R.string.vault_needs_lock)) },
        confirmButton = {
            TextButton(enabled = available, onClick = {
                // Leave first: once it is in the vault, the screen that shows it would ask to unlock
                onDone()
                val app = context.applicationContext
                CoroutineScope(Dispatchers.IO).launch { KeepActions.putInVault(app, ids) }
            }) { Text(stringResource(R.string.vault_put)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}
