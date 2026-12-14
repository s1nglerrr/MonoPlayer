package com.s1nglerrR.monoplayer.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.s1nglerrR.monoplayer.R
import com.s1nglerrR.monoplayer.domain.Track
import com.s1nglerrR.monoplayer.ui.library.LibraryScreen
import com.s1nglerrR.monoplayer.ui.library.LibraryViewModel
import com.s1nglerrR.monoplayer.ui.player.EqualizerScreen
import com.s1nglerrR.monoplayer.ui.player.TrackDetailScreen

private fun hasAudioPermission(context: Context) =
    ContextCompat.checkSelfPermission(context, Manifest.permission.READ_MEDIA_AUDIO) ==
        PackageManager.PERMISSION_GRANTED

@Composable
fun AppRoot(vm: LibraryViewModel) {
    val context = LocalContext.current
    var hasAudio by remember { mutableStateOf(hasAudioPermission(context)) }

    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        hasAudio = hasAudioPermission(context)
        if (hasAudio) vm.refresh()
    }

    // Сканирование при каждом входе в приложение
    LifecycleEventEffect(Lifecycle.Event.ON_START) {
        hasAudio = hasAudioPermission(context)
        if (hasAudio) vm.refresh()
    }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        if (hasAudio) {
            MainContent(vm)
        } else {
            PermissionScreen(
                onGrant = {
                    launcher.launch(
                        arrayOf(Manifest.permission.READ_MEDIA_AUDIO, Manifest.permission.POST_NOTIFICATIONS)
                    )
                },
                onSettings = {
                    context.startActivity(
                        Intent(
                            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            Uri.fromParts("package", context.packageName, null),
                        )
                    )
                },
            )
        }
    }
}

@Composable
private fun MainContent(vm: LibraryViewModel) {
    val detail by vm.detailTrack.collectAsStateWithLifecycle()
    val eqOpen by vm.eqOpen.collectAsStateWithLifecycle()
    var last by remember { mutableStateOf<Track?>(null) }
    val d = detail
    if (d != null) last = d

    Box(Modifier.fillMaxSize()) {
        LibraryScreen(vm)
        AnimatedVisibility(
            visible = d != null,
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut(),
        ) {
            last?.let { TrackDetailScreen(vm, it) }
        }
        AnimatedVisibility(
            visible = eqOpen,
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut(),
        ) {
            EqualizerScreen(vm)
        }
    }
}

@Composable
private fun PermissionScreen(onGrant: () -> Unit, onSettings: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surfaceVariant) {
            Icon(
                Icons.Rounded.LibraryMusic,
                contentDescription = null,
                modifier = Modifier.padding(28.dp).size(40.dp),
            )
        }
        Spacer(Modifier.height(24.dp))
        Text(
            stringResource(R.string.perm_title),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(12.dp))
        Text(
            stringResource(R.string.perm_text),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(32.dp))
        Button(onClick = onGrant, shape = CircleShape, modifier = Modifier.fillMaxWidth().height(52.dp)) {
            Text(stringResource(R.string.perm_grant))
        }
        Spacer(Modifier.height(8.dp))
        TextButton(onClick = onSettings) { Text(stringResource(R.string.perm_settings)) }
    }
}
