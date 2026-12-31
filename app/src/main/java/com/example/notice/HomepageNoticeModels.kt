package com.example.notice

enum class HomepageNoticeSize {
    COMPACT,
    STANDARD,
    EXPANDED,
    DIALOG
}

enum class HomepageNoticeIcon {
    NONE,
    HEART,
    SPARKLES,
    MEGAPHONE,
    INFO,
    GIFT
}

enum class HomepageNoticeActionType {
    OPEN_URL,
    COPY_TEXT,
    OPEN_SUPPORT_SHEET
}

data class HomepageNoticeButton(
    val label: String,
    val action: HomepageNoticeActionType,
    val url: String = "",
    val copyValue: String = ""
)

data class HomepageNoticeManifest(
    val active: Boolean,
    val id: String,
    val size: HomepageNoticeSize,
    val maxHeightFraction: Float, // 0f means use preset default; otherwise clamped 0.25f..0.88f
    val icon: HomepageNoticeIcon,
    val badge: String,
    val title: String,
    val body: String,
    val bullets: List<String>,
    val footerNote: String,
    val primaryButton: HomepageNoticeButton?,
    val secondaryButton: HomepageNoticeButton?,
    val ignoreLabel: String,
    val minVersionCode: Int,
    val maxVersionCode: Int,
    val minDaysInstalled: Int,
    val expiresAt: String
)
