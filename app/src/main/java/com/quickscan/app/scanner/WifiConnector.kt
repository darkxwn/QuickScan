package com.quickscan.app.scanner

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.wifi.WifiNetworkSuggestion
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.annotation.RequiresApi
import com.quickscan.app.R
import com.quickscan.app.model.WifiDetails
import com.quickscan.app.model.WifiSecurityType

object WifiConnector {

    /**
     * Builds the system "Add Wi-Fi network" Intent on Android 11+ (API 30+),
     * or returns null for WEP / pre-API-30 devices where we fall back to Wi-Fi settings.
     */
    fun buildAddNetworkIntent(wifi: WifiDetails): Intent? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
        if (wifi.ssid.isBlank()) return null
        if (wifi.securityType == WifiSecurityType.WEP) return null

        val suggestion = buildSuggestion(wifi) ?: return null
        return Intent(Settings.ACTION_WIFI_ADD_NETWORKS).apply {
            putParcelableArrayListExtra(
                Settings.EXTRA_WIFI_NETWORK_LIST,
                arrayListOf(suggestion),
            )
        }
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private fun buildSuggestion(wifi: WifiDetails): WifiNetworkSuggestion? {
        val builder = WifiNetworkSuggestion.Builder()
            .setSsid(wifi.ssid)

        if (wifi.isHidden) {
            builder.setIsHiddenSsid(true)
        }

        val password = wifi.password
        when (wifi.securityType) {
            WifiSecurityType.OPEN -> Unit
            WifiSecurityType.WPA2 -> {
                if (password.isNullOrEmpty()) return null
                builder.setWpa2Passphrase(password)
            }
            WifiSecurityType.WPA3 -> {
                if (password.isNullOrEmpty()) return null
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    builder.setWpa3Passphrase(password)
                } else {
                    builder.setWpa2Passphrase(password)
                }
            }
            WifiSecurityType.WEP -> return null
        }

        return builder.build()
    }

    fun openWifiSettingsFallback(context: Context, wifi: WifiDetails) {
        if (!wifi.password.isNullOrEmpty()) {
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            clipboard?.setPrimaryClip(ClipData.newPlainText("Wi-Fi Password", wifi.password))
            Toast.makeText(
                context,
                context.getString(R.string.wifi_password_copied_open_settings, wifi.ssid),
                Toast.LENGTH_LONG,
            ).show()
        }

        val settingsIntent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            Intent(Settings.Panel.ACTION_WIFI)
        } else {
            Intent(Settings.ACTION_WIFI_SETTINGS)
        }

        try {
            context.startActivity(settingsIntent)
        } catch (_: ActivityNotFoundException) {
            runCatching {
                context.startActivity(Intent(Settings.ACTION_WIFI_SETTINGS))
            }
        }
    }
}
