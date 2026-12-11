package com.multiclone.app.ui.screens.webcontainer

import android.annotation.SuppressLint
import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.multiclone.app.domain.model.WebProfile
import com.multiclone.app.engine.web.WebProfileManager
import com.multiclone.app.engine.web.WebShortcutManager
import com.multiclone.app.ui.theme.MultiCloneTheme

/**
 * 각 웹 프로필을 독립된 최근 앱 창(Task)과 격리된 WebView Profile로 실행합니다.
 */
class WebProfileActivity : ComponentActivity() {

    private val profileManager = WebProfileManager()
    private lateinit var shortcutManager: WebShortcutManager

    private var filePathCallback: ValueCallback<Array<Uri>>? = null

    private val fileChooserLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val callback = filePathCallback
        filePathCallback = null
        if (callback == null) return@registerForActivityResult

        val uris = WebChromeClient.FileChooserParams.parseResult(result.resultCode, result.data)
        callback.onReceiveValue(uris)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        shortcutManager = WebShortcutManager(this)

        val profileKey = intent.getStringExtra(EXTRA_PROFILE_KEY)
        val displayName = intent.getStringExtra(EXTRA_DISPLAY_NAME) ?: "웹 프로필"
        val startUrl = intent.getStringExtra(EXTRA_START_URL) ?: "https://www.google.com/"
        val desktopModeInitial = intent.getBooleanExtra(EXTRA_DESKTOP_MODE, false)
        val accentColorHex = intent.getLongExtra(EXTRA_ACCENT_COLOR, 0xFF1A56DB)

        if (profileKey.isNullOrBlank()) {
            Toast.makeText(this, "유효하지 않은 웹 프로필 요청입니다.", Toast.LENGTH_SHORT).show()
            finish()
            return
        }

        val currentProfile = WebProfile(
            profileKey = profileKey,
            displayName = displayName,
            url = startUrl,
            useDesktopMode = desktopModeInitial,
            accentColorHex = accentColorHex
        )

        applyTaskDescription(displayName, accentColorHex.toInt())

        setContent {
            MultiCloneTheme {
                WebContainerScreen(
                    profile = currentProfile,
                    isMultiProfileSupported = profileManager.isMultiProfileSupported(),
                    onPinShortcut = {
                        val requested = shortcutManager.requestPinShortcut(currentProfile)
                        val msg = if (requested) {
                            "홈 화면 바로가기 추가를 요청했습니다."
                        } else {
                            "현재 런처에서 홈 화면 바로가기 고정을 지원하지 않습니다."
                        }
                        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
                    },
                    onClose = { finish() }
                )
            }
        }
    }

    private fun applyTaskDescription(label: String, primaryColor: Int) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            setTaskDescription(
                ActivityManager.TaskDescription.Builder()
                    .setLabel(label)
                    .setPrimaryColor(primaryColor)
                    .build()
            )
        } else {
            @Suppress("DEPRECATION")
            setTaskDescription(ActivityManager.TaskDescription(label, null, primaryColor))
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    @Composable
    private fun WebContainerScreen(
        profile: WebProfile,
        isMultiProfileSupported: Boolean,
        onPinShortcut: () -> Unit,
        onClose: () -> Unit
    ) {
        var webViewRef by remember { mutableStateOf<WebView?>(null) }
        var currentUrl by remember { mutableStateOf(profile.url) }
        var pageTitle by remember { mutableStateOf(profile.displayName) }
        var loadProgress by remember { mutableFloatStateOf(0f) }
        var isLoading by remember { mutableStateOf(true) }
        var canGoBack by remember { mutableStateOf(false) }
        var canGoForward by remember { mutableStateOf(false) }
        var desktopMode by remember { mutableStateOf(profile.useDesktopMode) }

        BackHandler(enabled = canGoBack) {
            webViewRef?.goBack()
        }

        Column(modifier = Modifier.fillMaxSize()) {
            Surface(
                color = Color(profile.accentColorHex),
                contentColor = Color.White,
                shadowElevation = 2.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .padding(horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = { webViewRef?.goBack() },
                            enabled = canGoBack
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "뒤로",
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        IconButton(
                            onClick = { webViewRef?.goForward() },
                            enabled = canGoForward
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                contentDescription = "앞으로",
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = 4.dp)
                        ) {
                            Text(
                                text = profile.displayName,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = currentUrl.removePrefix("https://").removePrefix("http://"),
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.85f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        IconButton(
                            onClick = {
                                desktopMode = !desktopMode
                                webViewRef?.let { wv ->
                                    applyUserAgent(wv, desktopMode)
                                    wv.reload()
                                }
                            }
                        ) {
                            Icon(
                                imageVector = if (desktopMode) Icons.Default.Computer else Icons.Default.PhoneAndroid,
                                contentDescription = if (desktopMode) "데스크톱 모드" else "모바일 모드",
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        IconButton(onClick = { webViewRef?.reload() }) {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = "새로고침",
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        IconButton(onClick = onPinShortcut) {
                            Icon(
                                imageVector = Icons.Default.PushPin,
                                contentDescription = "홈 화면 고정",
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        IconButton(onClick = onClose) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "닫기",
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    if (!isMultiProfileSupported) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Color(0xFFB45309))
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "기기의 Android System WebView가 MULTI_PROFILE을 지원하지 않아 세션이 공유될 수 있습니다. WebView 업데이트가 필요합니다.",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White
                            )
                        }
                    }

                    if (isLoading && loadProgress < 1f) {
                        LinearProgressIndicator(
                            progress = { loadProgress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(3.dp),
                            color = Color.White,
                            trackColor = Color.White.copy(alpha = 0.25f)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.width(0.dp))

            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    WebView(ctx).apply {
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )

                        // 반드시 loadUrl() 호출 전에 독립 WebView Profile 연결
                        val attachedProfile = profileManager.attachProfile(this, profile.profileKey)
                        if (attachedProfile == null) {
                            CookieManager.getInstance().setAcceptCookie(true)
                            CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                        }

                        settings.apply {
                            javaScriptEnabled = true
                            domStorageEnabled = true
                            allowFileAccess = false
                            setSupportMultipleWindows(false)
                            javaScriptCanOpenWindowsAutomatically = true
                            loadWithOverviewMode = true
                            useWideViewPort = true
                            builtInZoomControls = true
                            displayZoomControls = false
                            mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                        }
                        applyUserAgent(this, desktopMode)

                        webViewClient = object : WebViewClient() {
                            override fun shouldOverrideUrlLoading(
                                view: WebView?,
                                request: WebResourceRequest?
                            ): Boolean {
                                val targetUri = request?.url ?: return false
                                val scheme = targetUri.scheme?.lowercase() ?: return false
                                if (scheme == "http" || scheme == "https") {
                                    return false
                                }
                                // 외부 스킴(intent:// 등)은 차단해 타 앱으로 세션 이탈 방지
                                return true
                            }

                            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                                isLoading = true
                                if (!url.isNullOrBlank()) currentUrl = url
                                canGoBack = view?.canGoBack() == true
                                canGoForward = view?.canGoForward() == true
                            }

                            override fun onPageFinished(view: WebView?, url: String?) {
                                isLoading = false
                                if (!url.isNullOrBlank()) currentUrl = url
                                canGoBack = view?.canGoBack() == true
                                canGoForward = view?.canGoForward() == true
                            }
                        }

                        webChromeClient = object : WebChromeClient() {
                            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                loadProgress = newProgress / 100f
                            }

                            override fun onReceivedTitle(view: WebView?, title: String?) {
                                if (!title.isNullOrBlank()) pageTitle = title
                            }

                            override fun onShowFileChooser(
                                webView: WebView?,
                                callback: ValueCallback<Array<Uri>>?,
                                fileChooserParams: FileChooserParams?
                            ): Boolean {
                                filePathCallback?.onReceiveValue(null)
                                filePathCallback = callback
                                val chooserIntent = runCatching {
                                    fileChooserParams?.createIntent()
                                }.getOrNull() ?: Intent(Intent.ACTION_GET_CONTENT).apply {
                                    addCategory(Intent.CATEGORY_OPENABLE)
                                    type = "*/*"
                                }
                                return try {
                                    fileChooserLauncher.launch(chooserIntent)
                                    true
                                } catch (_: Exception) {
                                    filePathCallback = null
                                    false
                                }
                            }
                        }

                        webViewRef = this
                        loadUrl(profile.url)
                    }
                },
                onRelease = { view ->
                    view.stopLoading()
                    view.destroy()
                }
            )
        }
    }

    private fun applyUserAgent(webView: WebView, desktopMode: Boolean) {
        val defaultUa = WebSettings.getDefaultUserAgent(this)
        webView.settings.userAgentString = if (desktopMode) {
            DESKTOP_USER_AGENT
        } else {
            defaultUa.replace("; wv)", ")")
        }
    }

    companion object {
        const val ACTION_OPEN_WEB_PROFILE = "com.multiclone.app.ACTION_OPEN_WEB_PROFILE"
        const val EXTRA_PROFILE_KEY = "extra_profile_key"
        const val EXTRA_DISPLAY_NAME = "extra_display_name"
        const val EXTRA_START_URL = "extra_start_url"
        const val EXTRA_DESKTOP_MODE = "extra_desktop_mode"
        const val EXTRA_ACCENT_COLOR = "extra_accent_color"

        private const val DESKTOP_USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

        fun createLaunchIntent(context: Context, profile: WebProfile): Intent {
            return Intent(context, WebProfileActivity::class.java).apply {
                action = ACTION_OPEN_WEB_PROFILE
                data = Uri.parse("multiclone://web/${profile.profileKey}")
                putExtra(EXTRA_PROFILE_KEY, profile.profileKey)
                putExtra(EXTRA_DISPLAY_NAME, profile.displayName)
                putExtra(EXTRA_START_URL, profile.url)
                putExtra(EXTRA_DESKTOP_MODE, profile.useDesktopMode)
                putExtra(EXTRA_ACCENT_COLOR, profile.accentColorHex)
                addFlags(Intent.FLAG_ACTIVITY_NEW_DOCUMENT)
                addFlags(Intent.FLAG_ACTIVITY_MULTIPLE_TASK)
            }
        }
    }
}
