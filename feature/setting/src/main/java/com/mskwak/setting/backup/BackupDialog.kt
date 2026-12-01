package com.mskwak.setting.backup

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.mskwak.common_ui.theme.GardenLogTheme
import com.mskwak.domain.model.BackupError
import com.mskwak.domain.model.BackupTaskKind
import com.mskwak.setting.R

// 진행 중·복원 준비 다이얼로그는 어떤 방법으로도 닫히지 않게 한다
private val NonDismissibleProperties = DialogProperties(
    dismissOnBackPress = false,
    dismissOnClickOutside = false
)

@Composable
fun BackupImportConfirmDialog(
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val errorColor = MaterialTheme.colorScheme.error
    val message = buildAnnotatedString {
        append(stringResource(R.string.backup_import_confirm_message_prefix))
        withStyle(SpanStyle(color = errorColor)) {
            append(stringResource(R.string.backup_import_confirm_message_emphasis))
        }
        append(stringResource(R.string.backup_import_confirm_message_suffix))
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.backup_import_confirm_title)) },
        text = { Text(text = message, style = MaterialTheme.typography.bodyMedium) },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(
                    text = stringResource(R.string.backup_import_confirm_action),
                    color = errorColor
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        }
    )
}

@Composable
fun BackupProgressDialog(
    kind: BackupTaskKind,
    done: Long,
    total: Long?
) {
    val hasRatio = total != null && total > 0
    AlertDialog(
        onDismissRequest = {},
        properties = NonDismissibleProperties,
        title = {
            Text(
                stringResource(
                    if (kind == BackupTaskKind.EXPORT) R.string.backup_exporting_title
                    else R.string.backup_importing_title
                )
            )
        },
        text = {
            Column {
                if (hasRatio) {
                    LinearProgressIndicator(
                        progress = { (done.toFloat() / total!!).coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))
                    // EXPORT는 파일 개수, IMPORT는 바이트 기준이라 표기가 다르다
                    val progressText = if (kind == BackupTaskKind.EXPORT) {
                        stringResource(R.string.backup_progress_count, done, total!!)
                    } else {
                        stringResource(
                            R.string.backup_progress_percent,
                            (done * 100 / total!!).toInt().coerceIn(0, 100)
                        )
                    }
                    Text(text = progressText, style = MaterialTheme.typography.bodyMedium)
                } else {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
                Spacer(Modifier.height(16.dp))
                Text(
                    text = stringResource(R.string.backup_do_not_exit),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {}
    )
}

@Composable
fun BackupRestoreReadyDialog(onRestart: () -> Unit) {
    AlertDialog(
        onDismissRequest = {},
        properties = NonDismissibleProperties,
        title = { Text(stringResource(R.string.backup_restore_ready_title)) },
        text = {
            Text(
                text = stringResource(R.string.backup_restore_ready_message),
                style = MaterialTheme.typography.bodyMedium
            )
        },
        confirmButton = {
            TextButton(onClick = onRestart) {
                Text(stringResource(R.string.backup_restart))
            }
        }
    )
}

@Composable
fun BackupFailedDialog(
    kind: BackupTaskKind,
    error: BackupError,
    onConfirm: () -> Unit
) {
    val title = if (kind == BackupTaskKind.EXPORT) {
        R.string.backup_export_failed_title
    } else {
        R.string.backup_import_failed_title
    }
    val message = if (kind == BackupTaskKind.EXPORT) {
        R.string.backup_export_failed_message
    } else {
        when (error) {
            BackupError.CORRUPTED -> R.string.backup_import_failed_corrupted
            BackupError.NEWER_VERSION -> R.string.backup_import_failed_newer_version
            BackupError.NOT_ENOUGH_SPACE -> R.string.backup_import_failed_no_space
            BackupError.UNKNOWN -> R.string.backup_import_failed_unknown
        }
    }

    AlertDialog(
        onDismissRequest = onConfirm,
        title = { Text(stringResource(title)) },
        text = {
            Text(text = stringResource(message), style = MaterialTheme.typography.bodyMedium)
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(stringResource(R.string.backup_confirm))
            }
        }
    )
}

@Preview
@Composable
private fun BackupImportConfirmDialogPreview() {
    GardenLogTheme {
        BackupImportConfirmDialog(onConfirm = {}, onDismiss = {})
    }
}

@Preview
@Composable
private fun BackupProgressDialogPreview() {
    GardenLogTheme {
        BackupProgressDialog(kind = BackupTaskKind.EXPORT, done = 12, total = 40)
    }
}
