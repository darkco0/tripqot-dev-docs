package com.tripqot.app.ui

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat

/**
 * ギャラリー写真の読み取りに十分な権限があるか。
 * Android 14+ は「すべて許可」または「選択した写真のみ」のどちらかで可。
 * ACCESS_MEDIA_LOCATION は GPS 用で、無くてもピッカー自体は開ける。
 */
fun hasGalleryImageAccess(context: Context): Boolean {
    val check = { perm: String ->
        ContextCompat.checkSelfPermission(context, perm) == PackageManager.PERMISSION_GRANTED
    }
    return when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE ->
            check(android.Manifest.permission.READ_MEDIA_IMAGES) ||
                check(android.Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU ->
            check(android.Manifest.permission.READ_MEDIA_IMAGES)
        else ->
            check(android.Manifest.permission.READ_EXTERNAL_STORAGE)
    }
}

/** システムが再度権限ダイアログを出せる状態か(誤拒否後の再申請用) */
fun canRationaleGalleryPermission(activity: Activity): Boolean =
    galleryReadPermissions().any { perm ->
        ActivityCompat.shouldShowRequestPermissionRationale(activity, perm)
    }

fun openAppSettings(context: Context) {
    val intent = Intent(
        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
        Uri.fromParts("package", context.packageName, null),
    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    context.startActivity(intent)
}

private enum class GalleryPermissionDialog {
    None,
    /** 拒否したがシステムダイアログを再表示できる */
    AskAgain,
    /** 「今後表示しない」等でシステムダイアログが出ない → 設定へ誘導 */
    OpenSettings,
}

/**
 * ギャラリー権限を要求し、許可されたら [onGranted] を呼ぶ。
 * 戻り値は「写真を選ぶ」ボタン等の onClick に渡すハンドラ。
 *
 * - 既に許可済み → すぐ [onGranted]
 * - 未許可 → システム権限ダイアログ
 * - 誤って拒否 → 「再申請」でシステムダイアログを再表示
 * - 永久拒否 → アプリ設定画面へ誘導(OS 制約でダイアログは再表示不可)
 */
@Composable
fun rememberGalleryAccessRequester(onGranted: () -> Unit): () -> Unit {
    val context = LocalContext.current
    val activity = context as? Activity
    var dialog by remember { mutableStateOf(GalleryPermissionDialog.None) }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) {
        when {
            hasGalleryImageAccess(context) -> onGranted()
            activity != null && canRationaleGalleryPermission(activity) ->
                dialog = GalleryPermissionDialog.AskAgain
            else ->
                dialog = GalleryPermissionDialog.OpenSettings
        }
    }

    fun requestOrOpen() {
        if (hasGalleryImageAccess(context)) {
            onGranted()
        } else {
            permissionLauncher.launch(galleryReadPermissions())
        }
    }

    when (dialog) {
        GalleryPermissionDialog.AskAgain -> AlertDialog(
            onDismissRequest = { dialog = GalleryPermissionDialog.None },
            title = { Text("写真へのアクセス") },
            text = {
                Text(
                    "写真から旅程を自動作成するには、端末の写真への読み取り許可への同意が必要です。" +
                        "許可いただけない場合は自動生成できません。もう一度許可しますか？",
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        dialog = GalleryPermissionDialog.None
                        permissionLauncher.launch(galleryReadPermissions())
                    },
                ) {
                    Text("再申請")
                }
            },
            dismissButton = {
                TextButton(onClick = { dialog = GalleryPermissionDialog.None }) {
                    Text("キャンセル")
                }
            },
        )
        GalleryPermissionDialog.OpenSettings -> AlertDialog(
            onDismissRequest = { dialog = GalleryPermissionDialog.None },
            title = { Text("設定で許可してください") },
            text = {
                Text(
                    "写真への読み取り許可がオフのため、旅程を自動作成できません。" +
                        "システム設定の「権限」から写真(またはストレージ)を許可すると、再度使えるようになります。",
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        dialog = GalleryPermissionDialog.None
                        openAppSettings(context)
                    },
                ) {
                    Text("設定を開く")
                }
            },
            dismissButton = {
                TextButton(onClick = { dialog = GalleryPermissionDialog.None }) {
                    Text("キャンセル")
                }
            },
        )
        GalleryPermissionDialog.None -> Unit
    }

    return remember(permissionLauncher) { { requestOrOpen() } }
}
