package com.chatbotai.mobile.ui.navigation

object Routes {
    const val Splash = "splash"
    const val Onboarding = "onboarding"
    const val Login = "login"
    const val Register = "register"
    const val ForgotPassword = "forgot-password"
    const val Chat = "chat"
    const val History = "history"
    const val Search = "search"
    const val Materials = "materials"
    const val TopicDetail = "topic/{topicId}"
    const val MaterialDetail = "material/{materialId}"
    const val Profile = "profile"
    const val EditProfile = "edit-profile"
    const val StudyFocus = "study-focus"
    const val Settings = "settings"
    const val Notifications = "notifications"

    fun materialDetail(materialId: String): String = "material/$materialId"

    fun topicDetail(topicId: Long): String = "topic/$topicId"
}
