package com.tripqot.app.ui

import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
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
 * 通報ダイアログ。理由・詳細を入力して運営(admin)へ送る。
 */
@Composable
fun ReportDialog(vm: AppViewModel, target: ReportTarget, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var reason by remember { mutableStateOf(REPORT_REASONS.first()) }
    var detail by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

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
                    vm.submitReport(target, reason, detail) { ok, message ->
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

/**
 * 投稿者名の横に置く「通報」リンク行。
 * onSecondary は管理者による旅程の非公開化などの補助操作に使う(通常ユーザーには表示しない)。
 */
@Composable
fun ModerationLinks(
    onReport: () -> Unit,
    onSecondary: (() -> Unit)? = null,
    secondaryLabel: String = "非公開",
) {
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(
            "通報",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.clickable(onClick = onReport).padding(vertical = 6.dp),
        )
        if (onSecondary != null) {
            Text(
                secondaryLabel,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.clickable(onClick = onSecondary).padding(vertical = 6.dp),
            )
        }
    }
}
