package dev.yashgarg.qbit.ui.settings

import android.content.ClipData
import android.content.ClipboardManager
import android.os.PersistableBundle
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.yashgarg.qbit.QbitApplication
import dev.yashgarg.qbit.common.R as CommonR
import dev.yashgarg.qbit.notifications.PushStatus
import dev.yashgarg.qbit.notifications.validVapidKey
import dev.yashgarg.qbit.ui.compose.AlertDialog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.unifiedpush.android.connector.UnifiedPush

@Composable
internal fun UnifiedPushSettings(notificationsEnabled: Boolean, requestPermission: () -> Unit) {
    val context = LocalContext.current
    val registration = (context.applicationContext as QbitApplication).pushRegistration
    val state by registration.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var distributors by remember { mutableStateOf<List<String>?>(null) }
    var confirmCopy by remember { mutableStateOf(false) }
    val status =
        when (state.status) {
            PushStatus.OFF -> CommonR.string.push_setup
            PushStatus.REGISTERING -> CommonR.string.push_registering
            PushStatus.READY -> CommonR.string.push_ready
            PushStatus.FAILED -> CommonR.string.push_failed
            PushStatus.UNAVAILABLE -> CommonR.string.push_unavailable
            PushStatus.VAPID_REQUIRED -> CommonR.string.push_vapid
        }
    val label = stringResource(CommonR.string.push_label)
    SwitchRow(
        label,
        state.status != PushStatus.OFF,
        listOfNotNull(state.distributor, stringResource(status)).joinToString("\n"),
    ) { enabled ->
        if (enabled) {
            distributors = UnifiedPush.getDistributors(context)
        } else {
            confirmCopy = false
            scope.launch(Dispatchers.IO) { registration.disconnect() }
        }
    }
    if (state.status != PushStatus.OFF) {
        if (!notificationsEnabled) {
            ClickableRow(
                stringResource(CommonR.string.open_settings_action),
                stringResource(CommonR.string.notifications_blocked_title),
                onClick = requestPermission,
            )
        }
        if (state.status == PushStatus.READY) {
            ClickableRow(stringResource(CommonR.string.push_copy)) { confirmCopy = true }
        } else if (state.status != PushStatus.VAPID_REQUIRED) {
            ClickableRow(stringResource(CommonR.string.retry_action)) {
                scope.launch(Dispatchers.IO) { registration.refresh() }
            }
        }
    }

    distributors?.let { choices ->
        var vapid by remember { mutableStateOf("") }
        val valid = vapid.isEmpty() || validVapidKey(vapid)
        AlertDialog(
            onDismissRequest = { distributors = null },
            title = { Text(label) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    if (choices.isEmpty()) Text(stringResource(CommonR.string.push_missing))
                    else
                        OutlinedTextField(
                            value = vapid,
                            onValueChange = { vapid = it.trim().trimEnd('=') },
                            label = { Text(stringResource(CommonR.string.push_vapid_label)) },
                            singleLine = true,
                            isError = !valid,
                        )
                    choices.forEach { pkg ->
                        TextButton(
                            enabled = valid,
                            onClick = {
                                val key = vapid.ifEmpty { null }
                                distributors = null
                                scope.launch(Dispatchers.IO) { registration.connect(pkg, key) }
                                if (!notificationsEnabled) requestPermission()
                            },
                        ) {
                            Text(pkg)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { distributors = null }) {
                    Text(stringResource(CommonR.string.cancel))
                }
            },
        )
    }
    if (confirmCopy && state.status == PushStatus.READY) {
        AlertDialog(
            onDismissRequest = { confirmCopy = false },
            title = { Text(stringResource(CommonR.string.push_copy)) },
            text = { Text(stringResource(CommonR.string.push_warning)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmCopy = false
                        registration.subscription()?.let { json ->
                            val clip = ClipData.newPlainText(label, json)
                            clip.description.extras =
                                PersistableBundle().apply {
                                    putBoolean("android.content.extra.IS_SENSITIVE", true)
                                }
                            context
                                .getSystemService(ClipboardManager::class.java)
                                ?.setPrimaryClip(clip)
                        }
                    },
                ) {
                    Text(stringResource(CommonR.string.copy_action))
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmCopy = false }) {
                    Text(stringResource(CommonR.string.cancel))
                }
            },
        )
    }
}
