package com.tripqot.app.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.AutofillType
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusEvent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.tripqot.app.data.model.TripPlanOverview
import com.tripqot.app.data.model.UserProfile
import com.tripqot.app.data.model.UserStatistics
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun AuthScreen(vm: AppViewModel) {
    val context = LocalContext.current
    // 既にログイン済みならすぐプロフィール。新規ログイン時は保存ダイアログのため一瞬サインイン画面を残す。
    var showProfile by remember { mutableStateOf(vm.username != null && vm.pendingPasswordSave == null) }

    LaunchedEffect(vm.username, vm.pendingPasswordSave) {
        if (vm.username == null) {
            showProfile = false
            return@LaunchedEffect
        }
        val pending = vm.pendingPasswordSave
        if (pending != null) {
            // ログイン画面を残したまま、システムへ「パスワードを保存しますか」を出す
            showProfile = false
            offerSavePassword(context, pending.first, pending.second)
            vm.clearPendingPasswordSave()
            delay(200)
        }
        showProfile = true
    }

    if (showProfile && vm.username != null) {
        ProfileScreen(vm)
    } else {
        SignInScreen(vm)
    }
}

// ------------------------------------------------------------ 個人ページ(Web版準拠)

@Composable
private fun ProfileScreen(vm: AppViewModel) {
    val context = LocalContext.current

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
            // 先頭で下に引っ張るとプロフィール・統計・自分の旅程を再読み込みする
            .pullToRefresh(vm.profileBusy) { vm.loadProfile() },
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            ProfileHeader(vm)
        }

        item {
            // 現在のポイント(Web版 point-info.tsx)
            Text(
                text = "保有ポイント: ${vm.myPoints ?: 0}pt",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Bold,
            )
        }

        vm.profileError?.let {
            item {
                Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
        }

        item {
            Text(
                text = "基本情報",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
        }
        item {
            StatisticsGrid(vm.statistics, vm.profileBusy)
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                ProfileMenuRow("プロフィール編集") { vm.navigate(AppRoute.ProfileEdit) }
                ProfileMenuRow("いいねした旅程") { vm.navigate(AppRoute.LikedPlans) }
                ProfileMenuRow("コメントした旅程") { vm.navigate(AppRoute.CommentedPlans) }
                ProfileMenuRow("設定") { vm.navigate(AppRoute.Settings) }
            }
        }

        val sns = snsLinks(vm.profile)
        if (sns.isNotEmpty()) {
            item {
                Text(
                    text = "SNS",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
            }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    sns.forEach { (label, url) ->
                        Text(
                            text = "$label: $url",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.clickable {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                            },
                        )
                    }
                }
            }
        }

        item {
            Text(
                // 自分の旅程は非公開のものも含めて全て表示する(Web版個人ページと同じ)
                text = "自分の旅程",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
        }

        item {
            Button(
                onClick = { vm.navigate(AppRoute.TripCreate) },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("新しい旅程を作成")
            }
        }

        if (vm.profileBusy && vm.myPlans.isEmpty()) {
            item {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp))
                    Text("読み込み中…", style = MaterialTheme.typography.bodySmall)
                }
            }
        } else if (vm.myPlans.isEmpty()) {
            item {
                Text("旅程がまだありません。", style = MaterialTheme.typography.bodySmall)
            }
        } else {
            items(vm.myPlans) { plan ->
                MyTripPlanCard(vm, plan) {
                    vm.navigate(
                        AppRoute.TripDetail(
                            username = plan.username ?: vm.username ?: "",
                            tripPlanID = plan.tripPlanID ?: "",
                            accessCode = plan.accessCode,
                        ),
                    )
                }
            }
        }

        item {
            OutlinedButton(
                onClick = { vm.signOut() },
                enabled = !vm.authBusy,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("ログアウト")
            }
        }

        vm.authMessage?.let {
            item {
                Text(it, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

@Composable
private fun ProfileHeader(vm: AppViewModel) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(96.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            val avatar = vm.avatarUrl
            if (avatar != null) {
                AsyncImage(
                    model = avatar,
                    contentDescription = "プロフィール画像",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Icon(
                    imageVector = Icons.Filled.Person,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(48.dp),
                )
            }
        }
        Text(
            text = vm.profile?.displayName?.takeIf { it.isNotBlank() } ?: vm.username ?: "",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(top = 8.dp),
        )
        vm.profile?.introduction?.takeIf { it.isNotBlank() }?.let {
            Text(
                text = it,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun ProfileMenuRow(label: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp),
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

@Composable
private fun StatisticsGrid(statistics: UserStatistics?, busy: Boolean) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatCell("旅程作成数", statistics?.createdTripPlansCount, busy, Modifier.weight(1f))
            StatCell("コメント数", statistics?.commentsCount, busy, Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatCell("いいねされた回数", statistics?.likedTripPlansCount, busy, Modifier.weight(1f))
            StatCell("引用された回数", statistics?.quotedTripPlansCount, busy, Modifier.weight(1f))
        }
    }
}

@Composable
private fun StatCell(label: String, value: Int?, busy: Boolean, modifier: Modifier = Modifier) {
    Card(modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(label, style = MaterialTheme.typography.labelSmall)
            if (value != null) {
                Text(
                    text = value.toString(),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )
            } else if (busy) {
                CircularProgressIndicator(modifier = Modifier.size(20.dp))
            } else {
                Text("-", style = MaterialTheme.typography.titleLarge)
            }
        }
    }
}

@Composable
private fun MyTripPlanCard(vm: AppViewModel, plan: TripPlanOverview, onClick: () -> Unit) {
    Card(modifier = Modifier
        .fillMaxWidth()
        .clickable(onClick = onClick)) {
        val thumbId = plan.tripPlanThumbnailID
        val planId = plan.tripPlanID
        val url by produceState<String?>(initialValue = null, planId, thumbId) {
            value = if (!thumbId.isNullOrBlank() && !planId.isNullOrBlank()) {
                vm.imageUrl("$planId/$thumbId", plan.identityID)
            } else {
                null
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            when {
                thumbId.isNullOrBlank() -> Text("画像なし", style = MaterialTheme.typography.labelSmall)
                url != null -> AsyncImage(
                    model = url,
                    contentDescription = plan.tripPlanName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                else -> CircularProgressIndicator()
            }
        }
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                text = plan.tripPlanName ?: "(無題の旅程)",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = "いいね ${plan.likedCount ?: 0}  引用 ${plan.quotedCount ?: 0}",
                style = MaterialTheme.typography.labelSmall,
            )
        }
    }
}

/** Web版 SNSLinks 相当。設定済みの外部リンクのみ返す。 */
private fun snsLinks(profile: UserProfile?): List<Pair<String, String>> {
    if (profile == null) return emptyList()
    return listOfNotNull(
        profile.linkToTwitter?.let { "Twitter" to it },
        profile.linkToFacebook?.let { "Facebook" to it },
        profile.linkToInstagram?.let { "Instagram" to it },
        profile.linkToTikTok?.let { "TikTok" to it },
        profile.linkToYouTube?.let { "YouTube" to it },
        profile.linkToNicoVideo?.let { "ニコニコ動画" to it },
        profile.linkToHomepage?.let { "ホームページ" to it },
    ).filter { it.second.isNotBlank() }
}

// ------------------------------------------------------------ 未ログイン(サインイン/登録)

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun SignInScreen(vm: AppViewModel) {
    val context = LocalContext.current
    var user by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    var newPassword by remember { mutableStateOf("") }
    var showReset by remember { mutableStateOf(false) }
    var passwordVisible by remember { mutableStateOf(false) }
    var newPasswordVisible by remember { mutableStateOf(false) }
    // 新規登録時の利用規約同意(App Store 1.2: 不適切な投稿を許容しない規約への同意)
    var agreeTerms by remember { mutableStateOf(false) }
    val scrollState = rememberScrollState()
    val scope = rememberCoroutineScope()

    // 起動時にシステム保存済みアカウントがあれば選択 UI を出す(Google / Samsung 等)
    LaunchedEffect(Unit) {
        val saved = requestSavedPassword(context) ?: return@LaunchedEffect
        user = saved.first
        password = saved.second
    }

    fun scrollFieldIntoView() {
        scope.launch {
            delay(350)
            scrollState.animateScrollTo(scrollState.maxValue)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = "tripqot アカウント",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
        )
        Text(
            text = "ログインすると旅程の作成・編集や掲示板への投稿ができます。新規の方はメールアドレスを入力して「新規登録」を押してください。",
            style = MaterialTheme.typography.bodySmall,
        )

        OutlinedTextField(
            value = user,
            onValueChange = { user = it },
            label = { Text("ユーザー名") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Text,
                imeAction = ImeAction.Next,
                autoCorrect = false,
            ),
            modifier = Modifier
                .fillMaxWidth()
                .onFocusEvent { if (it.isFocused) scrollFieldIntoView() }
                .autofill(
                    autofillTypes = listOf(AutofillType.Username),
                    onFill = { user = it },
                ),
        )
        OutlinedTextField(
            value = password,
            onValueChange = { password = it },
            label = { Text("パスワード") },
            singleLine = true,
            visualTransformation = if (passwordVisible) {
                VisualTransformation.None
            } else {
                PasswordVisualTransformation()
            },
            trailingIcon = {
                IconButton(onClick = { passwordVisible = !passwordVisible }) {
                    Icon(
                        imageVector = if (passwordVisible) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                        contentDescription = if (passwordVisible) "パスワードを隠す" else "パスワードを表示",
                    )
                }
            },
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Password,
                imeAction = ImeAction.Done,
                autoCorrect = false,
            ),
            modifier = Modifier
                .fillMaxWidth()
                .onFocusEvent { if (it.isFocused) scrollFieldIntoView() }
                .autofill(
                    autofillTypes = listOf(AutofillType.Password),
                    onFill = { password = it },
                ),
        )
        Text(
            text = "パスワードは8文字以上で、英大文字・英小文字・数字をそれぞれ1文字以上含めてください。",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        // メール欄は新規登録用。Autofill の Username/Password 判定を乱さないようヒントを付けない。
        OutlinedTextField(
            value = email,
            onValueChange = { email = it },
            label = { Text("メールアドレス（新規登録時・必須）") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Email,
                imeAction = ImeAction.Done,
                autoCorrect = false,
            ),
            modifier = Modifier
                .fillMaxWidth()
                .onFocusEvent { if (it.isFocused) scrollFieldIntoView() },
        )

        vm.authMessage?.let {
            Text(
                text = it,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
            )
        }

        Button(
            onClick = { vm.signIn(user, password) },
            enabled = !vm.authBusy,
            modifier = Modifier.fillMaxWidth(),
        ) {
            if (vm.authBusy) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.onPrimary,
                )
                androidx.compose.foundation.layout.Spacer(modifier = Modifier.size(8.dp))
            }
            Text(if (vm.authBusy) "処理中…" else "ログイン")
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            androidx.compose.material3.Checkbox(checked = agreeTerms, onCheckedChange = { agreeTerms = it })
            Column {
                Text(
                    text = "利用規約に同意し、不適切な投稿（誹謗中傷・わいせつ・暴力・スパム等）を行いません（新規登録時・必須）",
                    style = MaterialTheme.typography.labelMedium,
                )
                Text(
                    text = "利用規約を読む",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .clickable { openUrl(context, TERMS_URL) }
                        .padding(vertical = 4.dp),
                )
            }
        }
        OutlinedButton(
            onClick = { vm.signUp(user, password, email) },
            enabled = !vm.authBusy && agreeTerms,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text("新規登録")
        }

        if (vm.needConfirm) {
            OutlinedTextField(
                value = code,
                onValueChange = { code = it },
                label = { Text("確認コード") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Button(
                onClick = { vm.confirmSignUp(user, code, password) },
                enabled = !vm.authBusy,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("確認する")
            }
        }

        // ---- パスワード再設定(Web版 reset-password.tsx) ----
        TextButton(
            onClick = {
                showReset = !showReset
                vm.clearPasswordReset()
            },
            enabled = !vm.authBusy && !vm.resetBusy,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(if (showReset) "パスワード再設定を閉じる" else "パスワードをお忘れですか")
        }

        if (showReset) {
            Text(
                text = "パスワード再設定",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            if (!vm.resetCodeSent) {
                Text(
                    text = "登録したユーザー名を入力してください。確認コードをメールで送信します。",
                    style = MaterialTheme.typography.bodySmall,
                )
                Button(
                    onClick = { vm.requestPasswordReset(user) },
                    enabled = !vm.resetBusy,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(if (vm.resetBusy) "送信中…" else "確認コードを送信")
                }
            } else {
                OutlinedTextField(
                    value = code,
                    onValueChange = { code = it },
                    label = { Text("確認コード") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = newPassword,
                    onValueChange = { newPassword = it },
                    label = { Text("新しいパスワード") },
                    singleLine = true,
                    visualTransformation = if (newPasswordVisible) {
                        VisualTransformation.None
                    } else {
                        PasswordVisualTransformation()
                    },
                    trailingIcon = {
                        IconButton(onClick = { newPasswordVisible = !newPasswordVisible }) {
                            Icon(
                                imageVector = if (newPasswordVisible) {
                                    Icons.Filled.VisibilityOff
                                } else {
                                    Icons.Filled.Visibility
                                },
                                contentDescription = if (newPasswordVisible) {
                                    "パスワードを隠す"
                                } else {
                                    "パスワードを表示"
                                },
                            )
                        }
                    },
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password,
                        imeAction = ImeAction.Done,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .autofill(
                            autofillTypes = listOf(AutofillType.NewPassword),
                            onFill = { newPassword = it },
                        ),
                )
                Text(
                    text = "パスワードは8文字以上で、英大文字・英小文字・数字をそれぞれ1文字以上含めてください。",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Button(
                    onClick = { vm.confirmPasswordReset(user, code, newPassword) },
                    enabled = !vm.resetBusy,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(if (vm.resetBusy) "変更中…" else "パスワードを変更")
                }
            }
            vm.resetMessage?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}

/** 利用規約(tripqot.com/terms) */
const val TERMS_URL = "https://tripqot.com/terms"
