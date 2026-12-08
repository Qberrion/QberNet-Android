package ru.qbernet.mobile.ui.components

import android.app.Activity
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue

/**
 * Runs an action after the Android VPN consent screen. If consent is already
 * granted, the action runs immediately.
 */
@Composable
fun rememberVpnPermissionAction(prepare: () -> Intent?): (() -> Unit) -> Unit {
    var pending by remember { mutableStateOf<(() -> Unit)?>(null) }
    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        val action = pending
        pending = null
        if (result.resultCode == Activity.RESULT_OK) action?.invoke()
    }
    return remember(prepare, launcher) {
        { action ->
            val intent = prepare()
            if (intent != null) {
                pending = action
                launcher.launch(intent)
            } else {
                action()
            }
        }
    }
}
