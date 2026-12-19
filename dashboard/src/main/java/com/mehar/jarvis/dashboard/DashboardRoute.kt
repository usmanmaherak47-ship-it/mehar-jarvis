package com.mehar.jarvis.dashboard

/**
 * All 11 primary navigation routes matching the Mehar Jarvis AI Dashboard design.
 */
enum class DashboardRoute(val route: String, val label: String) {
    DASHBOARD("dashboard", "Dashboard"),
    VOICE_ASSISTANT("voice_assistant", "Voice Assistant"),
    LIVE_WORKSPACE("live_workspace", "Live Workspace"),
    TOOLS_AND_AGENTS("tools_agents", "Tools & Agents"),
    BROWSER("browser", "Browser"),
    SCHEDULE("schedule", "Schedule"),
    PROJECTS("projects", "Projects"),
    FILES("files", "Files"),
    MEMORY("memory", "Memory"),
    INTEGRATIONS("integrations", "Integrations"),
    SETTINGS("settings", "Settings")
}
