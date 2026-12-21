package uk.ccez.launcher

import android.content.Context
import android.content.Intent
import android.provider.Settings

data class SettingsPage(val name: String, val action: String)

/** Android's settings screens, found by name. */
val SETTINGS_PAGES: List<SettingsPage> = listOf(
    SettingsPage("Settings", Settings.ACTION_SETTINGS),
    SettingsPage("Wi-Fi", Settings.ACTION_WIFI_SETTINGS),
    SettingsPage("Bluetooth", Settings.ACTION_BLUETOOTH_SETTINGS),
    SettingsPage("Mobile network", Settings.ACTION_NETWORK_OPERATOR_SETTINGS),
    SettingsPage("Data usage", Settings.ACTION_DATA_USAGE_SETTINGS),
    SettingsPage("Airplane mode", Settings.ACTION_AIRPLANE_MODE_SETTINGS),
    SettingsPage("Display", Settings.ACTION_DISPLAY_SETTINGS),
    SettingsPage("Sound", Settings.ACTION_SOUND_SETTINGS),
    SettingsPage("Notifications", Settings.ACTION_ALL_APPS_NOTIFICATION_SETTINGS),
    SettingsPage("Apps", Settings.ACTION_MANAGE_ALL_APPLICATIONS_SETTINGS),
    SettingsPage("Storage", Settings.ACTION_INTERNAL_STORAGE_SETTINGS),
    SettingsPage("Battery", Settings.ACTION_BATTERY_SAVER_SETTINGS),
    SettingsPage("Location", Settings.ACTION_LOCATION_SOURCE_SETTINGS),
    SettingsPage("Security", Settings.ACTION_SECURITY_SETTINGS),
    SettingsPage("Privacy", Settings.ACTION_PRIVACY_SETTINGS),
    SettingsPage("Accessibility", Settings.ACTION_ACCESSIBILITY_SETTINGS),
    SettingsPage("Keyboard", Settings.ACTION_INPUT_METHOD_SETTINGS),
    SettingsPage("Language", Settings.ACTION_LOCALE_SETTINGS),
    SettingsPage("Date and time", Settings.ACTION_DATE_SETTINGS),
    SettingsPage("About phone", Settings.ACTION_DEVICE_INFO_SETTINGS),
    SettingsPage("Home app", Settings.ACTION_HOME_SETTINGS),
    SettingsPage("VPN", Settings.ACTION_VPN_SETTINGS),
    SettingsPage("Hotspot", "android.settings.TETHER_SETTINGS"),
    SettingsPage("Developer options", Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS),
)

fun settingsMatches(query: String): List<SettingsPage> {
    if (query.isBlank()) return emptyList()
    val q = normalized(query)
    return SETTINGS_PAGES.mapNotNull { p -> matchRank(p.name, q).takeIf { it >= 0 }?.let { it to p } }
        .sortedWith(compareBy({ it.first }, { normalized(it.second.name) }))
        .map { it.second }
}

fun openSettingsPage(ctx: Context, page: SettingsPage) {
    runCatching {
        ctx.startActivity(Intent(page.action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }.onFailure {
        runCatching { ctx.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }
}
