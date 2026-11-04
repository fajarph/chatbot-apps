package com.chatbotai.mobile.ui

import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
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
    chatViewModel: ChatViewModel = viewModel(),
) {
    val settings by appViewModel.settings.collectAsStateWithLifecycle()
    val profile by appViewModel.profile.collectAsStateWithLifecycle()
    val notifications by appViewModel.notifications.collectAsStateWithLifecycle()
    val savedMaterials by appViewModel.savedMaterials.collectAsStateWithLifecycle()
    val context = LocalContext.current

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
                    onFinished = {
                        navController.navigate(Routes.Onboarding) {
                            popUpTo(Routes.Splash) { inclusive = true }
                        }
                    },
                )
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
                    onLogIn = { clearStackTo(Routes.Chat) },
                    onForgotPassword = { navController.navigate(Routes.ForgotPassword) },
                    onCreateAccount = { navController.navigate(Routes.Register) },
                    onHelp = { demoToast(context) },
                )
            }

            composable(Routes.Register) {
                RegisterScreen(
                    onBack = { navController.popBackStack() },
                    onCreateAccount = { clearStackTo(Routes.Chat) },
                    onLogIn = { navController.navigate(Routes.Login) },
                    onHelp = { demoToast(context) },
                )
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
                    conversations = appViewModel.conversations,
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
                HistoryScreen(
                    conversations = appViewModel.conversations,
                    onBack = { navController.popBackStack() },
                    onOpenSearch = { navController.navigate(Routes.Search) },
                    onOpenConversation = { conversation ->
                        chatViewModel.openConversation(conversation)
                        returnToChat()
                    },
                    onNewChat = {
                        chatViewModel.newChat()
                        returnToChat()
                    },
                )
            }

            composable(Routes.Search) {
                SearchScreen(
                    hits = appViewModel.searchHits,
                    onBack = { navController.popBackStack() },
                    onOpenHit = { hit ->
                        chatViewModel.openConversation(hit.conversation)
                        returnToChat()
                    },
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
                    onLogOut = { clearStackTo(Routes.Login) },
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
