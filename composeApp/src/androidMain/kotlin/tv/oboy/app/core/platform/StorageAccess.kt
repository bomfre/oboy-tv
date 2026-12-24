package tv.oboy.app.core.platform

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import tv.oboy.app.core.tv.DeviceMode

/**
 * Asks for storage access the way this Android version wants it: a permission question up to
 * Android 10, the "All files access" page in system settings after that.
 */
@Composable
internal actual fun rememberStorageAccessRequest(onResult: (Boolean) -> Unit): () -> Unit {
    val question = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        onResult(OboyFiles.hasAllFilesAccess())
    }
    val page = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        onResult(OboyFiles.hasAllFilesAccess())
    }
    return {
        when {
            OboyFiles.hasAllFilesAccess() -> onResult(true)
            Build.VERSION.SDK_INT < Build.VERSION_CODES.R -> question.launch(
                arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE, Manifest.permission.WRITE_EXTERNAL_STORAGE),
            )
            else -> {
                val own = Uri.parse("package:${OboyFiles.requireContext().packageName}")
                val opened = listOf(
                    Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, own),
                    Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION),
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, own),
                ).any { intent ->
                    // Some TVs have no such page.
                    try {
                        page.launch(intent)
                        true
                    } catch (_: ActivityNotFoundException) {
                        false
                    } catch (_: SecurityException) {
                        false
                    }
                }
                when {
                    !opened -> onResult(false)
                    // TVs list every app there, and the highlight starts on another one.
                    DeviceMode.isTv -> Toast.makeText(
                        OboyFiles.requireContext(),
                        "Find Oboy TV in this list, press OK to allow it, then press Back.",
                        Toast.LENGTH_LONG,
                    ).show()
                }
            }
        }
    }
}

/** Asks to see the pictures on this device, for choosing a profile picture without a system picker. */
@Composable
internal fun rememberPictureAccessRequest(onResult: () -> Unit): () -> Unit {
    val question = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { onResult() }
    return {
        val permission =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) Manifest.permission.READ_MEDIA_IMAGES
            else Manifest.permission.READ_EXTERNAL_STORAGE
        val granted = OboyFiles.requireContext().checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED
        val allFiles = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && Environment.isExternalStorageManager()
        if (granted || allFiles) onResult() else question.launch(permission)
    }
}
