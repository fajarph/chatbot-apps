package com.chatbotai.mobile.ui

import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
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
import com.chatbotai.mobile.ui.materials.MaterialDetailScreen
import com.chatbotai.mobile.ui.materials.MaterialsScreen
import com.chatbotai.mobile.ui.navigation.Routes
import com.chatbotai.mobile.ui.notifications.NotificationsScreen
import com.chatbotai.mobile.ui.onboarding.OnboardingScreen
import com.chatbotai.mobile.ui.profile.EditProfileScreen
import com.chatbotai.mobile.ui.profile.ProfileScreen
import com.chatbotai.mobile.ui.search.SearchScreen
import com.chatbotai.mobile.ui.settings.SettingsScreen
import com.chatbotai.mobile.ui.splash.SplashScreen
import com.chatbotai.mobile.ui.theme.NetbotTheme

@Composable
fun NetbotApp(
    appViewModel: AppViewModel = viewModel(),
) {
    val settings by appViewModel.settings.collectAsStateWithLifecycle()
    val profile by appViewModel.profile.collectAsStateWithLifecycle()
    val notifications by appViewModel.notifications.collectAsStateWithLifecycle()
    val savedMaterials by appViewModel.savedMaterials.collectAsStateWithLifecycle()
    val context = LocalContext.current

    val container = remember(context) {
        (context.applicationContext as NetbotApplication).container
    }
    val authViewModel: AuthViewModel = viewModel(factory = AuthViewModel.factory(container))
    val chatViewModel: ChatViewModel = viewModel(factory = ChatViewModel.factory(container))
    val authState by authViewModel.state.collectAsStateWithLifecycle()
    val chatState by chatViewModel.uiState.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()

    var startRoute by remember { mutableStateOf<String?>(null) }
    var startupFailed by remember { mutableStateOf(false) }
    var startupAttempt by remember { mutableStateOf(0) }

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
                    onRefresh = chatViewModel::refreshSessions,
                    onDeleteSession = { session -> chatViewModel.deleteSession(session.id) },
                    onDismissError = chatViewModel::clearHistoryError,
                )
            }

            composable(Routes.Search) {
                SearchScreen(
                    hits = appViewModel.searchHits,
                    onBack = { navController.popBackStack() },
                    // Pencarian percakapan masih data contoh (di luar scope v1,
                    // keputusan #6): jangan buka thread palsu.
                    onOpenHit = { demoToast(context) },
                )
            }

            composable(Routes.Materials) {
                MaterialsScreen(
                    materials = appViewModel.materials,
                    savedIds = savedMaterials,
                    onBack = { navController.popBackStack() },
                    onOpenMaterial = { material ->
                        navController.navigate(Routes.materialDetail(material.id))
                    },
                )
            }

            composable(Routes.MaterialDetail) { entry ->
                val material = appViewModel.materialById(entry.arguments?.getString("materialId"))
                if (material == null) {
                    androidx.compose.runtime.LaunchedEffect(Unit) {
                        navController.popBackStack()
                    }
                } else {
                    MaterialDetailScreen(
                        material = material,
                        saved = material.id in savedMaterials,
                        onBack = { navController.popBackStack() },
                        onToggleSaved = { appViewModel.toggleSavedMaterial(material.id) },
                        onExplain = {
                            chatViewModel.newChat()
                            chatViewModel.send("Explain ${material.title} with a simple example.")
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
                    onEditProfile = { navController.navigate(Routes.EditProfile) },
                )
            }

            composable(Routes.EditProfile) {
                EditProfileScreen(
                    profile = profile,
                    onBack = { navController.popBackStack() },
                    onSave = { name, email, focus ->
                        appViewModel.updateProfile(name, email, focus)
                        navController.popBackStack()
                    },
                )
            }

            composable(Routes.Settings) {
                SettingsScreen(
                    settings = settings,
                    unreadNotifications = notifications.count { it.unread },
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
                NotificationsScreen(
                    notifications = notifications,
                    onBack = { navController.popBackStack() },
                    onOpenSettings = { navController.navigate(Routes.Settings) },
                    onMarkAllRead = appViewModel::markAllNotificationsRead,
                )
            }
        }
    }
}

private fun demoToast(context: android.content.Context) {
    Toast.makeText(context, "Belum tersedia di demo ini.", Toast.LENGTH_SHORT).show()
}
