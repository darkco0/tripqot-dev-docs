package com.tripqot.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

// ------------------------------------------------------------------ 設定

/** 対応言語(Web版 i18n のロケール) */
private val LANGUAGES = listOf(
    "ja" to "日本語",
    "en" to "English",
    "zh-CN" to "简体中文",
    "zh-TW" to "繁體中文",
    "ko" to "한국어",
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(vm: AppViewModel) {
    LaunchedEffect(Unit) {
        if (vm.profile == null) vm.loadProfile()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("言語", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            LANGUAGES.take(3).forEach { (code, label) ->
                FilterChip(
                    selected = vm.appLanguage == code,
                    onClick = { vm.changeAppLanguage(code) },
                    label = { Text(label) },
                )
            }
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            LANGUAGES.drop(3).forEach { (code, label) ->
                FilterChip(
                    selected = vm.appLanguage == code,
                    onClick = { vm.changeAppLanguage(code) },
                    label = { Text(label) },
                )
            }
        }

        HorizontalDivider()

        Text("アカウント", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)

        // 現在のポイント(Web版 point-info.tsx)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text("保有ポイント")
            Text(
                text = "${vm.myPoints ?: 0}pt",
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Bold,
            )
        }

        SettingRow("プロフィール編集") { vm.navigate(AppRoute.ProfileEdit) }
        SettingRow("いいねした旅程") { vm.navigate(AppRoute.LikedPlans) }
        SettingRow("コメントした旅程") { vm.navigate(AppRoute.CommentedPlans) }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text("未読マークを表示する")
            Switch(
                checked = vm.profile?.isDisplayUnreadMark != false,
                onCheckedChange = { vm.setDisplayUnreadMark(it) },
            )
        }

        // メールマガジン配信の拒否(Web版 edit-magazine.tsx: 「配信を拒否」)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text("メールマガジンを配信しない")
            Switch(
                checked = vm.profile?.noMagazine == true,
                onCheckedChange = { vm.setNoMagazine(it) },
            )
        }

        HorizontalDivider()

        Text("サポート", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)

        SettingRow("運営からのお知らせ") { vm.navigate(AppRoute.Notices) }
        SettingRow("機能のご要望") { vm.navigate(AppRoute.FeatureRequest) }
        SettingRow("ブロック中のユーザー") { vm.navigate(AppRoute.BlockedUsers) }
        SettingRow("アカウント削除（退会）") { vm.navigate(AppRoute.Withdrawal) }

        HorizontalDivider()

        OutlinedButton(
            onClick = { vm.signOut() },
            enabled = !vm.authBusy,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text("ログアウト")
        }
    }
}

@Composable
private fun SettingRow(label: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge)
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

// ------------------------------------------------------------ 運営からのお知らせ

@Composable
fun NoticesScreen(vm: AppViewModel) {
    LaunchedEffect(Unit) { vm.loadNotices() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (vm.noticesBusy && vm.notices.isEmpty()) {
            LoadingRow("読み込み中…")
        }
        vm.noticesError?.let { ErrorText(it) }

        if (!vm.noticesBusy && vm.notices.isEmpty() && vm.noticesError == null) {
            Text("お知らせはありません。", style = MaterialTheme.typography.bodySmall)
        }

        vm.notices.forEach { notice ->
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = notice.translatedTitle?.takeIf { it.isNotBlank() } ?: notice.title ?: "",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    notice.notifyOn?.let {
                        Text(it, style = MaterialTheme.typography.labelSmall)
                    }
                    val body = (notice.translatedBody?.takeIf { it.isNotEmpty() } ?: notice.bodies)
                        ?.joinToString("\n")
                    if (!body.isNullOrBlank()) {
                        Text(body, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- 機能のご要望

@Composable
fun FeatureRequestScreen(vm: AppViewModel) {
    var subject by remember { mutableStateOf("") }
    var detail by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = "tripqot への機能のご要望をお送りください。",
            style = MaterialTheme.typography.bodyMedium,
        )
        OutlinedTextField(
            value = subject,
            onValueChange = { subject = it },
            label = { Text("件名") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = detail,
            onValueChange = { detail = it },
            label = { Text("詳細") },
            minLines = 5,
            modifier = Modifier.fillMaxWidth(),
        )
        Button(
            onClick = { vm.sendFeatureRequest(subject, detail) },
            enabled = !vm.featureRequestBusy,
            modifier = Modifier.fillMaxWidth(),
        ) {
            if (vm.featureRequestBusy) {
                CircularProgressIndicator(modifier = Modifier.size(20.dp))
            } else {
                Text("送信")
            }
        }
        vm.featureRequestMessage?.let {
            Text(
                text = it,
                color = MaterialTheme.colorScheme.primary,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.clickable { vm.clearFeatureRequestMessage() },
            )
        }
    }
}

// ---------------------------------------------------------------------- 退会

@Composable
fun WithdrawalScreen(vm: AppViewModel) {
    var confirming by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = "アカウントを削除（退会）すると、アカウントと作成した旅程・コメント・掲示板投稿などのデータが削除されます。" +
                "申請後はログアウトされ、運営が削除処理を行います。",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.error,
        )

        if (!confirming) {
            Button(
                onClick = { confirming = true },
                enabled = !vm.withdrawalBusy,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("退会する")
            }
        } else {
            Text(
                text = "本当に退会しますか？この操作は取り消せません。",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Bold,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { confirming = false },
                    enabled = !vm.withdrawalBusy,
                    modifier = Modifier.weight(1f),
                ) {
                    Text("キャンセル")
                }
                Button(
                    onClick = { vm.requestWithdrawal() },
                    enabled = !vm.withdrawalBusy,
                    modifier = Modifier.weight(1f),
                ) {
                    if (vm.withdrawalBusy) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp))
                    } else {
                        Text("退会を申請")
                    }
                }
            }
        }

        vm.withdrawalMessage?.let {
            Text(
                text = it,
                color = MaterialTheme.colorScheme.primary,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.clickable { vm.clearWithdrawalMessage() },
            )
        }
    }
}
