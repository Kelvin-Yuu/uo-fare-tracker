package com.kelvinyuu.uofaretracker

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.browser.customtabs.CustomTabColorSchemeParams
import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.runtime.mutableStateOf
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
import androidx.core.os.LocaleListCompat
import androidx.lifecycle.lifecycleScope
import com.kelvinyuu.uofaretracker.core.domain.model.AppLanguage
import com.kelvinyuu.uofaretracker.core.notification.UoNotificationDispatcher
import com.kelvinyuu.uofaretracker.core.preferences.UserPreferencesStore
import com.kelvinyuu.uofaretracker.ui.navigation.UoAppRoot
import com.kelvinyuu.uofaretracker.ui.theme.UoFareTrackerTheme
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@AndroidEntryPoint
class MainActivity : AppCompatActivity() {

    @Inject
    lateinit var userPreferencesStore: UserPreferencesStore

    private val sharedIncomingTextState = mutableStateOf<String?>(null)
    private val sharedIncomingImageUriState = mutableStateOf<Uri?>(null)
    private val pendingNavRouteState = mutableStateOf<String?>(null)

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) {
        // Permission outcome is reflected live in Settings -> HyperOS / MIUI guide.
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        if (savedInstanceState == null) {
            applyStoredLocaleIfNeeded()
            requestNotificationPermissionOnFirstLaunch()
            handleIncomingIntent(intent)
        }

        setContent {
            UoFareTrackerTheme {
                UoAppRoot(
                    onOpenUrl = ::openExternalUrl,
                    sharedIncomingText = sharedIncomingTextState.value,
                    onConsumeSharedText = { sharedIncomingTextState.value = null },
                    sharedIncomingImageUri = sharedIncomingImageUriState.value,
                    onConsumeSharedImageUri = { sharedIncomingImageUriState.value = null },
                    pendingNavRoute = pendingNavRouteState.value,
                    onConsumeNavRoute = { pendingNavRouteState.value = null },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun applyStoredLocaleIfNeeded() {
        if (!AppCompatDelegate.getApplicationLocales().isEmpty) return
        lifecycleScope.launch {
            val language = runCatching { userPreferencesStore.getSnapshot().language }
                .getOrDefault(AppLanguage.SYSTEM)
            if (language != AppLanguage.SYSTEM && language.languageTag.isNotBlank()) {
                withContext(Dispatchers.Main) {
                    if (AppCompatDelegate.getApplicationLocales().isEmpty) {
                        AppCompatDelegate.setApplicationLocales(
                            LocaleListCompat.forLanguageTags(language.languageTag),
                        )
                    }
                }
            }
        }
    }

    private fun requestNotificationPermissionOnFirstLaunch() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        val granted = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.POST_NOTIFICATIONS,
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) return

        val prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (prefs.getBoolean(KEY_NOTIFICATION_PROMPTED, false)) return

        prefs.edit().putBoolean(KEY_NOTIFICATION_PROMPTED, true).apply()
        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return

        val sharedImageUri = extractSharedImageUri(intent)
        if (sharedImageUri != null) {
            sharedIncomingImageUriState.value = sharedImageUri
            val captionText = intent.getStringExtra(Intent.EXTRA_TEXT)?.trim()
            if (!captionText.isNullOrEmpty()) {
                sharedIncomingTextState.value = captionText
            }
            return
        }

        val sharedText = extractSharedPlainText(intent)
        if (!sharedText.isNullOrBlank()) {
            sharedIncomingTextState.value = sharedText
            return
        }

        val targetRoute = intent.getStringExtra(UoNotificationDispatcher.EXTRA_NAV_ROUTE)
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
        if (targetRoute != null) {
            pendingNavRouteState.value = targetRoute
        }
    }

    private fun extractSharedImageUri(intent: Intent): Uri? {
        if (intent.action != Intent.ACTION_SEND) return null
        val mimeType = intent.type ?: return null
        if (!mimeType.startsWith("image/", ignoreCase = true)) return null

        return IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
            ?: intent.clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.uri
    }

    private fun extractSharedPlainText(intent: Intent): String? {
        if (intent.action != Intent.ACTION_SEND) return null
        val mimeType = intent.type ?: return null
        if (!mimeType.startsWith("text/", ignoreCase = true)) return null

        val extraText = intent.getStringExtra(Intent.EXTRA_TEXT)?.trim().orEmpty()
        val extraSubject = intent.getStringExtra(Intent.EXTRA_SUBJECT)?.trim().orEmpty()
        return when {
            extraText.isNotEmpty() && extraSubject.isNotEmpty() && !extraText.contains(extraSubject) -> {
                "$extraSubject\n$extraText"
            }
            extraText.isNotEmpty() -> extraText
            extraSubject.isNotEmpty() -> extraSubject
            else -> null
        }
    }

    fun openExternalUrl(url: String) {
        val trimmed = url.trim()
        if (trimmed.isEmpty()) return

        val normalizedUrl = if (
            trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true)
        ) {
            trimmed
        } else {
            "https://$trimmed"
        }

        val uri = runCatching { Uri.parse(normalizedUrl) }.getOrNull() ?: return

        val colorParams = CustomTabColorSchemeParams.Builder()
            .setToolbarColor(UO_PURPLE_TOOLBAR_COLOR)
            .build()

        val customTabsIntent = CustomTabsIntent.Builder()
            .setDefaultColorSchemeParams(colorParams)
            .setShowTitle(true)
            .setShareState(CustomTabsIntent.SHARE_STATE_ON)
            .build()

        try {
            customTabsIntent.launchUrl(this, uri)
        } catch (_: ActivityNotFoundException) {
            openWithFallbackBrowser(uri)
        } catch (_: SecurityException) {
            openWithFallbackBrowser(uri)
        } catch (_: Exception) {
            openWithFallbackBrowser(uri)
        }
    }

    private fun openWithFallbackBrowser(uri: Uri) {
        val fallbackIntent = Intent(Intent.ACTION_VIEW, uri).apply {
            addCategory(Intent.CATEGORY_BROWSABLE)
        }
        try {
            startActivity(fallbackIntent)
        } catch (_: Exception) {
            Toast.makeText(this, getString(R.string.error_no_browser), Toast.LENGTH_SHORT).show()
        }
    }

    companion object {
        private const val UO_PURPLE_TOOLBAR_COLOR = 0xFF662D91.toInt()
        private const val PREFS_NAME = "uo_main_activity_prefs"
        private const val KEY_NOTIFICATION_PROMPTED = "notification_permission_prompted"
    }
}
