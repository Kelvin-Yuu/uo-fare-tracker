package com.kelvinyuu.uofaretracker.ui.trips

import android.annotation.SuppressLint
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import android.os.Message
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.AirplaneTicket
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedIconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.kelvinyuu.uofaretracker.R
import com.kelvinyuu.uofaretracker.ui.common.currentAppLocale
import com.kelvinyuu.uofaretracker.ui.theme.UoDealTeal
import com.kelvinyuu.uofaretracker.ui.theme.UoPurple
import java.util.Locale
import kotlinx.coroutines.delay
import org.json.JSONObject
import org.json.JSONTokener

private enum class WebImportTab(val index: Int) {
    BOOKING_LOOKUP(0),
    MEMBER_SIGNIN(1),
}

private val UO_FLIGHT_DETECT_REGEX = Regex("""\bUO\s*\d{2,4}\b""", RegexOption.IGNORE_CASE)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HkExpressWebImportDialog(
    aiConfigured: Boolean = false,
    onDismiss: () -> Unit,
    onExtractedText: (text: String, autoRunAi: Boolean) -> Unit,
) {
    val context = LocalContext.current
    val locale = currentAppLocale()
    val localeSlug = remember(locale) {
        if (locale.language.equals("zh", ignoreCase = true)) {
            val isTraditional = locale.script.equals("Hant", ignoreCase = true) ||
                locale.country.uppercase(Locale.US) in setOf("HK", "TW", "MO")
            if (isTraditional) "zh-HK" else "zh-CN"
        } else {
            "en-US"
        }
    }

    val bookingLookupUrl = remember(localeSlug) {
        "https://mybooking.hkexpress.com/$localeSlug/manage-my-booking/my-trips"
    }
    val memberSignInUrl = remember(localeSlug) {
        "https://mybooking.hkexpress.com/$localeSlug/member/signin"
    }

    var selectedTab by remember { mutableStateOf(WebImportTab.BOOKING_LOOKUP) }
    var prefillExpanded by remember { mutableStateOf(false) }
    var pnrInput by remember { mutableStateOf("") }
    var lastNameInput by remember { mutableStateOf("") }
    var firstNameInput by remember { mutableStateOf("") }

    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var loadProgress by remember { mutableIntStateOf(0) }
    var isLoading by remember { mutableStateOf(true) }
    var canGoBack by remember { mutableStateOf(false) }
    var detectedFlightOnPage by remember { mutableStateOf(false) }
    var isExtracting by remember { mutableStateOf(false) }
    var pendingNoFlightText by remember { mutableStateOf<String?>(null) }
    var pendingAutoAi by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        onDispose {
            webViewRef?.stopLoading()
            webViewRef?.destroy()
            webViewRef = null
        }
    }

    LaunchedEffect(webViewRef) {
        while (true) {
            delay(2500L)
            val wv = webViewRef
            if (wv != null && !isLoading && !isExtracting) {
                wv.evaluateJavascript(
                    "(function(){ var t = (document.body && document.body.innerText) || ''; return /\\bUO\\s*\\d{2,4}\\b/i.test(t) ? '1' : '0'; })();",
                ) { raw ->
                    detectedFlightOnPage = decodeJsStringResult(raw) == "1"
                    canGoBack = wv.canGoBack()
                }
            }
        }
    }

    BackHandler(enabled = true) {
        val wv = webViewRef
        if (wv != null && wv.canGoBack()) {
            wv.goBack()
        } else {
            onDismiss()
        }
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.surface,
    ) {
        Scaffold(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding(),
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            topBar = {
                TopAppBar(
                    windowInsets = WindowInsets(0, 0, 0, 0),
                    navigationIcon = {
                        IconButton(onClick = onDismiss) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = stringResource(R.string.action_close),
                            )
                        }
                    },
                    title = {
                        Text(
                            text = stringResource(R.string.trips_web_import_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    actions = {
                        TextButton(
                            onClick = {
                                val cm = CookieManager.getInstance()
                                cm.removeAllCookies {
                                    cm.flush()
                                    detectedFlightOnPage = false
                                    webViewRef?.reload()
                                }
                                Toast.makeText(
                                    context,
                                    context.getString(R.string.trips_web_cookies_cleared),
                                    Toast.LENGTH_SHORT,
                                ).show()
                            },
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteSweep,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = stringResource(R.string.trips_web_clear_cookies),
                                style = MaterialTheme.typography.labelMedium,
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                    ),
                )
            },
            bottomBar = {
                Surface(
                    tonalElevation = 4.dp,
                    shadowElevation = 4.dp,
                    color = MaterialTheme.colorScheme.surface,
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (detectedFlightOnPage) {
                            Surface(
                                color = UoDealTeal.copy(alpha = 0.14f),
                                border = BorderStroke(1.dp, UoDealTeal.copy(alpha = 0.4f)),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.CheckCircle,
                                        contentDescription = null,
                                        tint = UoDealTeal,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Text(
                                        text = stringResource(R.string.trips_web_flight_detected_hint),
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = UoDealTeal,
                                    )
                                }
                            }
                        } else {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Info,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(15.dp),
                                )
                                Text(
                                    text = stringResource(R.string.trips_web_steps_hint),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            OutlinedIconButton(
                                onClick = {
                                    val wv = webViewRef ?: return@OutlinedIconButton
                                    wv.evaluateJavascript(BUILD_EXTRACT_TEXT_JS) { raw ->
                                        val text = decodeJsStringResult(raw).trim()
                                        if (text.isNotBlank()) {
                                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                            cm.setPrimaryClip(ClipData.newPlainText("HK Express Booking", text))
                                            Toast.makeText(
                                                context,
                                                context.getString(R.string.trips_web_copied_text),
                                                Toast.LENGTH_SHORT,
                                            ).show()
                                        } else {
                                            Toast.makeText(
                                                context,
                                                context.getString(R.string.trips_web_extract_empty),
                                                Toast.LENGTH_SHORT,
                                            ).show()
                                        }
                                    }
                                },
                                enabled = !isExtracting,
                                modifier = Modifier.size(48.dp),
                                shape = RoundedCornerShape(12.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ContentCopy,
                                    contentDescription = stringResource(R.string.trips_web_copy_text_cd),
                                    modifier = Modifier.size(18.dp),
                                )
                            }

                            if (aiConfigured) {
                                FilledTonalButton(
                                    onClick = {
                                        val wv = webViewRef ?: return@FilledTonalButton
                                        isExtracting = true
                                        wv.evaluateJavascript(BUILD_EXTRACT_TEXT_JS) { raw ->
                                            isExtracting = false
                                            val text = decodeJsStringResult(raw).trim()
                                            if (text.isBlank()) {
                                                Toast.makeText(
                                                    context,
                                                    context.getString(R.string.trips_web_extract_empty),
                                                    Toast.LENGTH_SHORT,
                                                ).show()
                                            } else if (UO_FLIGHT_DETECT_REGEX.containsMatchIn(text)) {
                                                onExtractedText(text, true)
                                            } else {
                                                pendingAutoAi = true
                                                pendingNoFlightText = text
                                            }
                                        }
                                    },
                                    enabled = !isExtracting,
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                    modifier = Modifier.heightIn(min = 48.dp),
                                    shape = RoundedCornerShape(12.dp),
                                ) {
                                    Text(
                                        text = stringResource(R.string.trips_web_ai_extract_short),
                                        maxLines = 1,
                                        softWrap = false,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                            }

                            Button(
                                onClick = {
                                    val wv = webViewRef ?: return@Button
                                    isExtracting = true
                                    wv.evaluateJavascript(BUILD_EXTRACT_TEXT_JS) { raw ->
                                        isExtracting = false
                                        val text = decodeJsStringResult(raw).trim()
                                        if (text.isBlank()) {
                                            Toast.makeText(
                                                context,
                                                context.getString(R.string.trips_web_extract_empty),
                                                Toast.LENGTH_SHORT,
                                            ).show()
                                        } else if (UO_FLIGHT_DETECT_REGEX.containsMatchIn(text)) {
                                            onExtractedText(text, false)
                                        } else {
                                            pendingAutoAi = false
                                            pendingNoFlightText = text
                                        }
                                    }
                                },
                                enabled = !isExtracting,
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp),
                                shape = RoundedCornerShape(12.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AutoAwesome,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = stringResource(R.string.trips_web_extract_btn),
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            },
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                PrimaryTabRow(selectedTabIndex = selectedTab.index) {
                    Tab(
                        selected = selectedTab == WebImportTab.BOOKING_LOOKUP,
                        onClick = {
                            selectedTab = WebImportTab.BOOKING_LOOKUP
                            detectedFlightOnPage = false
                            webViewRef?.loadUrl(bookingLookupUrl)
                        },
                        text = {
                            Text(
                                text = stringResource(R.string.trips_web_tab_booking_lookup),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                    )
                    Tab(
                        selected = selectedTab == WebImportTab.MEMBER_SIGNIN,
                        onClick = {
                            selectedTab = WebImportTab.MEMBER_SIGNIN
                            detectedFlightOnPage = false
                            webViewRef?.loadUrl(memberSignInUrl)
                        },
                        text = {
                            Text(
                                text = stringResource(R.string.trips_web_tab_member_signin),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                    )
                }

                // Compact navigation toolbar: Back, Reload, and direct "Go to My Trips" shortcut
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        IconButton(
                            onClick = { webViewRef?.goBack() },
                            enabled = canGoBack,
                            modifier = Modifier.size(36.dp),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = stringResource(R.string.trips_web_back_cd),
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        IconButton(
                            onClick = { webViewRef?.reload() },
                            modifier = Modifier.size(36.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = stringResource(R.string.trips_web_reload_cd),
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        Spacer(modifier = Modifier.weight(1f))
                        FilledTonalButton(
                            onClick = {
                                detectedFlightOnPage = false
                                webViewRef?.loadUrl(bookingLookupUrl)
                            },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.height(34.dp),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.AirplaneTicket,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.trips_web_go_my_trips),
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                            )
                        }
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

                if (selectedTab == WebImportTab.BOOKING_LOOKUP) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { prefillExpanded = !prefillExpanded },
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = stringResource(R.string.trips_web_prefill_header),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = UoPurple,
                                )
                                Icon(
                                    imageVector = if (prefillExpanded) {
                                        Icons.Rounded.ExpandLess
                                    } else {
                                        Icons.Rounded.ExpandMore
                                    },
                                    contentDescription = null,
                                    tint = UoPurple,
                                    modifier = Modifier.size(18.dp),
                                )
                            }

                            AnimatedVisibility(visible = prefillExpanded) {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        OutlinedTextField(
                                            value = pnrInput,
                                            onValueChange = { input ->
                                                pnrInput = input.uppercase(Locale.US)
                                                    .filter { it in 'A'..'Z' || it in '0'..'9' }
                                                    .take(8)
                                            },
                                            label = { Text(stringResource(R.string.trips_web_pnr_label)) },
                                            singleLine = true,
                                            keyboardOptions = KeyboardOptions(
                                                capitalization = KeyboardCapitalization.Characters,
                                            ),
                                            modifier = Modifier.weight(0.9f),
                                        )
                                        OutlinedTextField(
                                            value = lastNameInput,
                                            onValueChange = { lastNameInput = it },
                                            label = { Text(stringResource(R.string.trips_web_lastname_label)) },
                                            singleLine = true,
                                            modifier = Modifier.weight(1f),
                                        )
                                        OutlinedTextField(
                                            value = firstNameInput,
                                            onValueChange = { firstNameInput = it },
                                            label = { Text(stringResource(R.string.trips_web_firstname_label)) },
                                            singleLine = true,
                                            modifier = Modifier.weight(1f),
                                        )
                                    }
                                    FilledTonalButton(
                                        onClick = {
                                            val js = buildPrefillJavascript(
                                                pnr = pnrInput.trim(),
                                                lastName = lastNameInput.trim(),
                                                firstName = firstNameInput.trim(),
                                            )
                                            webViewRef?.evaluateJavascript(js, null)
                                        },
                                        enabled = pnrInput.isNotBlank() ||
                                            lastNameInput.isNotBlank() ||
                                            firstNameInput.isNotBlank(),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.EditNote,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp),
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = stringResource(R.string.trips_web_prefill_btn),
                                            style = MaterialTheme.typography.labelMedium,
                                        )
                                    }
                                }
                            }
                        }
                    }
                } else {
                    Surface(
                        color = UoDealTeal.copy(alpha = 0.12f),
                        border = BorderStroke(1.dp, UoDealTeal.copy(alpha = 0.35f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        shape = RoundedCornerShape(10.dp),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Lock,
                                contentDescription = null,
                                tint = UoDealTeal,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = stringResource(R.string.trips_web_privacy_banner),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }

                if (isLoading && loadProgress in 1..99) {
                    LinearProgressIndicator(
                        progress = { loadProgress / 100f },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    HkExpressWebView(
                        initialUrl = bookingLookupUrl,
                        onWebViewReady = { webViewRef = it },
                        onProgressChanged = { progress -> loadProgress = progress },
                        onLoadingChanged = { loading -> isLoading = loading },
                        onNavigationUpdated = { back, hasFlight ->
                            canGoBack = back
                            detectedFlightOnPage = hasFlight
                        },
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
    }

    pendingNoFlightText?.let { fallbackText ->
        AlertDialog(
            onDismissRequest = { pendingNoFlightText = null },
            title = { Text(stringResource(R.string.trips_web_no_flight_dialog_title)) },
            text = { Text(stringResource(R.string.trips_web_no_flight_dialog_msg)) },
            confirmButton = {
                Button(
                    onClick = {
                        pendingNoFlightText = null
                        detectedFlightOnPage = false
                        webViewRef?.loadUrl(bookingLookupUrl)
                    },
                ) {
                    Text(stringResource(R.string.trips_web_go_my_trips))
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(
                        onClick = {
                            pendingNoFlightText = null
                            onExtractedText(fallbackText, pendingAutoAi)
                        },
                    ) {
                        Text(stringResource(R.string.trips_web_import_anyway))
                    }
                    TextButton(onClick = { pendingNoFlightText = null }) {
                        Text(stringResource(R.string.trips_web_continue_browsing))
                    }
                }
            },
        )
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun HkExpressWebView(
    initialUrl: String,
    onWebViewReady: (WebView) -> Unit,
    onProgressChanged: (Int) -> Unit,
    onLoadingChanged: (Boolean) -> Unit,
    onNavigationUpdated: (canGoBack: Boolean, hasFlight: Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    AndroidView(
        modifier = modifier,
        factory = { context ->
            WebView(context).apply {
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT,
                )
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.databaseEnabled = true
                settings.javaScriptCanOpenWindowsAutomatically = true
                settings.setSupportMultipleWindows(true)
                settings.loadWithOverviewMode = true
                settings.useWideViewPort = true
                settings.builtInZoomControls = true
                settings.displayZoomControls = false
                settings.userAgentString = settings.userAgentString.replace("; wv", "")

                CookieManager.getInstance().setAcceptCookie(true)
                CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)

                webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(
                        view: WebView?,
                        request: WebResourceRequest?,
                    ): Boolean {
                        val scheme = request?.url?.scheme?.lowercase(Locale.US)
                        return scheme != "http" && scheme != "https"
                    }

                    override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                        onLoadingChanged(true)
                    }

                    override fun onPageFinished(view: WebView?, url: String?) {
                        onLoadingChanged(false)
                        val wv = view ?: return
                        wv.evaluateJavascript(BUILD_EXTRACT_TEXT_JS) { raw ->
                            val text = decodeJsStringResult(raw)
                            onNavigationUpdated(
                                wv.canGoBack(),
                                UO_FLIGHT_DETECT_REGEX.containsMatchIn(text),
                            )
                        }
                    }
                }
                webChromeClient = object : WebChromeClient() {
                    override fun onProgressChanged(view: WebView?, newProgress: Int) {
                        onProgressChanged(newProgress)
                    }

                    override fun onCreateWindow(
                        view: WebView?,
                        isDialog: Boolean,
                        isUserGesture: Boolean,
                        resultMsg: Message?,
                    ): Boolean {
                        val parent = view ?: return false
                        val transport = resultMsg?.obj as? WebView.WebViewTransport ?: return false
                        val tempWebView = WebView(parent.context)
                        tempWebView.webViewClient = object : WebViewClient() {
                            override fun shouldOverrideUrlLoading(
                                v: WebView?,
                                request: WebResourceRequest?,
                            ): Boolean {
                                val target = request?.url?.toString()
                                if (!target.isNullOrBlank()) {
                                    parent.loadUrl(target)
                                }
                                tempWebView.destroy()
                                return true
                            }
                        }
                        transport.webView = tempWebView
                        resultMsg.sendToTarget()
                        return true
                    }
                }

                loadUrl(initialUrl)
                onWebViewReady(this)
            }
        },
    )
}

private fun decodeJsStringResult(raw: String?): String {
    if (raw.isNullOrBlank() || raw == "null") return ""
    return runCatching {
        val parsed = JSONTokener(raw).nextValue()
        if (parsed is String) parsed else raw
    }.getOrDefault(raw)
}

private val BUILD_EXTRACT_TEXT_JS: String = """
    (function() {
        var NOISE_SEL = 'header, footer, nav, aside, script, style, noscript, svg, [role="navigation"], [role="banner"], [role="contentinfo"], [aria-hidden="true"], .cookie-banner, .cookie-consent, .footer, .header';
        var BLOCK_TAGS = {
            ADDRESS:1, ARTICLE:1, ASIDE:1, BLOCKQUOTE:1, BR:1, DD:1, DIV:1, DL:1, DT:1,
            FIELDSET:1, FIGCAPTION:1, FIGURE:1, FOOTER:1, FORM:1, H1:1, H2:1, H3:1, H4:1,
            H5:1, H6:1, HEADER:1, HR:1, LI:1, MAIN:1, NAV:1, OL:1, P:1, PRE:1, SECTION:1,
            TABLE:1, TD:1, TH:1, TR:1, UL:1, BUTTON:1, A:1
        };
        var walkText = function(root) {
            if (!root) return '';
            var lines = [];
            var cur = [];
            var flush = function() {
                if (cur.length > 0) {
                    var line = cur.join(' ').replace(/\s+/g, ' ').trim();
                    if (line) lines.push(line);
                    cur = [];
                }
            };
            var visit = function(node) {
                if (!node) return;
                if (node.nodeType === 3) {
                    var v = (node.nodeValue || '').replace(/\s+/g, ' ').trim();
                    if (v) cur.push(v);
                    return;
                }
                if (node.nodeType !== 1) return;
                if (node.matches && node.matches(NOISE_SEL)) return;
                try {
                    var st = window.getComputedStyle(node);
                    if (st && (st.display === 'none' || st.visibility === 'hidden')) return;
                    var isBlock = !!BLOCK_TAGS[node.tagName] ||
                        st.display === 'block' || st.display === 'flex' || st.display === 'grid' ||
                        st.display === 'list-item' || st.display === 'table-row' || st.display === 'table-cell';
                } catch (e) {
                    var isBlock = !!BLOCK_TAGS[node.tagName];
                }
                if (isBlock) flush();
                var children = node.childNodes;
                for (var i = 0; i < children.length; i++) {
                    visit(children[i]);
                }
                if (isBlock) flush();
            };
            visit(root);
            flush();
            return lines.join('\n');
        };
        var chunks = [];
        var mainEl = document.querySelector('main, [role="main"], #main-content');
        var mainText = walkText(mainEl);
        if (mainText && mainText.length >= 30) {
            chunks.push(mainText);
        } else {
            var bodyText = walkText(document.body);
            if (bodyText && bodyText.length >= 20) {
                chunks.push(bodyText);
            } else if (document.body && document.body.innerText) {
                chunks.push(document.body.innerText);
            }
        }
        try {
            var frames = document.querySelectorAll('iframe');
            for (var j = 0; j < frames.length; j++) {
                try {
                    var doc = frames[j].contentDocument;
                    if (doc && doc.body) {
                        var fText = walkText(doc.body);
                        if (fText) chunks.push(fText);
                    }
                } catch (e) {}
            }
        } catch (e) {}
        return chunks.join('\n').trim();
    })();
""".trimIndent()

/**
 * Generates safe JS that fills matching PNR/lastName/firstName inputs and fires
 * React/Angular-compatible focus/input/change/keyup/blur events without submitting or touching CAPTCHAs.
 */
private fun buildPrefillJavascript(
    pnr: String,
    lastName: String,
    firstName: String,
): String {
    val pnrJson = JSONObject.quote(pnr)
    val lastJson = JSONObject.quote(lastName)
    val firstJson = JSONObject.quote(firstName)
    return """
        (function() {
            var setVal = function(el, val) {
                if (!el || !val) return false;
                try { el.focus(); } catch (e) {}
                try { el.dispatchEvent(new FocusEvent('focus', { bubbles: true })); } catch (e) {}
                var setter = Object.getOwnPropertyDescriptor(window.HTMLInputElement.prototype, 'value').set;
                if (setter) setter.call(el, val); else el.value = val;
                try {
                    el.dispatchEvent(new InputEvent('input', { bubbles: true, cancelable: true, data: val, inputType: 'insertText' }));
                } catch (e) {
                    el.dispatchEvent(new Event('input', { bubbles: true }));
                }
                el.dispatchEvent(new Event('change', { bubbles: true }));
                try {
                    el.dispatchEvent(new KeyboardEvent('keyup', { bubbles: true, key: val.slice(-1) || 'a' }));
                } catch (e) {}
                try { el.dispatchEvent(new FocusEvent('blur', { bubbles: true })); } catch (e) {}
                try { el.blur(); } catch (e) {}
                return true;
            };
            var inputs = Array.prototype.slice.call(document.querySelectorAll('input'));
            var getHint = function(el) {
                var labelText = '';
                try {
                    if (el.labels && el.labels.length > 0) {
                        labelText = el.labels[0].innerText || '';
                    }
                } catch (e) {}
                return ((el.name || '') + ' ' + (el.id || '') + ' ' + (el.placeholder || '') + ' ' + (el.getAttribute('aria-label') || '') + ' ' + labelText).trim();
            };
            var matchKeywords = function(hay, keywords) {
                var lower = hay.toLowerCase();
                return keywords.some(function(k) { return lower.indexOf(k) !== -1; });
            };
            var pnrVal = $pnrJson;
            var lastVal = $lastJson;
            var firstVal = $firstJson;
            inputs.forEach(function(el) {
                if (el.type === 'hidden' || el.disabled) return;
                var hint = getHint(el);
                if (pnrVal && matchKeywords(hint, ['pnr', 'booking', 'reference', 'recordlocator', 'confirmation', '订单编号', '訂位編號', '订座编号', '预订编号'])) {
                    setVal(el, pnrVal);
                } else if (lastVal && (matchKeywords(hint, ['lastname', 'last_name', 'surname', 'family', '姓氏']) || /(?:^|\s)姓(?:\s|$)/.test(hint))) {
                    setVal(el, lastVal);
                } else if (firstVal && (matchKeywords(hint, ['firstname', 'first_name', 'given', '名字']) || /(?:^|\s)名(?:\s|$)/.test(hint))) {
                    setVal(el, firstVal);
                }
            });
        })();
    """.trimIndent()
}
