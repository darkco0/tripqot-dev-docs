package com.tripqot.app.ui

import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/** 通報対象の種類 */
enum class ReportKind(val label: String) {
    PLAN("旅程"),
    COMMENT("コメント"),
    BBS_POST("掲示板投稿"),
    USER("ユーザー"),
}

/** 通報対象。運営が特定できるよう ID と URL を持たせる */
data class ReportTarget(
    val kind: ReportKind,
    /** 通報メールの件名に入る短い見出し */
    val title: String,
    val ownerUsername: String?,
    val ownerLabel: String? = null,
    val planId: String? = null,
    val planName: String? = null,
    val postId: String? = null,
    val topicId: String? = null,
    val url: String? = null,
    val excerpt: String? = null,
)

/** 通報理由(iOS 版と同じ文言) */
val REPORT_REASONS = listOf(
    "スパム・宣伝",
    "性的・暴力的な内容",
    "誹謗中傷・嫌がらせ",
    "個人情報・著作権などの権利侵害",
    "その他",
)

fun planReportUrl(owner: String?, planId: String?): String? =
    if (owner.isNullOrBlank() || planId.isNullOrBlank()) null
    else "https://app.tripqot.com/$owner/trips/$planId"

/**
 * 通報ダイアログ。理由・詳細を入力して運営へ送る。
 * 投稿者が特定できる場合は「このユーザーをブロックする」を同時に選べる。
 */
@Composable
fun ReportDialog(vm: AppViewModel, target: ReportTarget, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var reason by remember { mutableStateOf(REPORT_REASONS.first()) }
    var detail by remember { mutableStateOf("") }
    var alsoBlock by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val canBlock = target.kind != ReportKind.USER && vm.canModerateUser(target.ownerUsername)

    AlertDialog(
        onDismissRequest = { if (!vm.reportBusy) onDismiss() },
        title = { Text("${target.kind.label}を通報") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (vm.username == null) {
                    Text(
                        "通報するにはログインしてください。",
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                Text(
                    "不適切な内容を運営へ報告します。運営が確認し、規約違反の投稿は非公開にします。",
                    style = MaterialTheme.typography.bodySmall,
                )
                Text("理由", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                REPORT_REASONS.forEach { r ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .selectable(selected = reason == r, onClick = { reason = r }),
                    ) {
                        RadioButton(selected = reason == r, onClick = { reason = r })
                        Text(r, style = MaterialTheme.typography.bodyMedium)
                    }
                }
                OutlinedTextField(
                    value = detail,
                    onValueChange = { detail = it.take(1000) },
                    label = { Text("詳細（任意）") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (canBlock) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = alsoBlock, onCheckedChange = { alsoBlock = it })
                        Text("このユーザーをブロックする", style = MaterialTheme.typography.bodyMedium)
                    }
                }
                if (target.kind == ReportKind.USER) {
                    Text(
                        "通報したユーザーはブロックされ、投稿が表示されなくなります。",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                error?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = vm.username != null && !vm.reportBusy,
                onClick = {
                    error = null
                    vm.submitReport(target, reason, detail, alsoBlock) { ok, message ->
                        if (ok) {
                            Toast.makeText(context, message, Toast.LENGTH_LONG).show()
                            onDismiss()
                        } else {
                            error = message
                        }
                    }
                },
            ) { Text(if (vm.reportBusy) "送信中…" else "通報する") }
        },
        dismissButton = {
            TextButton(enabled = !vm.reportBusy, onClick = onDismiss) { Text("キャンセル") }
        },
    )
}

/** ブロック確認ダイアログ */
@Composable
fun BlockUserDialog(
    vm: AppViewModel,
    username: String,
    label: String?,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val name = label?.takeIf { it.isNotBlank() } ?: username
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("$name さんをブロック") },
        text = {
            Text(
                "ブロックすると、このユーザーの旅程・コメント・掲示板投稿が表示されなくなります。" +
                    "設定の「ブロック中のユーザー」からいつでも解除できます。",
                style = MaterialTheme.typography.bodyMedium,
            )
        },
        confirmButton = {
            TextButton(onClick = {
                vm.blockUser(username, label)
                Toast.makeText(context, "$name さんをブロックしました", Toast.LENGTH_SHORT).show()
                onDismiss()
            }) { Text("ブロックする") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("キャンセル") } },
    )
}

/** ブロック中ユーザーのコンテンツ代わりに表示する案内 */
@Composable
fun BlockedNotice(vm: AppViewModel, username: String, label: String?) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            "${label?.takeIf { it.isNotBlank() } ?: username} さんはブロック中のため、内容を表示していません。",
            style = MaterialTheme.typography.bodyMedium,
        )
        OutlinedButton(onClick = { vm.unblockUser(username) }) { Text("ブロックを解除") }
    }
}

/** 設定 > ブロック中のユーザー */
@Composable
fun BlockedUsersScreen(vm: AppViewModel) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            "ブロックしたユーザーの旅程・コメント・掲示板投稿は表示されません。",
            style = MaterialTheme.typography.bodySmall,
        )
        if (vm.blockedUsers.isEmpty()) {
            Text("ブロック中のユーザーはいません。", style = MaterialTheme.typography.bodyMedium)
        }
        vm.blockedUsers.entries.sortedBy { it.value }.forEach { (user, label) ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(label, style = MaterialTheme.typography.bodyLarge)
                    if (label != user) {
                        Text("@$user", style = MaterialTheme.typography.labelSmall)
                    }
                }
                OutlinedButton(onClick = { vm.unblockUser(user) }) { Text("解除") }
            }
            HorizontalDivider()
        }
    }
}

/** 投稿者名の横に置く「通報」「ブロック」メニュー項目のテキストボタン行 */
@Composable
fun ModerationLinks(
    onReport: () -> Unit,
    onBlock: (() -> Unit)?,
    blockLabel: String = "ブロック",
) {
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(
            "通報",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.clickable(onClick = onReport).padding(vertical = 6.dp),
        )
        if (onBlock != null) {
            Text(
                blockLabel,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.clickable(onClick = onBlock).padding(vertical = 6.dp),
            )
        }
    }
}
