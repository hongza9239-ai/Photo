package com.example.photo

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle

enum class MediaAccess { FULL, PARTIAL, NONE }

private val requiredPermissions: Array<String> = (when {
    Build.VERSION.SDK_INT >= 34 -> arrayOf(
        Manifest.permission.READ_MEDIA_IMAGES,
        Manifest.permission.READ_MEDIA_VIDEO,
        Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED,
    )
    Build.VERSION.SDK_INT >= 33 -> arrayOf(
        Manifest.permission.READ_MEDIA_IMAGES,
        Manifest.permission.READ_MEDIA_VIDEO,
    )
    else -> arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
}).let {
    // ใช้อ่านพิกัดในรูปเพื่อทำลายน้ำสถานที่
    if (Build.VERSION.SDK_INT >= 29) it + Manifest.permission.ACCESS_MEDIA_LOCATION else it
}

private fun Context.granted(permission: String) =
    ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED

private fun Context.mediaAccess(): MediaAccess = when {
    Build.VERSION.SDK_INT >= 33 &&
        (granted(Manifest.permission.READ_MEDIA_IMAGES) ||
            granted(Manifest.permission.READ_MEDIA_VIDEO)) ->
        if (granted(Manifest.permission.READ_MEDIA_IMAGES) &&
            granted(Manifest.permission.READ_MEDIA_VIDEO)
        ) MediaAccess.FULL else MediaAccess.PARTIAL
    Build.VERSION.SDK_INT >= 34 &&
        granted(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED) -> MediaAccess.PARTIAL
    Build.VERSION.SDK_INT < 33 &&
        granted(Manifest.permission.READ_EXTERNAL_STORAGE) -> MediaAccess.FULL
    else -> MediaAccess.NONE
}

class MainActivity : ComponentActivity() {
    private val viewModel: PhotoViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
        )
        setContent {
            PhotoTheme {
                val context = LocalContext.current
                var access by remember { mutableStateOf(context.mediaAccess()) }
                val state by viewModel.state.collectAsStateWithLifecycle()
                val tags by viewModel.tags.collectAsStateWithLifecycle()

                fun refresh() {
                    access = context.mediaAccess()
                    if (access != MediaAccess.NONE) viewModel.reload()
                }

                val launcher = rememberLauncherForActivityResult(
                    ActivityResultContracts.RequestMultiplePermissions()
                ) { refresh() }

                // ตรวจสิทธิ์ใหม่ทุกครั้งที่กลับเข้าแอป (เช่น กลับจากหน้าตั้งค่า)
                LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { refresh() }

                if (access == MediaAccess.NONE) {
                    PermissionScreen(
                        onAllow = { launcher.launch(requiredPermissions) },
                        onOpenSettings = ::openAppSettings,
                    )
                } else {
                    PhotoApp(
                        state = state,
                        selection = viewModel.selection,
                        partialAccess = access == MediaAccess.PARTIAL,
                        onManageAccess = { launcher.launch(requiredPermissions) },
                        onOpenSettings = ::openAppSettings,
                        onRefresh = ::refresh,
                        tags = tags,
                        onSetTag = viewModel::setTag,
                        onDeleteTag = viewModel::deleteTag,
                        onImportTags = viewModel::importTags,
                    )
                }
            }
        }
    }

    private fun openAppSettings() {
        startActivity(
            Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.fromParts("package", packageName, null),
            )
        )
    }
}
