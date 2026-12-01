package com.mskwak.setting.backup

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import com.mskwak.common_ui.icon.WarningBlack
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mskwak.common_ui.IconPack
import com.mskwak.common_ui.icon.ArrowBackBlack
import com.mskwak.common_ui.theme.GardenLogTheme
import com.mskwak.common_ui.ui_component.LocalNavBottomBarPadding
import com.mskwak.common_ui.util.restartApp
import com.mskwak.domain.model.BackupProgress
import com.mskwak.setting.R

private val ImportMimeTypes = arrayOf(
    "application/zip",
    "application/x-zip-compressed",
    "application/octet-stream"
)

@Composable
fun BackupScreen(
    viewModel: BackupViewModel = hiltViewModel(),
    onNavigateBack: () -> Unit
) {
    val state by viewModel.viewState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val exportDoneMessage = stringResource(R.string.backup_export_done)

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        // 선택을 취소하면 아무것도 하지 않는다
        uri?.let { viewModel.setEvent(BackupEvent.ExportUriSelected(it.toString())) }
    }
    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri?.let { viewModel.setEvent(BackupEvent.ImportUriSelected(it.toString())) }
    }

    // 진행 중·복원 준비 상태에서는 뒤로가기를 막는다
    BackHandler(enabled = state.progress.isBlockingBack()) {}

    LaunchedEffect(Unit) {
        viewModel.effect.collect { effect ->
            when (effect) {
                BackupEffect.NavigateBack -> onNavigateBack()
                is BackupEffect.LaunchExportPicker -> exportLauncher.launch(effect.fileName)
                BackupEffect.LaunchImportPicker -> importLauncher.launch(ImportMimeTypes)
                BackupEffect.ShowExportDoneToast -> {
                    Toast.makeText(context, exportDoneMessage, Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    if (state.isImportConfirmVisible) {
        BackupImportConfirmDialog(
            onConfirm = { viewModel.setEvent(BackupEvent.ImportConfirm) },
            onDismiss = { viewModel.setEvent(BackupEvent.ImportDismiss) }
        )
    }

    when (val progress = state.progress) {
        is BackupProgress.Running -> BackupProgressDialog(
            kind = progress.kind,
            done = progress.done,
            total = progress.total
        )

        BackupProgress.RestoreReady -> BackupRestoreReadyDialog(
            onRestart = { restartApp(context) }
        )

        is BackupProgress.Failed -> BackupFailedDialog(
            kind = progress.kind,
            error = progress.error,
            onConfirm = { viewModel.setEvent(BackupEvent.ResultConfirm) }
        )

        // ExportDone은 ViewModel이 토스트 후 바로 Clear한다
        BackupProgress.Idle, BackupProgress.ExportDone -> Unit
    }

    Content(onEvent = viewModel::setEvent)
}

private fun BackupProgress.isBlockingBack(): Boolean =
    this is BackupProgress.Running || this == BackupProgress.RestoreReady

@Composable
private fun Content(onEvent: (BackupEvent) -> Unit) {
    Scaffold(
        topBar = { TopBar(onBackClick = { onEvent(BackupEvent.BackClick) }) },
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing
            .only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
            .union(WindowInsets(bottom = LocalNavBottomBarPadding.current))
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 16.dp)
        ) {
            Text(
                text = stringResource(R.string.backup_export_title),
                style = MaterialTheme.typography.titleMedium
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.backup_export_description),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(16.dp))
            Button(
                onClick = { onEvent(BackupEvent.ExportClick) },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(stringResource(R.string.backup_export_button))
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 24.dp))

            Text(
                text = stringResource(R.string.backup_import_title),
                style = MaterialTheme.typography.titleMedium
            )
            Spacer(Modifier.height(12.dp))
            WarningBox(text = stringResource(R.string.backup_import_warning))
            Spacer(Modifier.height(16.dp))
            OutlinedButton(
                onClick = { onEvent(BackupEvent.ImportClick) },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(stringResource(R.string.backup_import_button))
            }
        }
    }
}

@Composable
private fun WarningBox(text: String) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.errorContainer,
        contentColor = MaterialTheme.colorScheme.onErrorContainer,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.Top
        ) {
            Icon(
                imageVector = IconPack.WarningBlack,
                contentDescription = null,
                modifier = Modifier.size(20.dp)
            )
            Text(text = text, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TopBar(onBackClick: () -> Unit) {
    TopAppBar(
        title = {
            Text(
                text = stringResource(R.string.backup_title),
                style = MaterialTheme.typography.headlineSmall
            )
        },
        navigationIcon = {
            IconButton(onClick = onBackClick) {
                Icon(
                    imageVector = IconPack.ArrowBackBlack,
                    contentDescription = stringResource(R.string.back)
                )
            }
        }
    )
}

@Preview(showBackground = true)
@Composable
private fun BackupScreenPreview() {
    GardenLogTheme {
        Content(onEvent = {})
    }
}
