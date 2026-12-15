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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.tripqot.app.data.model.UserProfile

@Composable
fun UserPageScreen(vm: AppViewModel, route: AppRoute.UserPage) {
    LaunchedEffect(route) { vm.openUserPage(route.username) }

    val user = vm.userPageUser
    var showReport by remember { mutableStateOf(false) }
    var showBlock by remember { mutableStateOf(false) }
    val blocked = vm.isBlocked(route.username)

    if (showReport) {
        ReportDialog(
            vm = vm,
            target = ReportTarget(
                kind = ReportKind.USER,
                title = user?.displayName?.takeIf { it.isNotBlank() } ?: route.username,
                ownerUsername = route.username,
                ownerLabel = user?.displayName,
                excerpt = user?.introduction,
            ),
            onDismiss = { showReport = false },
        )
    }
    if (showBlock) {
        BlockUserDialog(vm, route.username, user?.displayName, onDismiss = { showBlock = false })
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
            // 先頭で下に引っ張ると最新の状態に更新する(表示中の内容は保持する)
            .pullToRefresh(vm.userPageBusy) { vm.openUserPage(route.username, clear = false) },
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (vm.userPageBusy) {
            LoadingRow("ユーザー情報を読み込み中…")
        }
        vm.userPageError?.let { ErrorText(it) }

        if (user == null) return@Column

        if (blocked) {
            BlockedNotice(vm, route.username, user.displayName)
            return@Column
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            if (user.hasProfileImage == true) {
                S3Image(
                    vm = vm,
                    key = "profile",
                    identityID = user.identityID,
                    contentDescription = user.username,
                    modifier = Modifier
                        .clip(CircleShape)
                        .size(64.dp),
                )
            }
            Column {
                Text(
                    text = user.displayName?.takeIf { it.isNotBlank() } ?: user.username ?: "",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )
                user.introduction?.takeIf { it.isNotBlank() }?.let {
                    Text(text = it, style = MaterialTheme.typography.bodySmall)
                }
            }
        }

        userSnsLinks(user)?.let { links ->
            Text(text = links, style = MaterialTheme.typography.bodySmall)
        }

        if (vm.canModerateUser(route.username) && !vm.isAdmin()) {
            ModerationLinks(onReport = { showReport = true }, onBlock = { showBlock = true })
        }

        StatisticsCard(vm)

        Text(
            text = "公開旅程",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
        )
        if (vm.userPagePlans.isEmpty()) {
            Text(
                text = "公開している旅程はありません。",
                style = MaterialTheme.typography.bodySmall,
            )
        }
        vm.visiblePlans(vm.userPagePlans).forEach { plan ->
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        vm.navigate(
                            AppRoute.TripDetail(
                                username = plan.username ?: route.username,
                                tripPlanID = plan.tripPlanID ?: "",
                                accessCode = plan.accessCode,
                            ),
                        )
                    },
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text(
                        text = plan.tripPlanName ?: "(無題の旅程)",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                    )
                    val tags = plan.tripPlanTags?.joinToString(" ") { "#$it" }
                    if (!tags.isNullOrBlank()) {
                        Text(text = tags, style = MaterialTheme.typography.labelSmall)
                    }
                    Text(
                        text = "いいね ${plan.likedCount ?: 0}  引用 ${plan.quotedCount ?: 0}",
                        style = MaterialTheme.typography.labelSmall,
                    )
                }
            }
        }
    }
}

@Composable
private fun StatisticsCard(vm: AppViewModel) {
    val stats = vm.userPageStatistics ?: return
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = "統計情報",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
            )
            StatRow("作成した旅程", stats.createdTripPlansCount)
            StatRow("宿泊数", stats.stayedNightsCount)
            StatRow("いいねした旅程", stats.likedTripPlansCount)
            StatRow("引用した旅程", stats.quotedTripPlansCount)
            StatRow("コメント数", stats.commentsCount)
            StatRow("獲得ポイント", stats.gainedTotalPoints)
            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
        }
    }
}

@Composable
private fun StatRow(label: String, value: Int?) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(text = label, style = MaterialTheme.typography.bodySmall)
        Text(text = "${value ?: 0}", style = MaterialTheme.typography.bodySmall)
    }
}

/** 設定されている外部SNSリンクを1行にまとめる(未設定なら null) */
private fun userSnsLinks(user: UserProfile): String? {
    val links = buildList {
        user.linkToTwitter?.takeIf { it.isNotBlank() }?.let { add("X: $it") }
        user.linkToFacebook?.takeIf { it.isNotBlank() }?.let { add("Facebook: $it") }
        user.linkToInstagram?.takeIf { it.isNotBlank() }?.let { add("Instagram: $it") }
        user.linkToTikTok?.takeIf { it.isNotBlank() }?.let { add("TikTok: $it") }
        user.linkToYouTube?.takeIf { it.isNotBlank() }?.let { add("YouTube: $it") }
        user.linkToNicoVideo?.takeIf { it.isNotBlank() }?.let { add("ニコ動: $it") }
        user.linkToHomepage?.takeIf { it.isNotBlank() }?.let { add("HP: $it") }
    }
    return if (links.isEmpty()) null else links.joinToString("\n")
}
