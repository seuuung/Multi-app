package com.multiclone.app.domain.model

data class WebServicePreset(
    val id: String,
    val name: String,
    val url: String,
    val category: String,
    val accentColorHex: Long,
    val defaultDesktopMode: Boolean = false
)

object WebServicePresets {
    val all: List<WebServicePreset> = listOf(
        WebServicePreset(
            id = "instagram",
            name = "Instagram",
            url = "https://www.instagram.com/",
            category = "SNS",
            accentColorHex = 0xFFE1306C
        ),
        WebServicePreset(
            id = "x",
            name = "X (Twitter)",
            url = "https://x.com/",
            category = "SNS",
            accentColorHex = 0xFF111827
        ),
        WebServicePreset(
            id = "telegram_web",
            name = "Telegram Web",
            url = "https://web.telegram.org/k/",
            category = "메신저",
            accentColorHex = 0xFF0088CC
        ),
        WebServicePreset(
            id = "discord_web",
            name = "Discord Web",
            url = "https://discord.com/app",
            category = "커뮤니티",
            accentColorHex = 0xFF5865F2,
            defaultDesktopMode = true
        ),
        WebServicePreset(
            id = "notion",
            name = "Notion",
            url = "https://www.notion.so/",
            category = "업무",
            accentColorHex = 0xFF1F2937
        ),
        WebServicePreset(
            id = "slack_web",
            name = "Slack Web",
            url = "https://app.slack.com/client",
            category = "업무",
            accentColorHex = 0xFF4A154B,
            defaultDesktopMode = true
        ),
        WebServicePreset(
            id = "naver",
            name = "네이버",
            url = "https://m.naver.com/",
            category = "포털",
            accentColorHex = 0xFF03C75A
        ),
        WebServicePreset(
            id = "gmail_web",
            name = "Gmail",
            url = "https://mail.google.com/",
            category = "업무",
            accentColorHex = 0xFFEA4335
        )
    )
}
