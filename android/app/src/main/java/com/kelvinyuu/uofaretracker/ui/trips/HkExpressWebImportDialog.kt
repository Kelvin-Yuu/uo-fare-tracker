package com.kelvinyuu.uofaretracker.ui.trips

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.kelvinyuu.uofaretracker.R
import com.kelvinyuu.uofaretracker.ui.common.currentAppLocale
import com.kelvinyuu.uofaretracker.ui.theme.UoDealTeal
import com.kelvinyuu.uofaretracker.ui.theme.UoPurple
import java.util.Locale
import org.json.JSONObject
import org.json.JSONTokener

private enum class WebImportTab(val index: Int) {
    BOOKING_LOOKUP(0),
    MEMBER_SIGNIN(1),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HkExpressWebImportDialog(
    onDismiss: () -> Unit,
    onExtractedText: (String) -> Unit,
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
    var prefillExpanded by remember { mutableStateOf(true) }
    var pnrInput by remember { mutableStateOf("") }
    var lastNameInput by remember { mutableStateOf("") }
    var firstNameInput by remember { mutableStateOf("") }

    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var loadProgress by remember { mutableIntStateOf(0) }
    var isLoading by remember { mutableStateOf(true) }
    var isExtracting by remember { mutableStateOf(false) }

    val targetUrl = when (selectedTab) {
        WebImportTab.BOOKING_LOOKUP -> bookingLookupUrl
        WebImportTab.MEMBER_SIGNIN -> memberSignInUrl
    }

    LaunchedEffect(targetUrl, webViewRef) {
        val wv = webViewRef ?: return@LaunchedEffect
        if (wv.url != targetUrl) {
            wv.loadUrl(targetUrl)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            webViewRef?.stopLoading()
            webViewRef?.destroy()
            webViewRef = null
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnClickOutside = false,
        ),
    ) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            topBar = {
                TopAppBar(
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
                            .navigationBarsPadding()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                    ) {
                        Button(
                            onClick = {
                                val wv = webViewRef ?: return@Button
                                isExtracting = true
                                wv.evaluateJavascript(
                                    "document.body ? document.body.innerText : ''",
                                ) { raw ->
                                    isExtracting = false
                                    val text = decodeJsStringResult(raw).trim()
                                    if (text.isNotBlank()) {
                                        onExtractedText(text)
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
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(46.dp),
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.trips_web_extract_btn),
                                fontWeight = FontWeight.Bold,
                            )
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
                        onClick = { selectedTab = WebImportTab.BOOKING_LOOKUP },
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
                        onClick = { selectedTab = WebImportTab.MEMBER_SIGNIN },
                        text = {
                            Text(
                                text = stringResource(R.string.trips_web_tab_member_signin),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                    )
                }

                if (selectedTab == WebImportTab.BOOKING_LOOKUP) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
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
                                    style = MaterialTheme.typography.labelLarge,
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
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        shape = RoundedCornerShape(10.dp),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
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
                        initialUrl = targetUrl,
                        onWebViewReady = { webViewRef = it },
                        onProgressChanged = { progress -> loadProgress = progress },
                        onLoadingChanged = { loading -> isLoading = loading },
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun HkExpressWebView(
    initialUrl: String,
    onWebViewReady: (WebView) -> Unit,
    onProgressChanged: (Int) -> Unit,
    onLoadingChanged: (Boolean) -> Unit,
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
                settings.loadWithOverviewMode = true
                settings.useWideViewPort = true
                settings.builtInZoomControls = true
                settings.displayZoomControls = false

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
                    }
                }
                webChromeClient = object : WebChromeClient() {
                    override fun onProgressChanged(view: WebView?, newProgress: Int) {
                        onProgressChanged(newProgress)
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

/**
 * Generates safe JS that fills matching PNR/lastName/firstName inputs and fires
 * React/Angular-compatible input/change events without submitting or touching CAPTCHAs.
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
                var setter = Object.getOwnPropertyDescriptor(window.HTMLInputElement.prototype, 'value').set;
                if (setter) setter.call(el, val); else el.value = val;
                el.dispatchEvent(new Event('input', { bubbles: true }));
                el.dispatchEvent(new Event('change', { bubbles: true }));
                return true;
            };
            var inputs = Array.prototype.slice.call(document.querySelectorAll('input'));
            var match = function(el, keywords) {
                var hay = ((el.name || '') + ' ' + (el.id || '') + ' ' + (el.placeholder || '') + ' ' + (el.getAttribute('aria-label') || '')).toLowerCase();
                return keywords.some(function(k) { return hay.indexOf(k) !== -1; });
            };
            var pnrVal = $pnrJson;
            var lastVal = $lastJson;
            var firstVal = $firstJson;
            inputs.forEach(function(el) {
                if (el.type === 'hidden' || el.disabled) return;
                if (pnrVal && match(el, ['pnr', 'booking', 'reference', 'recordlocator', 'confirmation'])) {
                    setVal(el, pnrVal);
                } else if (lastVal && match(el, ['lastname', 'last_name', 'surname', 'family'])) {
                    setVal(el, lastVal);
                } else if (firstVal && match(el, ['firstname', 'first_name', 'given'])) {
                    setVal(el, firstVal);
                }
            });
        })();
    """.trimIndent()
}
