package io.github.novimaksim.neopods.presentation.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.novimaksim.neopods.R
import io.github.novimaksim.neopods.data.updates.UpdateManager
import io.github.novimaksim.neopods.data.updates.UpdateState

@Composable
fun UpdateHost() {
    val context = LocalContext.current
    val state by UpdateManager.state.collectAsState()

    LaunchedEffect(Unit) {
        UpdateManager.checkForUpdates(manual = false)
    }

    when (val current = state) {
        UpdateState.Idle -> Unit

        is UpdateState.Checking -> {
            if (current.manual) {
                AlertDialog(
                    onDismissRequest = {},
                    title = { Text(stringResource(R.string.update_title)) },
                    text = { Text(stringResource(R.string.update_checking)) },
                    confirmButton = {}
                )
            }
        }

        UpdateState.UpToDate -> {
            AlertDialog(
                onDismissRequest = { UpdateManager.dismiss() },
                title = { Text(stringResource(R.string.update_title)) },
                text = { Text(stringResource(R.string.update_up_to_date)) },
                confirmButton = {
                    TextButton(onClick = { UpdateManager.dismiss() }) {
                        Text("OK")
                    }
                }
            )
        }

        is UpdateState.Available -> {
            AlertDialog(
                onDismissRequest = { UpdateManager.dismiss() },
                title = { Text(stringResource(R.string.update_available)) },
                text = {
                    Column {
                        Text(
                            stringResource(
                                R.string.update_version,
                                current.info.versionName,
                                current.info.versionCode
                            )
                        )
                        if (current.info.changelog.isNotBlank()) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(current.info.changelog)
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { UpdateManager.startUpdate(context) }) {
                        Text(stringResource(R.string.update_now))
                    }
                },
                dismissButton = {
                    TextButton(onClick = { UpdateManager.dismiss() }) {
                        Text(stringResource(R.string.update_later))
                    }
                }
            )
        }

        is UpdateState.Downloading -> {
            AlertDialog(
                onDismissRequest = {},
                title = { Text(stringResource(R.string.update_available)) },
                text = {
                    Column {
                        Text(stringResource(R.string.update_downloading, current.progress))
                        Spacer(modifier = Modifier.height(8.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .background(
                                    MaterialTheme.colorScheme.surfaceVariant,
                                    RoundedCornerShape(3.dp)
                                )
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(current.progress.coerceIn(0, 100) / 100f)
                                    .height(6.dp)
                                    .background(
                                        MaterialTheme.colorScheme.primary,
                                        RoundedCornerShape(3.dp)
                                    )
                            )
                        }
                    }
                },
                confirmButton = {}
            )
        }

        is UpdateState.InstallPermissionRequired -> {
            AlertDialog(
                onDismissRequest = { UpdateManager.dismiss() },
                title = { Text(stringResource(R.string.update_available)) },
                text = { Text(stringResource(R.string.update_install_permission)) },
                confirmButton = {
                    TextButton(onClick = { UpdateManager.startUpdate(context) }) {
                        Text(stringResource(R.string.update_retry))
                    }
                },
                dismissButton = {
                    TextButton(onClick = { UpdateManager.dismiss() }) {
                        Text(stringResource(R.string.update_later))
                    }
                }
            )
        }

        is UpdateState.Error -> {
            AlertDialog(
                onDismissRequest = { UpdateManager.dismiss() },
                title = { Text(stringResource(R.string.update_error_title)) },
                text = { Text(current.message) },
                confirmButton = {
                    TextButton(onClick = { UpdateManager.dismiss() }) {
                        Text("OK")
                    }
                }
            )
        }
    }
}
