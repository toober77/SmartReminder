package com.github.toober77.smartreminder.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.FileProvider
import com.github.toober77.smartreminder.BuildConfig
import com.github.toober77.smartreminder.update.ReleaseInfo
import com.github.toober77.smartreminder.update.UpdateChecker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

/** 設定頁的「檢查更新」區塊（v1.0.8）。只有使用者主動點擊才會下載與安裝。 */
@Composable
fun UpdateSection(resumeTick: Int) {
    val ctx = LocalContext.current
    val app = ctx.applicationContext
    val scope = rememberCoroutineScope()
    var cached by remember { mutableStateOf(UpdateChecker.cached(app)) }
    var checking by remember { mutableStateOf(false) }
    var checkError by remember { mutableStateOf<String?>(null) }
    var downloading by remember { mutableStateOf(false) }
    var downloaded by remember { mutableStateOf(0L) }
    var total by remember { mutableStateOf(-1L) }
    var downloadError by remember { mutableStateOf<String?>(null) }
    var apk by remember { mutableStateOf<File?>(null) }
    var needsPermission by remember { mutableStateOf(false) }
    var installError by remember { mutableStateOf<String?>(null) }

    // 背景靜默自動檢查（每天最多一次）
    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) { UpdateChecker.autoCheck(app) }
        cached = UpdateChecker.cached(app)
    }
    // 回到前景時更新狀態（例如從「允許安裝未知應用程式」設定頁回來）
    LaunchedEffect(resumeTick) {
        cached = UpdateChecker.cached(app)
        val tag = cached?.tag
        if (apk == null && tag != null) apk = UpdateChecker.downloadedApk(app, tag)
        if (needsPermission && canInstall(ctx)) needsPermission = false
    }

    val latest: ReleaseInfo? = cached
    val hasUpdate = latest != null && UpdateChecker.isNewer(latest.tag, BuildConfig.VERSION_NAME)

    fun install(f: File) {
        installError = null
        if (!canInstall(ctx)) {
            needsPermission = true
            return
        }
        needsPermission = false
        if (!launchInstaller(ctx, f)) installError = "無法開啟系統安裝畫面"
    }

    SectionCard("檢查更新") {
        Text("目前版本：v" + BuildConfig.VERSION_NAME, style = MaterialTheme.typography.bodyMedium)
        Text(
            when {
                latest == null -> "尚未檢查"
                hasUpdate -> "有新版本 " + latest.display
                else -> "已是最新版本"
            },
            style = MaterialTheme.typography.bodyMedium,
            color = if (hasUpdate) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        )
        OutlinedButton(
            enabled = !checking && !downloading,
            onClick = {
                checking = true
                checkError = null
                scope.launch {
                    val result = withContext(Dispatchers.IO) { runCatching { UpdateChecker.manualCheck(app) } }
                    checking = false
                    result.onSuccess {
                        cached = it
                        apk = UpdateChecker.downloadedApk(app, it.tag)
                    }.onFailure { checkError = "檢查失敗，請確認網路連線後再試" }
                }
            },
        ) { Text(if (checking) "檢查中…" else "檢查更新") }
        checkError?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }

        if (hasUpdate && latest != null) {
            val ready = apk?.takeIf { it.isFile }
            when {
                downloading -> {
                    if (total > 0) {
                        LinearProgressIndicator(progress = { (downloaded.toFloat() / total).coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth())
                        Text("下載中 " + (downloaded * 100 / total) + "%", style = MaterialTheme.typography.bodySmall)
                    } else {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        Text(
                            "下載中 " + String.format(Locale.TAIWAN, "%.1f MB", downloaded / 1048576.0),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
                ready != null -> {
                    Button(onClick = { install(ready) }) { Text("安裝 " + latest.display) }
                }
                latest.apkUrl != null -> {
                    Button(onClick = {
                        val url = latest.apkUrl ?: return@Button
                        downloading = true
                        downloadError = null
                        downloaded = 0L
                        total = -1L
                        scope.launch {
                            val result = withContext(Dispatchers.IO) {
                                runCatching {
                                    UpdateChecker.downloadApk(app, url, latest.tag) { d, t ->
                                        downloaded = d
                                        total = t
                                    }
                                }
                            }
                            downloading = false
                            result.onSuccess {
                                apk = it
                                install(it)
                            }.onFailure { downloadError = "下載失敗，請確認網路連線後再試" }
                        }
                    }) { Text("下載並安裝 " + latest.display) }
                }
                else -> Text("這個版本沒有附 APK，請到 GitHub Releases 頁面下載。", style = MaterialTheme.typography.bodySmall)
            }
            downloadError?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            installError?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            if (needsPermission) {
                Text(
                    "需要先允許「智慧提醒」安裝未知應用程式。APK 已下載好，允許後回來按「安裝 " + latest.display + "」即可，不必重新下載。",
                    style = MaterialTheme.typography.bodySmall,
                )
                OutlinedButton(onClick = { openInstallPermissionSettings(ctx) }) { Text("前往允許安裝未知應用程式") }
            }
        }
        Text(
            "每天最多在背景自動檢查一次，不會跳出提示視窗；有新版本時只在主畫面的設定圖示上顯示小紅點。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

private fun canInstall(ctx: Context): Boolean =
    Build.VERSION.SDK_INT < Build.VERSION_CODES.O || ctx.packageManager.canRequestPackageInstalls()

private fun launchInstaller(ctx: Context, f: File): Boolean = try {
    val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".fileprovider", f)
    val i = Intent(Intent.ACTION_VIEW)
        .setDataAndType(uri, "application/vnd.android.package-archive")
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
    ctx.startActivity(i)
    true
} catch (e: Exception) {
    false
}

private fun openInstallPermissionSettings(ctx: Context) {
    try {
        ctx.startActivity(
            Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + ctx.packageName))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    } catch (e: Exception) {
        try {
            ctx.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: Exception) {
        }
    }
}
