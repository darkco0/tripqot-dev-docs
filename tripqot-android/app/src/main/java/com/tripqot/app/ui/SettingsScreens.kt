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
        Text(t("settings_language"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        LanguageChips(vm)

        HorizontalDivider()

        Text(t("settings_account"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)

        // 現在のポイント(Web版 point-info.tsx)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(t("settings_points"))
            Text(
                text = "${vm.myPoints ?: 0}pt",
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Bold,
            )
        }

        SettingRow(t("title_profile_edit")) { vm.navigate(AppRoute.ProfileEdit) }
        SettingRow(t("title_liked")) { vm.navigate(AppRoute.LikedPlans) }
        SettingRow(t("title_commented")) { vm.navigate(AppRoute.CommentedPlans) }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(t("settings_show_unread"))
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
            Text(t("settings_no_magazine"))
            Switch(
                checked = vm.profile?.noMagazine == true,
                onCheckedChange = { vm.setNoMagazine(it) },
            )
        }

        HorizontalDivider()

        Text(t("settings_support"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)

        SettingRow(t("title_notices")) { vm.navigate(AppRoute.Notices) }
        SettingRow(t("title_feature_request")) { vm.navigate(AppRoute.FeatureRequest) }
        SettingRow(t("title_withdrawal")) { vm.navigate(AppRoute.Withdrawal) }

        HorizontalDivider()

        OutlinedButton(
            onClick = { vm.signOut() },
            enabled = !vm.authBusy,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(t("settings_logout"))
        }
    }
}

/** 言語選択チップの並び。設定画面とログイン画面で共用する。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LanguageChips(vm: AppViewModel) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        APP_LANGUAGES.chunked(3).forEach { rowLanguages ->
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                rowLanguages.forEach { (code, label) ->
                    FilterChip(
                        selected = vm.appLanguage == code,
                        onClick = { vm.changeAppLanguage(code) },
                        label = { Text(label) },
                    )
                }
            }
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

/**
 * Web版 components/utils.tsx の formatDateMdhs と同じ形式で日時を整形する。
 * 同年は "mon/d h:min"、跨年は "y/mon/d h:min"。(BbsScreen.kt と同じ実装)
 */
private fun formatDateMdhs(datestr: String?): String {
    if (datestr.isNullOrBlank()) return ""
    val dt = try {
        java.time.Instant.parse(datestr).atZone(java.time.ZoneId.systemDefault())
    } catch (_: Exception) {
        return ""
    }
    val now = java.time.ZonedDateTime.now()
    val prefix = if (dt.year == now.year) "" else "${dt.year}/"
    return "$prefix${dt.monthValue}/${dt.dayOfMonth} ${dt.hour}:%02d".format(dt.minute)
}

@Composable
fun NoticesScreen(vm: AppViewModel) {
    LaunchedEffect(Unit) { vm.loadAnnounceTopics() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (vm.announceBusy && vm.announceTopics.isEmpty()) {
            LoadingRow(t("common_loading"))
        }
        vm.announceError?.let { ErrorText(it) }

        if (!vm.announceBusy && vm.announceTopics.isEmpty() && vm.announceError == null) {
            Text(t("notices_empty"), style = MaterialTheme.typography.bodySmall)
        }

        vm.announceTopics.forEach { topic ->
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        vm.navigate(
                            AppRoute.BbsTopic(
                                channelId = AppViewModel.CNL_ANNOUNCE,
                                ownername = topic.ownername ?: "",
                                topicId = topic.topicId ?: "",
                                topicTitle = topic.topic ?: "",
                            ),
                        )
                    },
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = topic.topic?.takeIf { it.isNotBlank() } ?: t("bbs_untitled"),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    formatDateMdhs(topic.lastPostedOn).takeIf { it.isNotBlank() }?.let {
                        Text(it, style = MaterialTheme.typography.labelSmall)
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
            text = t("feature_request_hint"),
            style = MaterialTheme.typography.bodyMedium,
        )
        OutlinedTextField(
            value = subject,
            onValueChange = { subject = it },
            label = { Text(t("feature_request_subject")) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = detail,
            onValueChange = { detail = it },
            label = { Text(t("feature_request_detail")) },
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
                Text(t("common_send"))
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
            text = t("withdrawal_warning"),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.error,
        )

        if (!confirming) {
            Button(
                onClick = { confirming = true },
                enabled = !vm.withdrawalBusy,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(t("withdrawal_do"))
            }
        } else {
            Text(
                text = t("withdrawal_confirm"),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Bold,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { confirming = false },
                    enabled = !vm.withdrawalBusy,
                    modifier = Modifier.weight(1f),
                ) {
                    Text(t("common_cancel"))
                }
                Button(
                    onClick = { vm.requestWithdrawal() },
                    enabled = !vm.withdrawalBusy,
                    modifier = Modifier.weight(1f),
                ) {
                    if (vm.withdrawalBusy) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp))
                    } else {
                        Text(t("withdrawal_submit"))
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
