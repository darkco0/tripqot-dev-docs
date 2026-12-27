package com.tripqot.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.viewmodel.compose.viewModel
import com.tripqot.app.ui.AppRoute
import com.tripqot.app.ui.AppUpdatePrompt
import com.tripqot.app.ui.AppViewModel
import com.tripqot.app.ui.AiChatScreen
import com.tripqot.app.ui.AuthScreen
import com.tripqot.app.ui.BbsChannelScreen
import com.tripqot.app.ui.BbsHomeScreen
import com.tripqot.app.ui.BbsTopicScreen
import com.tripqot.app.ui.CommentedPlansScreen
import com.tripqot.app.ui.FeatureRequestScreen
import com.tripqot.app.ui.HomeScreen
import com.tripqot.app.ui.LikedPlansScreen
import com.tripqot.app.ui.LocalAppLanguage
import com.tripqot.app.ui.NoticesScreen
import com.tripqot.app.ui.NotificationsScreen
import com.tripqot.app.ui.ProfileEditScreen
import com.tripqot.app.ui.SettingsScreen
import com.tripqot.app.ui.TripCreateScreen
import com.tripqot.app.ui.TripDetailScreen
import com.tripqot.app.ui.TripEditScreen
import com.tripqot.app.ui.TripqotTheme
import com.tripqot.app.ui.UserPageScreen
import com.tripqot.app.ui.WithdrawalScreen
import com.tripqot.app.ui.offerSavePassword
import com.tripqot.app.ui.t

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            TripqotTheme {
                Box(modifier = Modifier.fillMaxSize()) {
                    TripqotApp()
                    AppUpdatePrompt()
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TripqotApp(vm: AppViewModel = viewModel()) {
    val route = vm.route
    val isTab = route is AppRoute.Home || route is AppRoute.Bbs || route is AppRoute.Account

    // 物理的な「戻る」キーで前の画面へ戻る（ルート画面ではシステムに任せて終了）
    BackHandler(enabled = vm.canGoBack) { vm.goBack() }

    // アプリが前面に復帰した時、ホーム表示中なら最新の旅程を読み込み直す
    // (バックグラウンドから再開した時に古い一覧が残るのを防ぐ)
    val lifecycleOwner = LocalLifecycleOwner.current
    var skippedFirstResume by remember { mutableStateOf(false) }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                if (!skippedFirstResume) {
                    skippedFirstResume = true
                } else {
                    if (vm.route is AppRoute.Home) vm.refreshHome()
                    // バックグラウンドから復帰した時に未読通知の有無を最新化する
                    // (Web版 header.tsx は表示ごとに判定する。通知アイコンの未読ドットを更新)
                    vm.refreshNotificationBadge()
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // ログイン/登録などの結果を必ず見えるようにスナックバーで表示する
    // アカウント画面ではフォーム内にも表示するため、ここでは消さない（次の操作で上書き）
    val snackbarHostState = remember { SnackbarHostState() }
    val authMessage = vm.authMessage
    LaunchedEffect(authMessage) {
        if (!authMessage.isNullOrBlank()) {
            snackbarHostState.showSnackbar(
                message = authMessage,
                duration = SnackbarDuration.Long,
            )
        }
    }

    // ログイン/登録成功後は、どの画面へ遷移していてもシステムへ「パスワードを保存しますか」を出す。
    // (ログイン画面からログインするとホームへ切り替わるため、画面側ではなくここで一元処理する)
    val context = LocalContext.current
    val pendingPasswordSave = vm.pendingPasswordSave
    LaunchedEffect(pendingPasswordSave) {
        val pending = pendingPasswordSave ?: return@LaunchedEffect
        offerSavePassword(context, pending.first, pending.second)
        vm.clearPendingPasswordSave()
    }

    // キーボード表示中は下部タブを隠して入力欄のスペースを確保する
    val imeVisible = WindowInsets.ime.getBottom(LocalDensity.current) > 0

    // 画面内の固定文言を設定言語で描画するため、現在の言語を配下に配る。
    CompositionLocalProvider(LocalAppLanguage provides vm.appLanguage) {
    if (!vm.authChecked) {
        // 起動時の認証状態を判定中。未判定のうちにログイン画面を出すとログイン済みにも
        // 一瞬ちらつくため、判定が終わるまでは待機表示を出す。
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center,
        ) {
            CircularProgressIndicator()
        }
    } else if (vm.username == null) {
        // 未ログイン時はトップバー・下部タブを出さず、ログイン画面のみを表示する。
        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .imePadding(),
            ) {
                AuthScreen(vm)
            }
        }
    } else {
    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            if (isTab) {
                CenterAlignedTopAppBar(
                    title = {
                        Image(
                            painter = painterResource(id = R.drawable.logo_tripqot),
                            contentDescription = "tripqot",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.height(28.dp),
                        )
                    },
                    actions = {
                        if (vm.username != null) {
                            IconButton(onClick = { vm.navigate(AppRoute.Notifications) }) {
                                BadgedBox(
                                    badge = {
                                        // 未読時は視認しやすい大きさの赤丸を出す(既定のドットは小さすぎた)
                                        if (vm.hasUnreadNotifications) {
                                            Badge(
                                                modifier = Modifier.size(12.dp),
                                                containerColor = MaterialTheme.colorScheme.error,
                                            )
                                        }
                                    },
                                ) {
                                    Icon(Icons.Filled.Notifications, contentDescription = t("title_notifications"))
                                }
                            }
                        }
                    },
                )
            } else {
                TopAppBar(
                    title = { Text(subRouteTitle(route)) },
                    navigationIcon = {
                        IconButton(onClick = { vm.goBack() }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = t("nav_back"))
                        }
                    },
                )
            }
        },
        bottomBar = {
            if (isTab && !imeVisible) {
                NavigationBar {
                    NavigationBarItem(
                        selected = route is AppRoute.Home,
                        onClick = { vm.selectTab(AppRoute.Home) },
                        icon = { Icon(Icons.Filled.Home, contentDescription = t("tab_home")) },
                        label = { Text(t("tab_home")) },
                    )
                    NavigationBarItem(
                        selected = route is AppRoute.Bbs,
                        onClick = { vm.selectTab(AppRoute.Bbs) },
                        icon = { Icon(Icons.Filled.Forum, contentDescription = t("tab_bbs")) },
                        label = { Text(t("tab_bbs")) },
                    )
                    NavigationBarItem(
                        selected = route is AppRoute.Account,
                        onClick = { vm.selectTab(AppRoute.Account) },
                        icon = { Icon(Icons.Filled.Person, contentDescription = t("tab_account")) },
                        label = { Text(t("tab_account")) },
                    )
                }
            }
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding(),
        ) {
            when (route) {
                AppRoute.Home -> HomeScreen(vm)
                AppRoute.Bbs -> BbsHomeScreen(vm)
                AppRoute.Account -> AuthScreen(vm)
                AppRoute.Notifications -> NotificationsScreen(vm)
                AppRoute.TripCreate -> TripCreateScreen(vm)
                is AppRoute.BbsChannel -> BbsChannelScreen(vm, route)
                is AppRoute.BbsTopic -> BbsTopicScreen(vm, route)
                is AppRoute.TripDetail -> TripDetailScreen(vm, route)
                is AppRoute.TripEdit -> TripEditScreen(vm, route)
                AppRoute.AiChat -> AiChatScreen(vm)
                is AppRoute.UserPage -> UserPageScreen(vm, route)
                AppRoute.LikedPlans -> LikedPlansScreen(vm)
                AppRoute.CommentedPlans -> CommentedPlansScreen(vm)
                AppRoute.ProfileEdit -> ProfileEditScreen(vm)
                AppRoute.Settings -> SettingsScreen(vm)
                AppRoute.Notices -> NoticesScreen(vm)
                AppRoute.FeatureRequest -> FeatureRequestScreen(vm)
                AppRoute.Withdrawal -> WithdrawalScreen(vm)
            }
        }
    }
    }
    }
}

@Composable
private fun subRouteTitle(route: AppRoute): String = when (route) {
    is AppRoute.TripDetail -> t("title_trip")
    is AppRoute.TripEdit -> t("title_trip_edit")
    AppRoute.TripCreate -> t("title_trip_create")
    AppRoute.Notifications -> t("title_notifications")
    AppRoute.AiChat -> t("title_ai")
    is AppRoute.UserPage -> route.username
    is AppRoute.BbsChannel -> route.channelName
    is AppRoute.BbsTopic -> route.topicTitle.ifBlank { t("title_topic") }
    AppRoute.LikedPlans -> t("title_liked")
    AppRoute.CommentedPlans -> t("title_commented")
    AppRoute.ProfileEdit -> t("title_profile_edit")
    AppRoute.Settings -> t("title_settings")
    AppRoute.Notices -> t("title_notices")
    AppRoute.FeatureRequest -> t("title_feature_request")
    AppRoute.Withdrawal -> t("title_withdrawal")
    else -> "tripqot"
}
