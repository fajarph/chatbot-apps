package com.chatbotai.mobile.ui

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.chatbotai.mobile.NetbotApplication
import com.chatbotai.mobile.data.remote.ApiError
import com.chatbotai.mobile.data.remote.ApiResult
import com.chatbotai.mobile.ui.auth.AuthViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.chatbotai.mobile.ui.auth.ForgotPasswordScreen
import com.chatbotai.mobile.ui.auth.LoginScreen
import com.chatbotai.mobile.ui.auth.RegisterScreen
import com.chatbotai.mobile.ui.chat.ChatScreen
import com.chatbotai.mobile.ui.chat.ChatViewModel
import com.chatbotai.mobile.ui.history.HistoryScreen
import com.chatbotai.mobile.ui.materials.RpsTopicDetailScreen
import com.chatbotai.mobile.ui.materials.MaterialsScreen
import com.chatbotai.mobile.ui.materials.MaterialsViewModel
import com.chatbotai.mobile.ui.navigation.Routes
import com.chatbotai.mobile.ui.notifications.NotificationsScreen
import com.chatbotai.mobile.ui.notifications.NotificationsViewModel
import com.chatbotai.mobile.ui.onboarding.OnboardingScreen
import com.chatbotai.mobile.ui.profile.EditProfileScreen
import com.chatbotai.mobile.ui.profile.ProfileEditViewModel
import com.chatbotai.mobile.ui.profile.ProfileScreen
import com.chatbotai.mobile.ui.profile.StudyFocusScreen
import com.chatbotai.mobile.ui.profile.StudyFocusViewModel
import com.chatbotai.mobile.ui.search.SearchScreen
import com.chatbotai.mobile.ui.search.SearchViewModel
import com.chatbotai.mobile.ui.settings.SettingsScreen
import com.chatbotai.mobile.ui.splash.SplashScreen
import com.chatbotai.mobile.ui.theme.NetbotTheme
import com.chatbotai.mobile.data.model.ChatSession

@Composable
fun NetbotApp() {
    val context = LocalContext.current
    val container = remember(context) {
        (context.applicationContext as NetbotApplication).container
    }
    val appViewModel: AppViewModel = viewModel(factory = AppViewModel.factory(container))

    val settings by appViewModel.settings.collectAsStateWithLifecycle()
    val profile by appViewModel.profile.collectAsStateWithLifecycle()

    val authViewModel: AuthViewModel = viewModel(factory = AuthViewModel.factory(container))
    val chatViewModel: ChatViewModel = viewModel(factory = ChatViewModel.factory(container))
    val searchViewModel: SearchViewModel = viewModel(factory = SearchViewModel.factory(container))
    val materialsViewModel: MaterialsViewModel = viewModel(factory = MaterialsViewModel.factory(container))
    val notificationsViewModel: NotificationsViewModel =
        viewModel(factory = NotificationsViewModel.factory(container))
    val profileEditViewModel: ProfileEditViewModel =
        viewModel(factory = ProfileEditViewModel.factory(container))
    val studyFocusViewModel: StudyFocusViewModel =
        viewModel(factory = StudyFocusViewModel.factory(container))
    val authState by authViewModel.state.collectAsStateWithLifecycle()
    val chatState by chatViewModel.uiState.collectAsStateWithLifecycle()
    val notificationsState by notificationsViewModel.state.collectAsStateWithLifecycle()
    val profileEditState by profileEditViewModel.state.collectAsStateWithLifecycle()
    val studyFocusState by studyFocusViewModel.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()

    var startRoute by remember { mutableStateOf<String?>(null) }
    var startupFailed by remember { mutableStateOf(false) }
    var startupAttempt by remember { mutableStateOf(0) }

    val session by container.sessionManager.session.collectAsStateWithLifecycle()

    // Profil mengikuti akun yang login; logout mengosongkannya.
    LaunchedEffect(
        session?.userId,
        session?.name,
        session?.email,
        session?.focusCourse,
        session?.avatarUrl,
    ) {
        val currentSession = session
        if (currentSession == null) {
            appViewModel.clearProfile()
        } else {
            appViewModel.syncSessionProfile(
                name = currentSession.name,
                email = currentSession.email,
                focusCourse = currentSession.focusCourse,
                avatarUrl = currentSession.avatarUrl,
            )
        }
    }

    // Notifikasi real: muat setelah login, bersihkan saat logout.
    LaunchedEffect(session?.userId) {
        if (session == null) {
            notificationsViewModel.clear()
        } else {
            notificationsViewModel.load()
        }
    }

    // Auto-reconnect global: berlaku dari layar mana pun, bukan hanya Chat.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, startRoute, session?.userId) {
        val observer = LifecycleEventObserver { _, event ->
            if (
                event == Lifecycle.Event.ON_START &&
                startRoute == Routes.Chat &&
                session != null
            ) {
                chatViewModel.onAppForeground()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    NetbotTheme(themeMode = settings.themeMode) {
        val navController = rememberNavController()

        fun clearStackTo(route: String) {
            navController.navigate(route) {
                popUpTo(navController.graph.id) { inclusive = true }
                launchSingleTop = true
            }
        }

        fun returnToChat() {
            if (!navController.popBackStack(Routes.Chat, inclusive = false)) {
                clearStackTo(Routes.Chat)
            }
        }

        NavHost(
            navController = navController,
            startDestination = Routes.Splash,
        ) {
            composable(Routes.Splash) {
                SplashScreen(
                    showRetry = startupFailed,
                    onRetry = {
                        startupFailed = false
                        startupAttempt += 1
                    },
                )

                LaunchedEffect(startupAttempt) {
                    startupFailed = false
                    val startedAt = System.currentTimeMillis()

                    container.sessionManager.restore()
                    val token = container.sessionManager.currentToken()

                    val destination = if (token == null) {
                        Routes.Onboarding
                    } else {
                        when (val result = container.authRepository.me()) {
                            is ApiResult.Success -> Routes.Chat
                            is ApiResult.Failure -> if (result.error is ApiError.Unauthorized) {
                                Routes.Login
                            } else {
                                // Jaringan/5xx: token TIDAK dihapus, tampilkan coba lagi.
                                startupFailed = true
                                null
                            }
                        }
                    }

                    val elapsed = System.currentTimeMillis() - startedAt
                    if (elapsed < 1200L) delay(1200L - elapsed)

                    if (destination != null) startRoute = destination
                }

                LaunchedEffect(startRoute) {
                    val route = startRoute ?: return@LaunchedEffect
                    startRoute = null
                    navController.navigate(route) {
                        popUpTo(Routes.Splash) { inclusive = true }
                    }
                }
            }

            composable(Routes.Onboarding) {
                OnboardingScreen(
                    onGetStarted = { navController.navigate(Routes.Register) },
                    onLogIn = { navController.navigate(Routes.Login) },
                    onExplore = { clearStackTo(Routes.Chat) },
                )
            }

            composable(Routes.Login) {
                LoginScreen(
                    onBack = { navController.popBackStack() },
                    onLogIn = { email, password -> authViewModel.login(email, password) },
                    onForgotPassword = { navController.navigate(Routes.ForgotPassword) },
                    onCreateAccount = { navController.navigate(Routes.Register) },
                    onHelp = { demoToast(context) },
                    isSubmitting = authState.isLoading,
                    errorMessage = authState.error,
                )

                LaunchedEffect(authState.isSuccess) {
                    if (authState.isSuccess) {
                        authViewModel.consumeSuccess()
                        // Respons login mungkin belum memuat fokus/avatar.
                        appViewModel.refreshProfile()
                        clearStackTo(Routes.Chat)
                    }
                }
            }

            composable(Routes.Register) {
                RegisterScreen(
                    onBack = { navController.popBackStack() },
                    onCreateAccount = { name, email, password ->
                        authViewModel.register(name, email, password)
                    },
                    onLogIn = { navController.navigate(Routes.Login) },
                    onHelp = { demoToast(context) },
                    isSubmitting = authState.isLoading,
                    errorMessage = authState.error,
                )

                LaunchedEffect(authState.isSuccess) {
                    if (authState.isSuccess) {
                        authViewModel.consumeSuccess()
                        // Respons login mungkin belum memuat fokus/avatar.
                        appViewModel.refreshProfile()
                        clearStackTo(Routes.Chat)
                    }
                }
            }

            composable(Routes.ForgotPassword) {
                ForgotPasswordScreen(
                    onBack = { navController.popBackStack() },
                    onSendResetLink = {
                        Toast.makeText(
                            context,
                            "Tautan reset dikirim (demo).",
                            Toast.LENGTH_SHORT,
                        ).show()
                        navController.popBackStack()
                    },
                    onContactSupport = { demoToast(context) },
                    onHelp = { demoToast(context) },
                )
            }

            composable(Routes.Chat) {
                ChatScreen(
                    profile = profile,
                    suggestions = appViewModel.suggestions,
                    onOpenHistory = { navController.navigate(Routes.History) },
                    onOpenSearch = { navController.navigate(Routes.Search) },
                    onOpenMaterials = { navController.navigate(Routes.Materials) },
                    onOpenSettings = { navController.navigate(Routes.Settings) },
                    onOpenProfile = { navController.navigate(Routes.Profile) },
                    viewModel = chatViewModel,
                )
            }

            composable(Routes.History) {
                LaunchedEffect(Unit) { chatViewModel.refreshSessions() }

                HistoryScreen(
                    sessions = chatState.sessions,
                    isLoading = chatState.isLoadingSessions,
                    errorMessage = chatState.historyError,
                    deletingSessionId = chatState.deletingSessionId,
                    onBack = { navController.popBackStack() },
                    onOpenSearch = { navController.navigate(Routes.Search) },
                    onOpenSession = { session ->
                        chatViewModel.openSession(session)
                        returnToChat()
                    },
                    onNewChat = {
                        chatViewModel.newChat()
                        returnToChat()
                    },
                    onRefresh = chatViewModel::retryAfterReconnect,
                    onDeleteSession = { session -> chatViewModel.deleteSession(session.id) },
                    onDismissError = chatViewModel::clearHistoryError,
                )
            }

            composable(Routes.Search) {
                SearchScreen(
                    viewModel = searchViewModel,
                    onBack = { navController.popBackStack() },
                    onOpenHit = { hit ->
                        chatViewModel.openSession(
                            ChatSession(
                                id = hit.sessionId,
                                title = hit.sessionTitle,
                                group = hit.group,
                                time = hit.time,
                                preview = hit.snippet,
                            ),
                        )
                        returnToChat()
                    },
                )
            }

            composable(Routes.Materials) {
                val materialsState by materialsViewModel.state.collectAsStateWithLifecycle()

                LaunchedEffect(Unit) { materialsViewModel.load() }

                MaterialsScreen(
                    state = materialsState,
                    onBack = { navController.popBackStack() },
                    onOpenTopic = { topic ->
                        navController.navigate(Routes.topicDetail(topic.id))
                    },
                    onRetry = materialsViewModel::retry,
                )
            }

            composable(Routes.TopicDetail) { entry ->
                val topicId = entry.arguments?.getString("topicId")?.toLongOrNull()
                val topic = topicId?.let { materialsViewModel.topicById(it) }

                if (topic == null) {
                    LaunchedEffect(Unit) { navController.popBackStack() }
                } else {
                    RpsTopicDetailScreen(
                        topic = topic,
                        onBack = { navController.popBackStack() },
                        onExplain = {
                            chatViewModel.newChat()
                            chatViewModel.selectTopic(topic)
                            chatViewModel.send("Jelaskan materi ini")
                            returnToChat()
                        },
                    )
                }
            }

            composable(Routes.Profile) {
                ProfileScreen(
                    profile = profile,
                    onBack = { navController.popBackStack() },
                    onOpenSettings = { navController.navigate(Routes.Settings) },
                    onOpenStudyFocus = { navController.navigate(Routes.StudyFocus) },
                    onEditProfile = { navController.navigate(Routes.EditProfile) },
                )
            }

            composable(Routes.StudyFocus) {
                LaunchedEffect(Unit) { studyFocusViewModel.load() }

                LaunchedEffect(studyFocusState.saved) {
                    studyFocusState.saved?.let { saved ->
                        appViewModel.updateProfile(profile.name, profile.email, saved.courseName)
                        studyFocusViewModel.consumeSaved()
                        Toast.makeText(
                            context,
                            "Fokus belajar diperbarui.",
                            Toast.LENGTH_SHORT,
                        ).show()
                        navController.popBackStack()
                    }
                }

                StudyFocusScreen(
                    state = studyFocusState,
                    onBack = { navController.popBackStack() },
                    onSelectCourse = studyFocusViewModel::selectCourse,
                    onRetry = studyFocusViewModel::retry,
                    onSave = studyFocusViewModel::save,
                )
            }

            composable(Routes.EditProfile) {
                LaunchedEffect(profileEditState.saved) {
                    profileEditState.saved?.let { saved ->
                        appViewModel.updateProfile(saved.name, saved.email, saved.focus)
                        profileEditViewModel.consumeSaved()
                        navController.popBackStack()
                    }
                }

                LaunchedEffect(profileEditState.uploadedAvatarUrl) {
                    val avatarUrl = profileEditState.uploadedAvatarUrl ?: return@LaunchedEffect
                    appViewModel.updateAvatar(avatarUrl)
                    profileEditViewModel.consumeUploadedAvatar()
                    Toast.makeText(context, "Foto profil diperbarui.", Toast.LENGTH_SHORT).show()
                }

                LaunchedEffect(profileEditState.avatarError) {
                    val message = profileEditState.avatarError ?: return@LaunchedEffect
                    profileEditViewModel.consumeAvatarError()
                    Toast.makeText(context, message, Toast.LENGTH_LONG).show()
                }

                EditProfileScreen(
                    profile = profile,
                    isSaving = profileEditState.isSaving,
                    isUploadingAvatar = profileEditState.isUploadingAvatar,
                    error = profileEditState.error,
                    onBack = { navController.popBackStack() },
                    onSave = { name, email, focus ->
                        profileEditViewModel.save(name, email, focus, profile.focus)
                    },
                    onPickAvatar = profileEditViewModel::uploadAvatar,
                    onOpenStudyFocus = { navController.navigate(Routes.StudyFocus) },
                    onClearError = profileEditViewModel::clearError,
                )
            }

            composable(Routes.Settings) {
                SettingsScreen(
                    settings = settings,
                    unreadNotifications = notificationsState.unread,
                    onBack = { navController.popBackStack() },
                    onThemeChange = appViewModel::setThemeMode,
                    onStudyRemindersChange = appViewModel::setStudyReminders,
                    onSaveHistoryChange = appViewModel::setSaveChatHistory,
                    onLanguageChange = appViewModel::setLanguage,
                    onOpenNotifications = { navController.navigate(Routes.Notifications) },
                    onLogOut = {
                        scope.launch { container.sessionManager.clear() }
                        clearStackTo(Routes.Login)
                    },
                )
            }

            composable(Routes.Notifications) {
                LaunchedEffect(Unit) { notificationsViewModel.load() }

                NotificationsScreen(
                    state = notificationsState,
                    onBack = { navController.popBackStack() },
                    onOpenSettings = { navController.navigate(Routes.Settings) },
                    onMarkAllRead = notificationsViewModel::markAllRead,
                    onRead = notificationsViewModel::markRead,
                    onRetry = { notificationsViewModel.load(force = true) },
                )
            }
        }
    }
}

private fun demoToast(context: android.content.Context) {
    Toast.makeText(context, "Belum tersedia di demo ini.", Toast.LENGTH_SHORT).show()
}

/** Tipe file yang bisa dipilih; backend tetap memvalidasi ulang ekstensi/MIME. */
private val MATERIAL_MIME_TYPES = arrayOf(
    "application/pdf",
    "application/msword",
    "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
    "application/vnd.ms-powerpoint",
    "application/vnd.openxmlformats-officedocument.presentationml.presentation",
)
