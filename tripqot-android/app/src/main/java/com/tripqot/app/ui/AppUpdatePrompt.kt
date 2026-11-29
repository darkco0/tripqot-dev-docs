package com.tripqot.app.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.google.android.play.core.appupdate.AppUpdateManagerFactory
import com.google.android.play.core.install.model.AppUpdateType
import com.google.android.play.core.install.model.UpdateAvailability
import com.google.android.play.core.ktx.requestAppUpdateInfo
import com.google.gson.JsonParser
import com.tripqot.app.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

private const val TAG = "AppUpdatePrompt"

/** S3 に置く最新版メタ(Play 未経由インストール向けフォールバック) */
private const val VERSION_META_URL = "https://tripqot.com/apk/version.json"

private data class UpdateInfo(
    val remoteVersionCode: Int,
    val remoteVersionName: String?,
)

/**
 * 起動時に更新の有無を確認し、あれば Play ストアへ誘導するダイアログを出す。
 * 1) Play In-App Updates API(Play 経由インストール時)
 * 2) S3 version.json(直リンク APK 向けフォールバック)
 */
@Composable
fun AppUpdatePrompt() {
    val context = LocalContext.current
    var pending by remember { mutableStateOf<UpdateInfo?>(null) }

    LaunchedEffect(Unit) {
        pending = checkForUpdate(context)
    }

    val info = pending ?: return
    AlertDialog(
        onDismissRequest = { pending = null },
        title = { Text("アップデートがあります") },
        text = {
            Text(
                buildString {
                    append("新しいバージョン")
                    if (!info.remoteVersionName.isNullOrBlank()) {
                        append("（${info.remoteVersionName}）")
                    }
                    append("が利用できます。Play ストアで更新してください。")
                },
            )
        },
        confirmButton = {
            TextButton(
                onClick = {
                    openPlayStore(context)
                    pending = null
                },
            ) { Text("更新する") }
        },
        dismissButton = {
            TextButton(onClick = { pending = null }) { Text("あとで") }
        },
    )
}

private suspend fun checkForUpdate(context: Context): UpdateInfo? {
    val local = BuildConfig.VERSION_CODE
    // Play 経由: In-App Updates
    val fromPlay = runCatching {
        val manager = AppUpdateManagerFactory.create(context)
        val info = manager.requestAppUpdateInfo()
        if (info.updateAvailability() == UpdateAvailability.UPDATE_AVAILABLE &&
            info.isUpdateTypeAllowed(AppUpdateType.FLEXIBLE)
        ) {
            val remote = info.availableVersionCode()
            if (remote > local) UpdateInfo(remote, null) else null
        } else if (info.updateAvailability() == UpdateAvailability.UPDATE_AVAILABLE) {
            val remote = info.availableVersionCode()
            if (remote > local) UpdateInfo(remote, null) else null
        } else {
            null
        }
    }.onFailure { Log.w(TAG, "Play update check failed: ${it.message}") }.getOrNull()
    if (fromPlay != null) return fromPlay

    // フォールバック: S3 の version.json
    return withContext(Dispatchers.IO) {
        runCatching {
            val conn = (URL(VERSION_META_URL).openConnection() as HttpURLConnection).apply {
                connectTimeout = 8_000
                readTimeout = 8_000
                requestMethod = "GET"
                setRequestProperty("Cache-Control", "no-cache")
            }
            try {
                if (conn.responseCode !in 200..299) return@runCatching null
                val text = conn.inputStream.bufferedReader().use { it.readText() }
                val obj = JsonParser.parseString(text).asJsonObject
                val code = obj.get("versionCode")?.asInt ?: return@runCatching null
                val name = obj.get("versionName")?.asString
                if (code > local) UpdateInfo(code, name) else null
            } finally {
                conn.disconnect()
            }
        }.onFailure { Log.w(TAG, "version.json check failed: ${it.message}") }.getOrNull()
    }
}

fun openPlayStore(context: Context) {
    val packageName = context.packageName
    try {
        context.startActivity(
            Intent(
                Intent.ACTION_VIEW,
                Uri.parse("market://details?id=$packageName"),
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    } catch (_: ActivityNotFoundException) {
        context.startActivity(
            Intent(
                Intent.ACTION_VIEW,
                Uri.parse("https://play.google.com/store/apps/details?id=$packageName"),
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }
}
