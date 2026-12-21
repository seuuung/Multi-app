package com.multiclone.app.ui.screens.webcontainer

import android.annotation.SuppressLint
import android.app.ActivityManager
import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.Message
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.webkit.GeolocationPermissions
import android.webkit.JsResult
import android.webkit.PermissionRequest
import android.webkit.RenderProcessGoneDetail
import android.webkit.URLUtil
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.Toast
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.saveable.rememberSaveable
import com.multiclone.app.engine.web.WebToolbarMode
import com.multiclone.app.engine.web.resolveWebViewportPadding
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.GppGood
import androidx.compose.material.icons.rounded.GppMaybe
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.lifecycleScope
import com.multiclone.app.MultiCloneApplication
import com.multiclone.app.domain.model.WebProfile
import com.multiclone.app.engine.network.NetworkPrivacyController
import com.multiclone.app.engine.security.BiometricAuthHelper
import com.multiclone.app.engine.security.PrivacyConfigStore
import com.multiclone.app.engine.web.ActiveWebProfileWindowRegistry
import com.multiclone.app.engine.web.PurgeableWebWindow
import com.multiclone.app.engine.web.WebChromeBarsVisibilityController
import com.multiclone.app.engine.web.WebChromeCompatHelper
import com.multiclone.app.engine.web.WebHistoryFallbackNavigator
import com.multiclone.app.engine.web.WebNavigationState
import com.multiclone.app.engine.web.WebNavigationStateStore
import com.multiclone.app.engine.web.WebProfileManager
import com.multiclone.app.engine.web.WebShortcutManager
import com.multiclone.app.engine.web.WebUrlResolver
import com.multiclone.app.engine.web.adblock.AdBlockFilterParser
import com.multiclone.app.engine.web.adblock.AdBlockManager
import com.multiclone.app.engine.web.adblock.AdBlockRuleMatcher
import com.multiclone.app.ui.components.AppleSheetHandle
import com.multiclone.app.ui.components.BiometricLockGateScreen
import com.multiclone.app.ui.components.FrostedGlassCanvas
import com.multiclone.app.ui.components.TossHairlineDivider
import com.multiclone.app.ui.components.TossPrimaryButton
import com.multiclone.app.ui.components.TossSecondaryButton
import com.multiclone.app.ui.components.frostedGlass
import com.multiclone.app.ui.theme.AppTheme
import com.multiclone.app.ui.theme.MultiCloneTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 각 웹 프로필을 Apple Safari 스타일의 깔끔한 독립 창과 격리된 WebView Profile로 실행합니다.
 */
class WebProfileActivity : FragmentActivity(), PurgeableWebWindow {

    private val profileManager = WebProfileManager()
    private lateinit var shortcutManager: WebShortcutManager
    private lateinit var navigationStateStore: WebNavigationStateStore
    private lateinit var adBlockManager: AdBlockManager
    private lateinit var networkPrivacyController: NetworkPrivacyController
    private lateinit var privacyConfigStore: PrivacyConfigStore

    private var activeProfileKey: String? = null
    var isHiddenProfileWindow: Boolean = false
        private set
    @Volatile
    private var isPurgedByDeletion: Boolean = false
    private var activeWebView: WebView? = null
    private var activeChildPopupWebView: WebView? = null

    override val windowProfileKey: String
        get() = activeProfileKey.orEmpty()

    override val isHiddenWindow: Boolean
        get() = isHiddenProfileWindow
    @Volatile
    private var currentPageUrlForAdBlock: String? = null
    @Volatile
    private var currentPageHostForAdBlock: String? = null
    @Volatile
    private var isCurrentPageAllowlistedForAdBlock: Boolean = false
    private var latestVisitedUrl: String? = null
    private var latestScrollX: Int = 0
    private var latestScrollY: Int = 0
    private var lastDirectUserNavAtMs: Long = 0L
    private var lastUserTouchAtMs: Long = 0L
    private var lastPageFinishedAtMs: Long = 0L
    private var isAwaitingInitialScrollRestore: Boolean = false
    private var isRestoringInitialSession: Boolean = false
    private var isNavigatingViaFallback: Boolean = false
    private var pendingClearHistoryAfterFallback: Boolean = false
    private var pendingNativeHistoryStep: Boolean = false
    private val historyFallbackNavigator = WebHistoryFallbackNavigator()
    private var pendingScrollSaveRunnable: Runnable? = null
    private var pendingSnapshotSaveRunnable: Runnable? = null
    private var lastCookieFlushElapsedMs: Long = 0L

    private var filePathCallback: ValueCallback<Array<Uri>>? = null

    private val fileChooserLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val callback = filePathCallback
        filePathCallback = null
        if (callback == null) return@registerForActivityResult

        val data = result.data
        val uris: Array<Uri>? = if (result.resultCode == RESULT_OK && data?.clipData != null) {
            val clipData = data.clipData!!
            Array(clipData.itemCount) { index -> clipData.getItemAt(index).uri }
        } else {
            WebChromeClient.FileChooserParams.parseResult(result.resultCode, data)
        }
        callback.onReceiveValue(uris)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(
                android.graphics.Color.TRANSPARENT,
                android.graphics.Color.TRANSPARENT
            ),
            navigationBarStyle = SystemBarStyle.auto(
                android.graphics.Color.TRANSPARENT,
                android.graphics.Color.TRANSPARENT
            )
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isStatusBarContrastEnforced = false
            window.isNavigationBarContrastEnforced = false
        }
        window.attributes = window.attributes.apply {
            layoutInDisplayCutoutMode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            } else {
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        shortcutManager = WebShortcutManager(this)
        val appContainer = (application as MultiCloneApplication).container
        navigationStateStore = appContainer.webNavigationStateStore
        adBlockManager = appContainer.adBlockManager
        networkPrivacyController = appContainer.networkPrivacyController
        privacyConfigStore = appContainer.privacyConfigStore

        val profileKey = intent.getStringExtra(EXTRA_PROFILE_KEY)
        if (profileKey.isNullOrBlank()) {
            Toast.makeText(this, "유효하지 않은 웹 프로필 요청입니다.", Toast.LENGTH_SHORT).show()
            finish()
            return
        }

        // 보안 검증: 외부 앱이 인텐트로 임의 URL/프로필을 주입하지 못하도록
        // 반드시 Room DB에 등록된 공식 프로필만 조회해 DB에 저장된 URL·설정으로 실행합니다.
        lifecycleScope.launch {
            val verifiedProfile = (application as MultiCloneApplication)
                .container
                .webProfileRepository
                .findByProfileKey(profileKey)

            if (verifiedProfile == null || !isAllowedWebUrl(verifiedProfile.url)) {
                Toast.makeText(
                    this@WebProfileActivity,
                    "등록되지 않았거나 허용되지 않는 웹 프로필 요청입니다.",
                    Toast.LENGTH_SHORT
                ).show()
                finish()
                return@launch
            }

            // 숨김 프로필은 시스템 태스크/최근 앱 메타데이터에 실제 프로필명이 남지 않도록 중립 라벨 사용
            if (verifiedProfile.isHidden) {
                applyTaskDescription("MultiClone", 0xFF10141C.toInt())
            } else {
                applyTaskDescription(verifiedProfile.displayName, verifiedProfile.accentColorHex.toInt())
            }
            isHiddenProfileWindow = verifiedProfile.isHidden
            if (verifiedProfile.isHidden) {
                PrivacyConfigStore.applyWindowSecurity(window, true)
                applyExcludeFromRecents(true)
            }
            activeProfileKey = verifiedProfile.profileKey
            ActiveWebProfileWindowRegistry.register(this@WebProfileActivity)

            // 메인 스레드 디스크 I/O 블로킹 방지를 위해 초기 복원 상태를 IO 스레드에서 프리로드
            val (preloadedState, preloadedBundle) = withContext(Dispatchers.IO) {
                navigationStateStore.loadInitialSnapshot(verifiedProfile.profileKey)
            }

            val container = (application as MultiCloneApplication).container

            setContent {
                MultiCloneTheme {
                    val privacyPrefs by container.privacyConfigStore.preferences.collectAsStateWithLifecycle()
                    val isUnlocked by container.appLockSessionTracker.isUnlocked.collectAsStateWithLifecycle()
                    val isVaultUnlocked by container.hiddenVaultSessionTracker.isUnlocked.collectAsStateWithLifecycle()
                    var lockError by remember { mutableStateOf<String?>(null) }

                    val enforceSecureWindow = privacyPrefs.secureWindowEnabled || verifiedProfile.isHidden
                    LaunchedEffect(enforceSecureWindow) {
                        PrivacyConfigStore.applyWindowSecurity(window, enforceSecureWindow)
                    }

                    val requiresAppLock = privacyPrefs.biometricLockEnabled && !isUnlocked
                    val requiresVaultLock = verifiedProfile.isHidden && !isVaultUnlocked
                    val requiresLock = requiresAppLock || requiresVaultLock

                    val triggerUnlock: () -> Unit = {
                        lockError = null
                        if (!BiometricAuthHelper.canAuthenticate(this@WebProfileActivity)) {
                            if (requiresAppLock) container.appLockSessionTracker.markUnlocked()
                            if (requiresVaultLock) container.hiddenVaultSessionTracker.markUnlocked()
                        } else {
                            BiometricAuthHelper.authenticate(
                                activity = this@WebProfileActivity,
                                title = if (verifiedProfile.isHidden) "숨겨진 웹 프로필" else verifiedProfile.displayName,
                                subtitle = "지문 또는 기기 잠금으로 본인 확인 후 열 수 있어요.",
                                onSuccess = {
                                    lockError = null
                                    if (requiresAppLock) container.appLockSessionTracker.markUnlocked()
                                    if (requiresVaultLock) container.hiddenVaultSessionTracker.markUnlocked()
                                },
                                onError = { err ->
                                    lockError = err
                                }
                            )
                        }
                    }

                    LaunchedEffect(requiresLock) {
                        if (requiresLock) {
                            triggerUnlock()
                        }
                    }

                    if (requiresLock) {
                        BiometricLockGateScreen(
                            title = if (verifiedProfile.isHidden) "숨겨진 웹 프로필" else verifiedProfile.displayName,
                            subtitle = "지문 또는 기기 잠금으로 본인 확인 후 웹 프로필을 열 수 있어요.",
                            errorMessage = lockError,
                            onRequestAuthenticate = triggerUnlock
                        )
                    } else {
                        WebProfileWindowContent(
                            profile = verifiedProfile,
                            preloadedState = preloadedState,
                            preloadedBundle = preloadedBundle,
                            navigationStateStore = navigationStateStore,
                            adBlockManager = adBlockManager,
                            blockThirdPartyCookies = privacyPrefs.blockThirdPartyCookies,
                            isMultiProfileSupported = profileManager.isMultiProfileSupported(),
                            allowPinShortcut = !verifiedProfile.isHidden,
                            onPinShortcut = {
                                val requested = shortcutManager.requestPinShortcut(verifiedProfile)
                                val msg = if (requested) {
                                    "홈 화면 바로가기 추가를 요청했습니다."
                                } else {
                                    "현재 런처에서 홈 화면 바로가기 고정을 지원하지 않습니다."
                                }
                                Toast.makeText(this@WebProfileActivity, msg, Toast.LENGTH_SHORT).show()
                            },
                            onClose = { finish() }
                        )
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        if (isHiddenProfileWindow) {
            PrivacyConfigStore.applyWindowSecurity(window, true)
            applyExcludeFromRecents(true)
        }
        activeWebView?.onResume()
        activeChildPopupWebView?.onResume()
    }

    override fun onPause() {
        if (!isPurgedByDeletion) {
            cancelPendingSnapshotSave(activeWebView)
            persistActiveNavigationState(includeWebViewSnapshot = true, asyncBlobWrite = false)
            activeProfileKey?.let { flushCookiesThrottled(it, force = true) }
        }
        activeChildPopupWebView?.onPause()
        activeWebView?.onPause()
        super.onPause()
    }

    override fun onStop() {
        if (!isPurgedByDeletion) {
            cancelPendingSnapshotSave(activeWebView)
            persistActiveNavigationState(includeWebViewSnapshot = true, asyncBlobWrite = false)
            activeProfileKey?.let { flushCookiesThrottled(it, force = true) }
        }
        super.onStop()
    }

    override fun onDestroy() {
        ActiveWebProfileWindowRegistry.unregister(this)
        super.onDestroy()
    }

    override fun purgeAndCloseForDeletion() {
        isPurgedByDeletion = true
        val mainView = activeWebView
        pendingScrollSaveRunnable?.let { mainView?.removeCallbacks(it) }
        pendingScrollSaveRunnable = null
        cancelPendingSnapshotSave(mainView)

        val childView = activeChildPopupWebView
        activeChildPopupWebView = null
        childView?.let { destroyWebViewSafely(it) }

        activeWebView = null
        mainView?.let { destroyWebViewSafely(it) }

        runCatching { finishAndRemoveTask() }.onFailure { finish() }
    }

    private fun destroyWebViewSafely(view: WebView) {
        runCatching {
            view.stopLoading()
            view.clearCache(true)
            view.clearHistory()
            view.clearFormData()
            view.loadUrl("about:blank")
            (view.parent as? ViewGroup)?.removeView(view)
            view.destroy()
        }
    }

    private fun updateAdBlockPageContext(url: String?) {
        currentPageUrlForAdBlock = url
        currentPageHostForAdBlock = AdBlockFilterParser.extractHost(url)
        isCurrentPageAllowlistedForAdBlock = adBlockManager.isSiteAllowlisted(url)
    }

    private fun flushCookiesThrottled(profileKey: String, force: Boolean = false) {
        if (isPurgedByDeletion) return
        val now = SystemClock.elapsedRealtime()
        if (force || now - lastCookieFlushElapsedMs >= COOKIE_FLUSH_THROTTLE_MS) {
            lastCookieFlushElapsedMs = now
            profileManager.flushCookies(profileKey)
        }
    }

    private fun cancelPendingSnapshotSave(view: WebView?) {
        pendingSnapshotSaveRunnable?.let { runnable ->
            view?.removeCallbacks(runnable)
        }
        pendingSnapshotSaveRunnable = null
    }

    /**
     * 페이지 탐색 중에는 가벼운 메타데이터만 즉시 갱신하고,
     * 무거운 WebView.saveState(Bundle)은 1200ms 디바운스로 합쳐 스크롤 시작 직후 순간 멈춤을 방지합니다.
     */
    private fun scheduleDebouncedNavigationSnapshot(view: WebView?) {
        persistActiveNavigationState(includeWebViewSnapshot = false, asyncBlobWrite = true)
        val targetView = view ?: return
        cancelPendingSnapshotSave(targetView)
        val snapshotTask = Runnable {
            pendingSnapshotSaveRunnable = null
            if (!targetView.isAttachedToWindow || activeWebView !== targetView) return@Runnable
            persistActiveNavigationState(includeWebViewSnapshot = true, asyncBlobWrite = true)
        }
        pendingSnapshotSaveRunnable = snapshotTask
        targetView.postDelayed(snapshotTask, SNAPSHOT_DEBOUNCE_MS)
    }

    private fun persistActiveNavigationState(
        includeWebViewSnapshot: Boolean = true,
        asyncBlobWrite: Boolean = false
    ) {
        if (isPurgedByDeletion) return
        val key = activeProfileKey ?: return
        if (isAwaitingInitialScrollRestore || isRestoringInitialSession) return
        val webView = activeWebView
        val urlToSave = webView?.url?.takeIf { isAllowedWebUrl(it) } ?: latestVisitedUrl
        if (urlToSave.isNullOrBlank() || WebNavigationStateStore.isTransientInterstitialUrl(urlToSave)) {
            return
        }
        val scrollX = webView?.scrollX ?: latestScrollX
        val scrollY = webView?.scrollY ?: latestScrollY

        val backForwardList = runCatching { webView?.copyBackForwardList() }.getOrNull()
        val (nativeUrls, nativeIndex) = extractNativeHistory(backForwardList)
        val mergedHistory = if (nativeUrls.isNotEmpty()) {
            historyFallbackNavigator.buildMergedHistory(nativeUrls, nativeIndex)
        } else {
            null
        }

        navigationStateStore.saveState(
            profileKey = key,
            url = urlToSave,
            scrollX = scrollX,
            scrollY = scrollY,
            historyUrls = mergedHistory?.first,
            currentHistoryIndex = mergedHistory?.second ?: -1
        )

        if (includeWebViewSnapshot &&
            webView != null &&
            backForwardList != null &&
            backForwardList.size > 0 &&
            !pendingClearHistoryAfterFallback
        ) {
            val stateBundle = Bundle()
            val savedList = runCatching { webView.saveState(stateBundle) }.getOrNull()
            if (savedList != null && savedList.size > 0 && !stateBundle.isEmpty) {
                navigationStateStore.saveWebViewStateBundle(
                    profileKey = key,
                    bundle = stateBundle,
                    async = asyncBlobWrite
                )
            }
        }
    }

    private fun applyExcludeFromRecents(exclude: Boolean) {
        runCatching {
            val am = getSystemService(ActivityManager::class.java)
            am?.appTasks?.firstOrNull()?.setExcludeFromRecents(exclude)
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

    @OptIn(ExperimentalMaterial3Api::class)
    @SuppressLint("SetJavaScriptEnabled", "ClickableViewAccessibility")
    @Composable
    private fun WebProfileWindowContent(
        profile: WebProfile,
        preloadedState: WebNavigationState?,
        preloadedBundle: Bundle?,
        navigationStateStore: WebNavigationStateStore,
        adBlockManager: AdBlockManager,
        blockThirdPartyCookies: Boolean,
        isMultiProfileSupported: Boolean,
        allowPinShortcut: Boolean,
        onPinShortcut: () -> Unit,
        onClose: () -> Unit
    ) {
        var isolationAttachFailed by remember(profile.profileKey) { mutableStateOf(false) }
        if (!isMultiProfileSupported || isolationAttachFailed) {
            WebIsolationBlockedScreen(
                profileName = profile.displayName,
                onClose = onClose
            )
            return
        }

        val initialUrl = remember(profile.profileKey, profile.url, preloadedState) {
            preloadedState?.lastUrl?.takeIf { isAllowedWebUrl(it) } ?: profile.url
        }
        var consumedPreloadedSnapshot by remember(profile.profileKey) { mutableStateOf(false) }
        var pendingGeolocationRequest by remember {
            mutableStateOf<Pair<String, GeolocationPermissions.Callback>?>(null)
        }

        val adBlockState by adBlockManager.state.collectAsStateWithLifecycle()
        var webViewRef by remember { mutableStateOf<WebView?>(null) }
        var currentUrl by remember { mutableStateOf(initialUrl) }
        var blockedAdsCount by remember { mutableIntStateOf(0) }
        val blockedAdsAtomic = remember { java.util.concurrent.atomic.AtomicInteger(0) }
        val blockedCountSyncScheduled = remember { java.util.concurrent.atomic.AtomicBoolean(false) }
        val recordBlockedAd: (WebView?) -> Unit = { targetView ->
            val updated = blockedAdsAtomic.incrementAndGet()
            if (targetView != null && blockedCountSyncScheduled.compareAndSet(false, true)) {
                targetView.postDelayed({
                    blockedCountSyncScheduled.set(false)
                    blockedAdsCount = blockedAdsAtomic.get()
                }, 250L)
            } else if (targetView == null) {
                blockedAdsCount = updated
            }
        }
        val resetBlockedAdsCount: () -> Unit = {
            blockedAdsAtomic.set(0)
            blockedCountSyncScheduled.set(false)
            blockedAdsCount = 0
        }
        var showAdBlockSheet by remember { mutableStateOf(false) }
        var showMoreToolsSheet by remember { mutableStateOf(false) }
        var fullscreenCustomView by remember { mutableStateOf<View?>(null) }
        var fullscreenCustomViewCallback by remember {
            mutableStateOf<WebChromeClient.CustomViewCallback?>(null)
        }
        var popupOverlayWebView by remember { mutableStateOf<WebView?>(null) }
        var popupOverlayUrl by remember { mutableStateOf("") }
        var webViewRecreationKey by remember { mutableIntStateOf(0) }

        val dismissPopupOverlay: () -> Unit = {
            val existing = popupOverlayWebView
            popupOverlayWebView = null
            popupOverlayUrl = ""
            if (activeChildPopupWebView === existing) {
                activeChildPopupWebView = null
            }
            existing?.let { pv ->
                pv.stopLoading()
                pv.destroy()
            }
        }

        val currentHost = remember(currentUrl) { AdBlockFilterParser.extractHost(currentUrl) }
        val displayHost = remember(currentUrl, profile.displayName) {
            currentHost?.ifBlank { null }
                ?: Uri.parse(currentUrl).host.orEmpty().removePrefix("www.").ifBlank { profile.displayName }
        }
        val isSiteAllowlisted = remember(currentHost, adBlockState.allowlistedHosts) {
            currentHost != null && AdBlockRuleMatcher.matchesDomainOrParent(
                currentHost,
                adBlockState.allowlistedHosts
            )
        }
        LaunchedEffect(currentUrl, isSiteAllowlisted) {
            isCurrentPageAllowlistedForAdBlock = isSiteAllowlisted
        }
        LaunchedEffect(blockThirdPartyCookies, webViewRef) {
            val view = webViewRef ?: return@LaunchedEffect
            profileManager.updateThirdPartyCookiePolicy(
                webView = view,
                profileKey = profile.profileKey,
                allowThirdPartyCookies = !blockThirdPartyCookies
            )
        }
        val isAdBlockActiveOnSite = adBlockState.enabled && !isSiteAllowlisted
        val loadProgressState = remember { mutableFloatStateOf(0f) }
        val isLoadingState = remember { mutableStateOf(true) }
        var canGoBack by remember { mutableStateOf(false) }
        var canGoForward by remember { mutableStateOf(false) }
        var desktopMode by remember { mutableStateOf(profile.useDesktopMode) }
        var isEditingAddress by remember { mutableStateOf(false) }
        var addressField by remember { mutableStateOf(TextFieldValue(initialUrl)) }
        val addressFocusRequester = remember { FocusRequester() }
        val keyboardController = LocalSoftwareKeyboardController.current
        val density = LocalDensity.current
        val barsVisibilityController = remember(density) {
            with(density) {
                WebChromeBarsVisibilityController(
                    hideDistancePx = 36.dp.toPx(),
                    showDistancePx = 22.dp.toPx(),
                    topRevealScrollYPx = 12.dp.roundToPx()
                )
            }
        }
        val savedMode = remember(profile.profileKey) { navigationStateStore.toolbarMode(profile.profileKey) }
        var persistMode by rememberSaveable(profile.profileKey) { mutableStateOf(savedMode != null) }
        var mode by rememberSaveable(profile.profileKey) { mutableStateOf(savedMode ?: WebToolbarMode.AUTO) }
        var beforeFullscreen by rememberSaveable(profile.profileKey) { mutableStateOf(WebToolbarMode.AUTO) }
        var choosingMode by remember { mutableStateOf(false) }
        var revealed by remember { mutableStateOf(false) }
        val keyboardVisible = WindowInsets.ime.getBottom(density) > 0
        val autoProgress = remember { mutableFloatStateOf(0f) }
        var areChromeBarsVisible by remember { mutableStateOf(true) }
        val forceShowBars: () -> Unit = {
            areChromeBarsVisible = barsVisibilityController.forceShow()
            autoProgress.floatValue = 0f
        }
        val selectMode: (WebToolbarMode) -> Unit = { next ->
            if (next == WebToolbarMode.FULLSCREEN && mode != next) beforeFullscreen = mode
            mode = next
            if (persistMode) navigationStateStore.saveToolbarMode(profile.profileKey, next)
            revealed = false
            showMoreToolsSheet = false
            choosingMode = false
            forceShowBars()
        }
        var previousHost by remember(profile.url) { mutableStateOf(AdBlockFilterParser.extractHost(profile.url)) }
        var revealOrigin by remember { mutableStateOf(false) }
        LaunchedEffect(currentHost) {
            revealOrigin = currentHost != null && currentHost != previousHost
            if (currentHost != null) previousHost = currentHost
            if (revealOrigin) {
                kotlinx.coroutines.delay(3500)
                revealOrigin = false
            }
        }
        val showOrigin = revealOrigin || keyboardVisible || pendingGeolocationRequest != null
        val layout = mode.layout(areChromeBarsVisible, revealed, isEditingAddress, keyboardVisible, showOrigin)
        val followDrag = mode == WebToolbarMode.AUTO && !revealed && !isEditingAddress &&
            !showMoreToolsSheet && !showAdBlockSheet && !keyboardVisible
        val topBarHeightPx = with(density) { AddressBarHeight.toPx() }
        val bottomBarHeightPx = with(density) { NavigationBarHeight.toPx() }
        val statusBarTopPx = WindowInsets.statusBars.getTop(density).toFloat()
        val navBarBottomPx = WindowInsets.navigationBars.getBottom(density).toFloat()
        val totalTopChromePx = statusBarTopPx + topBarHeightPx
        val totalBottomChromePx = navBarBottomPx + bottomBarHeightPx
        val topHideProgressState = animateFloatAsState(
            targetValue = if (followDrag && !showOrigin) autoProgress.floatValue else if (layout.top) 0f else 1f,
            animationSpec = spring(dampingRatio = 1f, stiffness = 460f),
            label = "topBarHideProgress"
        )
        val bottomHideProgressState = animateFloatAsState(
            targetValue = if (followDrag) autoProgress.floatValue else if (layout.bottom) 0f else 1f,
            animationSpec = spring(dampingRatio = 1f, stiffness = 460f),
            label = "bottomBarHideProgress"
        )
        val isTopBarMounted by remember { derivedStateOf { topHideProgressState.value < 0.99f } }
        val isBottomBarMounted by remember { derivedStateOf { bottomHideProgressState.value < 0.99f } }

        val reserveTop by remember { derivedStateOf { topHideProgressState.value <= 0.01f } }
        val reserveBottom by remember { derivedStateOf { bottomHideProgressState.value <= 0.01f } }
        val viewportPadding = resolveWebViewportPadding(
            reserveTop = reserveTop,
            reserveBottom = reserveBottom,
            statusBarTopPx = statusBarTopPx,
            navBarBottomPx = navBarBottomPx,
            topBarHeightPx = topBarHeightPx,
            bottomBarHeightPx = bottomBarHeightPx
        )
        val viewportTopDp = with(density) { viewportPadding.topPx.toDp() }
        val viewportBottomDp = with(density) { viewportPadding.bottomPx.toDp() }

        val submitAddress: () -> Unit = {
            val resolved = WebUrlResolver.resolveInput(addressField.text)
            if (resolved != null) {
                lastDirectUserNavAtMs = SystemClock.elapsedRealtime()
                isAwaitingInitialScrollRestore = false
                isNavigatingViaFallback = false
                pendingClearHistoryAfterFallback = false
                pendingNativeHistoryStep = false
                historyFallbackNavigator.onUserNavigatedToNewPage()
                forceShowBars()
                currentUrl = resolved
                latestVisitedUrl = resolved
                updateAdBlockPageContext(resolved)
                latestScrollX = 0
                latestScrollY = 0
                webViewRef?.loadUrl(resolved)
                navigationStateStore.saveState(profile.profileKey, resolved, 0, 0)
            }
            isEditingAddress = false
            keyboardController?.hide()
        }

        val navigateToProfileHome: () -> Unit = {
            lastDirectUserNavAtMs = SystemClock.elapsedRealtime()
            isAwaitingInitialScrollRestore = false
            isNavigatingViaFallback = false
            pendingClearHistoryAfterFallback = false
            pendingNativeHistoryStep = false
            historyFallbackNavigator.onUserNavigatedToNewPage()
            forceShowBars()
            currentUrl = profile.url
            latestVisitedUrl = profile.url
            updateAdBlockPageContext(profile.url)
            latestScrollX = 0
            latestScrollY = 0
            webViewRef?.loadUrl(profile.url)
            navigationStateStore.saveState(profile.profileKey, profile.url, 0, 0)
        }

        LaunchedEffect(isEditingAddress) {
            if (isEditingAddress) {
                forceShowBars()
                addressField = TextFieldValue(
                    text = currentUrl,
                    selection = TextRange(0, currentUrl.length)
                )
                addressFocusRequester.requestFocus()
                keyboardController?.show()
            }
        }

        val immersive = fullscreenCustomView != null || (mode == WebToolbarMode.FULLSCREEN &&
            !revealed && !isEditingAddress && !showMoreToolsSheet && !showAdBlockSheet &&
            !showOrigin && popupOverlayWebView == null)
        LaunchedEffect(immersive) {
            val controller = WindowCompat.getInsetsController(window, window.decorView)
            if (immersive) {
                controller.systemBarsBehavior =
                    WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                controller.hide(WindowInsetsCompat.Type.systemBars())
            } else {
                controller.show(WindowInsetsCompat.Type.systemBars())
            }
        }

        BackHandler(
            enabled = fullscreenCustomView != null ||
                popupOverlayWebView != null ||
                isEditingAddress || mode == WebToolbarMode.FULLSCREEN || revealed ||
                canGoBack
        ) {
            when {
                fullscreenCustomView != null -> {
                    val callback = fullscreenCustomViewCallback
                    fullscreenCustomView = null
                    fullscreenCustomViewCallback = null
                    callback?.onCustomViewHidden()
                }
                popupOverlayWebView != null -> {
                    val pv = popupOverlayWebView
                    if (pv?.canGoBack() == true) {
                        pv.goBack()
                    } else {
                        dismissPopupOverlay()
                    }
                }
                isEditingAddress -> {
                    isEditingAddress = false
                    keyboardController?.hide()
                }
                mode == WebToolbarMode.FULLSCREEN -> selectMode(beforeFullscreen)
                revealed -> revealed = false
                else -> navigateBackSkippingInterstitial(webViewRef)
            }
        }

        FrostedGlassCanvas(modifier = Modifier.fillMaxSize()) {
        // 도구 바 숨김 시 상·하단 시스템 바와 펀치홀 영역까지 웹 본문을 최대 확장하는 Edge-to-Edge 루트
        Box(
            modifier = Modifier
                .fillMaxSize()
                .imePadding()
                .clipToBounds()
        ) {
            androidx.compose.runtime.key(webViewRecreationKey) {
            AndroidView(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(
                        top = viewportTopDp,
                        bottom = viewportBottomDp
                    )
                    .graphicsLayer {
                        translationY = if (reserveTop) 0f else (1f - topHideProgressState.value) * totalTopChromePx
                    },
                factory = { ctx ->
                    val usePreloaded = !consumedPreloadedSnapshot && webViewRecreationKey == 0
                    val factoryRestoredState = if (usePreloaded) {
                        preloadedState
                    } else {
                        navigationStateStore.loadState(profile.profileKey)
                    }
                    val factoryStateBundle = if (usePreloaded) {
                        preloadedBundle
                    } else {
                        navigationStateStore.loadWebViewStateBundle(profile.profileKey)
                    }
                    consumedPreloadedSnapshot = true
                    val factoryInitialUrl = factoryRestoredState?.lastUrl
                        ?.takeIf { isAllowedWebUrl(it) }
                        ?: profile.url

                    var pendingRestoreScroll: Pair<Int, Int>? = factoryRestoredState
                        ?.takeIf { it.scrollX > 0 || it.scrollY > 0 }
                        ?.let { it.scrollX to it.scrollY }
                    var userTouchedScroll = false
                    var initialLoadFinished = false
                    var lastCommittedUrl: String? = factoryInitialUrl
                    var lastCommittedHost: String? = AdBlockFilterParser.extractHost(factoryInitialUrl)
                    var navAttemptFromHost: String? = null
                    var navAttemptStartedAtMs = 0L
                    var pendingBlankAdLandingCheck: Runnable? = null
                    var lastAutoRecoveredUrl: String? = null
                    var lastAutoRecoveredAtMs = 0L
                    lastDirectUserNavAtMs = SystemClock.elapsedRealtime()
                    historyFallbackNavigator.clear()
                    isNavigatingViaFallback = false
                    pendingClearHistoryAfterFallback = false
                    pendingNativeHistoryStep = false
                    isRestoringInitialSession = true
                    isAwaitingInitialScrollRestore = pendingRestoreScroll != null
                    currentUrl = factoryInitialUrl
                    latestVisitedUrl = factoryInitialUrl
                    updateAdBlockPageContext(factoryInitialUrl)
                    latestScrollX = factoryRestoredState?.scrollX ?: 0
                    latestScrollY = factoryRestoredState?.scrollY ?: 0

                    fun applyPendingScrollRestore(view: WebView, finalPass: Boolean) {
                        val target = pendingRestoreScroll ?: return
                        if (userTouchedScroll) {
                            pendingRestoreScroll = null
                            isAwaitingInitialScrollRestore = false
                            return
                        }
                        val (targetX, targetY) = target
                        view.post {
                            if (!userTouchedScroll && view.isAttachedToWindow) {
                                view.scrollTo(targetX, targetY)
                            }
                        }
                        if (finalPass) {
                            val retryDelaysMs = longArrayOf(150L, 450L, 900L)
                            retryDelaysMs.forEachIndexed { index, delayMs ->
                                view.postDelayed({
                                    if (!userTouchedScroll && view.isAttachedToWindow) {
                                        if (view.scrollX < targetX || view.scrollY < targetY) {
                                            view.scrollTo(targetX, targetY)
                                        }
                                    }
                                    if (index == retryDelaysMs.lastIndex) {
                                        pendingRestoreScroll = null
                                        isAwaitingInitialScrollRestore = false
                                        latestScrollX = view.scrollX
                                        latestScrollY = view.scrollY
                                    }
                                }, delayMs)
                            }
                        }
                    }

                    WebView(ctx).apply {
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )

                        // 최초 loadUrl/restoreState 호출 전 반드시 독립 프로필 연결 (Fail-Closed: 실패 시 전역 폴백 차단)
                        val attachedProfile = profileManager.attachProfile(
                            webView = this,
                            profileKey = profile.profileKey,
                            allowThirdPartyCookies = !blockThirdPartyCookies
                        )
                        if (attachedProfile == null) {
                            post { isolationAttachFailed = true }
                            return@apply
                        }

                        configureChromeWebSettings(this, desktopMode)
                        attachDownloadListener(this, profile.profileKey)

                        setOnTouchListener { _, event ->
                            if (!userTouchedScroll) {
                                userTouchedScroll = true
                                pendingRestoreScroll = null
                                isAwaitingInitialScrollRestore = false
                            }
                            if (event != null) {
                                val forceBar = isEditingAddress || showMoreToolsSheet || showAdBlockSheet
                                when (event.actionMasked) {
                                    MotionEvent.ACTION_DOWN -> {
                                        revealed = false
                                        lastUserTouchAtMs = SystemClock.elapsedRealtime()
                                        barsVisibilityController.onTouchDown(event.rawX, event.rawY)
                                    }
                                    MotionEvent.ACTION_POINTER_DOWN -> {
                                        barsVisibilityController.onMultiTouch()
                                    }
                                    MotionEvent.ACTION_MOVE -> {
                                        if (event.pointerCount > 1) {
                                            barsVisibilityController.onMultiTouch()
                                        } else {
                                            val nextVisible = barsVisibilityController.onTouchMove(
                                                x = event.rawX,
                                                y = event.rawY,
                                                forceVisible = forceBar
                                            )
                                            if (areChromeBarsVisible != nextVisible) {
                                                areChromeBarsVisible = nextVisible
                                            }
                                        }
                                    }
                                    MotionEvent.ACTION_UP,
                                    MotionEvent.ACTION_CANCEL -> {
                                        barsVisibilityController.onTouchUpOrCancel()
                                    }
                                }
                                autoProgress.floatValue = barsVisibilityController.hideProgress
                            }
                            false
                        }

                        setOnScrollChangeListener { v, scrollX, scrollY, _, oldScrollY ->
                            if (isAwaitingInitialScrollRestore) return@setOnScrollChangeListener
                            latestScrollX = scrollX
                            latestScrollY = scrollY
                            val forceBar = isEditingAddress || showMoreToolsSheet || showAdBlockSheet
                            val nextVisible = barsVisibilityController.onNativeScrollChanged(
                                scrollY = scrollY,
                                oldScrollY = oldScrollY,
                                forceVisible = forceBar
                            )
                            autoProgress.floatValue = barsVisibilityController.hideProgress
                            if (areChromeBarsVisible != nextVisible) {
                                areChromeBarsVisible = nextVisible
                            }
                            pendingScrollSaveRunnable?.let { v.removeCallbacks(it) }
                            val saveTask = Runnable {
                                if (!v.isAttachedToWindow) return@Runnable
                                val current = (v as? WebView)?.url?.takeIf { isAllowedWebUrl(it) }
                                    ?: latestVisitedUrl
                                navigationStateStore.saveState(
                                    profileKey = profile.profileKey,
                                    url = current,
                                    scrollX = v.scrollX,
                                    scrollY = v.scrollY
                                )
                            }
                            pendingScrollSaveRunnable = saveTask
                            v.postDelayed(saveTask, 400L)
                        }

                        webViewClient = object : WebViewClient() {
                            var lastInjectedCosmeticUrl: String? = null

                            private fun cancelBlankAdLandingCheck(targetView: WebView?) {
                                pendingBlankAdLandingCheck?.let { targetView?.removeCallbacks(it) }
                                pendingBlankAdLandingCheck = null
                            }

                            private fun recoverFromBlankAdLanding(targetView: WebView, badUrl: String?) {
                                val now = SystemClock.elapsedRealtime()
                                if (!badUrl.isNullOrBlank() &&
                                    badUrl == lastAutoRecoveredUrl &&
                                    now - lastAutoRecoveredAtMs < 5_000L
                                ) {
                                    return
                                }
                                lastAutoRecoveredUrl = badUrl
                                lastAutoRecoveredAtMs = now
                                recordBlockedAd(targetView)
                                targetView.stopLoading()
                                if (targetView.canGoBack()) {
                                    pendingNativeHistoryStep = true
                                    targetView.goBack()
                                }
                            }

                            override fun shouldInterceptRequest(
                                view: WebView?,
                                request: WebResourceRequest?
                            ): WebResourceResponse? {
                                val reqUrl = request?.url?.toString() ?: return null
                                if (adBlockManager.shouldBlockFast(
                                        requestUrl = reqUrl,
                                        isPageAllowlisted = isCurrentPageAllowlistedForAdBlock,
                                        isMainFrame = request.isForMainFrame,
                                        pageHost = currentPageHostForAdBlock
                                    )
                                ) {
                                    recordBlockedAd(view)
                                    return adBlockManager.createEmptyBlockedResponse()
                                }
                                return super.shouldInterceptRequest(view, request)
                            }

                            override fun shouldOverrideUrlLoading(
                                view: WebView?,
                                request: WebResourceRequest?
                            ): Boolean {
                                val targetUri = request?.url ?: return false
                                val targetUrl = targetUri.toString()
                                val scheme = targetUri.scheme?.lowercase() ?: return false
                                val isRedirect = request.isRedirect
                                if (scheme == "intent") {
                                    val fallback = WebChromeCompatHelper.extractIntentFallbackUrl(targetUrl)
                                    if (fallback != null && !adBlockManager.shouldBlockNavigation(
                                            targetUrl = fallback,
                                            pageUrl = currentPageUrlForAdBlock,
                                            isRedirect = isRedirect
                                        )
                                    ) {
                                        view?.loadUrl(fallback)
                                    }
                                    return true
                                }
                                if (!(scheme == "http" || scheme == "https")) {
                                    return true
                                }
                                if (adBlockManager.shouldBlockNavigation(
                                        targetUrl = targetUrl,
                                        pageUrl = currentPageUrlForAdBlock,
                                        isRedirect = isRedirect
                                    )
                                ) {
                                    recordBlockedAd(view)
                                    // 1차 중계 호스트로 넘어간 직후 302 리다이렉트가 차단되면 하얀 화면에 멈추지 않게 즉시 복귀
                                    if (isRedirect && view != null) {
                                        val now = SystemClock.elapsedRealtime()
                                        val currentViewUrl = view.url
                                        val departedFromCommitted = !currentViewUrl.isNullOrBlank() &&
                                            currentViewUrl != lastCommittedUrl &&
                                            now - navAttemptStartedAtMs <= 8_000L
                                        if (departedFromCommitted && view.canGoBack()) {
                                            view.post { recoverFromBlankAdLanding(view, currentViewUrl) }
                                        }
                                    }
                                    return true
                                }
                                // 페이지가 완전히 로드된 뒤 사용자 터치 없이 JS 타이머가 비인증 타 도메인으로 납치하는 리다이렉트 차단
                                if (request.isForMainFrame &&
                                    !request.hasGesture() &&
                                    !isRedirect &&
                                    adBlockManager.isEnabled() &&
                                    !isCurrentPageAllowlistedForAdBlock
                                ) {
                                    val now = SystemClock.elapsedRealtime()
                                    val targetHost = AdBlockFilterParser.extractHost(targetUrl)
                                    val fromHost = lastCommittedHost
                                    val isSilentCrossSiteHijack = targetHost != null &&
                                        fromHost != null &&
                                        !AdBlockRuleMatcher.isSameSiteDomain(fromHost, targetHost) &&
                                        !AdBlockRuleMatcher.isLegitimateAuthHost(targetHost) &&
                                        lastPageFinishedAtMs > 0L &&
                                        now - lastPageFinishedAtMs >= 1_500L &&
                                        now - lastUserTouchAtMs > 2_500L &&
                                        now - lastDirectUserNavAtMs > 5_000L
                                    if (isSilentCrossSiteHijack) {
                                        recordBlockedAd(view)
                                        return true
                                    }
                                }
                                if (request.isForMainFrame && !isRedirect) {
                                    navAttemptFromHost = lastCommittedHost
                                    navAttemptStartedAtMs = SystemClock.elapsedRealtime()
                                }
                                return false
                            }

                            override fun onRenderProcessGone(
                                view: WebView?,
                                detail: RenderProcessGoneDetail?
                            ): Boolean {
                                // 렌더러가 이미 종료된 시점이므로 빈 WebView 스냅샷으로 덮어쓰지 않고
                                // 마지막 정상 저장본을 유지한 채 메타데이터만 안전하게 동기화합니다.
                                persistActiveNavigationState(includeWebViewSnapshot = false)
                                view?.post {
                                    Toast.makeText(
                                        this@WebProfileActivity,
                                        "웹 페이지를 복구하는 중입니다.",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                    webViewRecreationKey++
                                }
                                return true
                            }

                            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                                cancelBlankAdLandingCheck(view)
                                isLoadingState.value = true
                                lastInjectedCosmeticUrl = null
                                resetBlockedAdsCount()
                                forceShowBars()
                                if (initialLoadFinished) {
                                    pendingRestoreScroll = null
                                    isAwaitingInitialScrollRestore = false
                                }
                                if (!url.isNullOrBlank() && isAllowedWebUrl(url)) {
                                    currentUrl = url
                                    latestVisitedUrl = url
                                    updateAdBlockPageContext(url)
                                }
                                canGoBack = hasEffectiveBackHistory(view)
                                canGoForward = hasEffectiveForwardHistory(view)
                            }

                            override fun onPageCommitVisible(view: WebView?, url: String?) {
                                super.onPageCommitVisible(view, url)
                                val activeUrl = url?.takeIf { isAllowedWebUrl(it) } ?: currentPageUrlForAdBlock
                                if (activeUrl != null && activeUrl != lastInjectedCosmeticUrl) {
                                    adBlockManager.buildCosmeticScriptForPage(activeUrl)?.let { script ->
                                        lastInjectedCosmeticUrl = activeUrl
                                        view?.evaluateJavascript(script, null)
                                    }
                                }
                                networkPrivacyController.buildWebRtcGuardScriptIfNeeded()?.let { script ->
                                    view?.evaluateJavascript(script, null)
                                }
                                if (view != null && pendingRestoreScroll != null) {
                                    applyPendingScrollRestore(view, finalPass = false)
                                }
                            }

                            override fun doUpdateVisitedHistory(
                                view: WebView?,
                                url: String?,
                                isReload: Boolean
                            ) {
                                super.doUpdateVisitedHistory(view, url, isReload)
                                if (!isReload &&
                                    !isNavigatingViaFallback &&
                                    !pendingNativeHistoryStep &&
                                    initialLoadFinished
                                ) {
                                    historyFallbackNavigator.onUserNavigatedToNewPage()
                                }
                                if (!url.isNullOrBlank() && isAllowedWebUrl(url)) {
                                    currentUrl = url
                                    latestVisitedUrl = url
                                    updateAdBlockPageContext(url)
                                    if (!isAwaitingInitialScrollRestore && !isRestoringInitialSession) {
                                        scheduleDebouncedNavigationSnapshot(view)
                                    }
                                }
                                canGoBack = hasEffectiveBackHistory(view)
                                canGoForward = hasEffectiveForwardHistory(view)
                            }

                            override fun onPageFinished(view: WebView?, url: String?) {
                                isLoadingState.value = false
                                initialLoadFinished = true
                                if (pendingClearHistoryAfterFallback) {
                                    pendingClearHistoryAfterFallback = false
                                    isNavigatingViaFallback = false
                                    view?.clearHistory()
                                }
                                pendingNativeHistoryStep = false
                                blockedAdsCount = blockedAdsAtomic.get()
                                if (!url.isNullOrBlank() && isAllowedWebUrl(url)) {
                                    currentUrl = url
                                    latestVisitedUrl = url
                                    updateAdBlockPageContext(url)
                                }
                                canGoBack = hasEffectiveBackHistory(view)
                                canGoForward = hasEffectiveForwardHistory(view)
                                flushCookiesThrottled(profile.profileKey, force = false)

                                val activeUrl = url?.takeIf { isAllowedWebUrl(it) } ?: currentPageUrlForAdBlock
                                if (activeUrl != null && activeUrl != lastInjectedCosmeticUrl) {
                                    adBlockManager.buildCosmeticScriptForPage(activeUrl)?.let { script ->
                                        lastInjectedCosmeticUrl = activeUrl
                                        view?.evaluateJavascript(script, null)
                                    }
                                }

                                // 타 도메인 광고 중계 페이지에서 광고만 차단되어 완전 백지가 된 경우 자동 복귀
                                val finishedHost = AdBlockFilterParser.extractHost(url)
                                val now = SystemClock.elapsedRealtime()
                                lastPageFinishedAtMs = now
                                val fromHost = navAttemptFromHost
                                val shouldCheckBlankAdLanding = view != null &&
                                    !url.isNullOrBlank() &&
                                    isAllowedWebUrl(url) &&
                                    finishedHost != null &&
                                    fromHost != null &&
                                    !AdBlockRuleMatcher.isSameSiteDomain(fromHost, finishedHost) &&
                                    !AdBlockRuleMatcher.isLegitimateAuthHost(finishedHost) &&
                                    adBlockManager.isEnabled() &&
                                    !isCurrentPageAllowlistedForAdBlock &&
                                    view.canGoBack() &&
                                    now - lastDirectUserNavAtMs > 5_000L &&
                                    now - navAttemptStartedAtMs <= 8_000L &&
                                    (blockedAdsAtomic.get() > 0 ||
                                        AdBlockRuleMatcher.isSuspiciousAdRedirectUrl(url, lastCommittedUrl))

                                if (shouldCheckBlankAdLanding) {
                                    val targetWebView = view!!
                                    val expectedUrl = url
                                    cancelBlankAdLandingCheck(targetWebView)
                                    val checkTask = Runnable {
                                        if (!targetWebView.isAttachedToWindow || targetWebView.url != expectedUrl) return@Runnable
                                        targetWebView.evaluateJavascript(BLANK_PAGE_CHECK_JS) { raw ->
                                            val result = raw?.trim('"')
                                            if (result == "BLANK" && targetWebView.url == expectedUrl) {
                                                recoverFromBlankAdLanding(targetWebView, expectedUrl)
                                            } else if (targetWebView.url == expectedUrl) {
                                                lastCommittedUrl = expectedUrl
                                                lastCommittedHost = finishedHost
                                            }
                                        }
                                    }
                                    pendingBlankAdLandingCheck = checkTask
                                    targetWebView.postDelayed(checkTask, 300L)
                                } else if (!url.isNullOrBlank() && isAllowedWebUrl(url) && finishedHost != null) {
                                    lastCommittedUrl = url
                                    lastCommittedHost = finishedHost
                                }

                                if (view != null && pendingRestoreScroll != null) {
                                    applyPendingScrollRestore(view, finalPass = true)
                                } else {
                                    scheduleDebouncedNavigationSnapshot(view)
                                }
                            }
                        }

                        webChromeClient = object : WebChromeClient() {
                            override fun getDefaultVideoPoster(): Bitmap {
                                return Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)
                            }

                            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                loadProgressState.floatValue = newProgress / 100f
                            }

                            override fun onCreateWindow(
                                view: WebView?,
                                isDialog: Boolean,
                                isUserGesture: Boolean,
                                resultMsg: Message?
                            ): Boolean {
                                val parentView = view ?: return false
                                val hitResult = parentView.hitTestResult
                                val hitType = hitResult.type
                                val hitExtra = hitResult.extra
                                val isFromAnchorLink =
                                    hitType == WebView.HitTestResult.SRC_ANCHOR_TYPE ||
                                        hitType == WebView.HitTestResult.SRC_IMAGE_ANCHOR_TYPE
                                val parentPageSnapshot = currentPageUrlForAdBlock
                                val popupCreatedAtMs = SystemClock.elapsedRealtime()

                                // 사용자 클릭 없는 자동 팝업은 즉시 차단
                                if (!isUserGesture &&
                                    adBlockManager.isEnabled() &&
                                    !adBlockManager.isSiteAllowlisted(parentPageSnapshot)
                                ) {
                                    recordBlockedAd(parentView)
                                    return false
                                }

                                val transport = resultMsg?.obj as? WebView.WebViewTransport
                                    ?: return false

                                // 동일 격리 프로필의 자식 WebView를 생성해 광고 팝언더·위장 앵커 클릭재킹은 선차단하고,
                                // 정상 OAuth/로그인 팝업은 window.opener를 유지한 채 오버레이로 엽니다.
                                var popupShown = false
                                var destroyed = false
                                val popupBlockedAds = java.util.concurrent.atomic.AtomicInteger(0)
                                val childPopupPageUrl =
                                    java.util.concurrent.atomic.AtomicReference(parentPageSnapshot)
                                val childPopupView = WebView(ctx).apply {
                                    layoutParams = ViewGroup.LayoutParams(
                                        ViewGroup.LayoutParams.MATCH_PARENT,
                                        ViewGroup.LayoutParams.MATCH_PARENT
                                    )
                                    val childProfile = profileManager.attachProfile(
                                        webView = this,
                                        profileKey = profile.profileKey,
                                        allowThirdPartyCookies = !privacyConfigStore.preferences.value.blockThirdPartyCookies
                                    )
                                    if (childProfile == null) {
                                        destroy()
                                        return false
                                    }
                                    configureChromeWebSettings(this, desktopMode)
                                    attachDownloadListener(this, profile.profileKey)
                                }

                                val cleanupIfUnused = Runnable {
                                    if (!popupShown && !destroyed) {
                                        destroyed = true
                                        childPopupView.stopLoading()
                                        childPopupView.destroy()
                                    }
                                }

                                val closeBlockedPopup: () -> Unit = {
                                    recordBlockedAd(parentView)
                                    parentView.removeCallbacks(cleanupIfUnused)
                                    if (popupShown) {
                                        destroyed = true
                                        parentView.post { dismissPopupOverlay() }
                                    } else {
                                        cleanupIfUnused.run()
                                    }
                                }

                                fun evaluateInitialPopupNavigation(popupUrl: String): Boolean {
                                    if (popupUrl.isBlank() || popupUrl.equals("about:blank", ignoreCase = true)) {
                                        // about:blank 선오픈 후 JS로 실제 URL을 주입하는 팝언더 대비: 아직 오버레이를 띄우지 않고 대기
                                        return false
                                    }
                                    val blocked = !isAllowedWebUrl(popupUrl) ||
                                        adBlockManager.shouldBlockPopup(
                                            targetUrl = popupUrl,
                                            pageUrl = parentPageSnapshot,
                                            isUserGesture = isUserGesture,
                                            isFromAnchorLink = isFromAnchorLink,
                                            anchorExtraUrl = hitExtra.orEmpty()
                                        )
                                    if (blocked) {
                                        closeBlockedPopup()
                                        return true
                                    }
                                    if (adBlockManager.isVerifiedAnchorForMainLoad(
                                            targetUrl = popupUrl,
                                            pageUrl = parentPageSnapshot,
                                            isFromAnchorLink = isFromAnchorLink,
                                            anchorExtraUrl = hitExtra.orEmpty()
                                        )
                                    ) {
                                        parentView.post { parentView.loadUrl(popupUrl) }
                                        parentView.removeCallbacks(cleanupIfUnused)
                                        cleanupIfUnused.run()
                                        return true
                                    }
                                    // 정상 window.open() 팝업(OAuth/로그인/동일 사이트 창): window.opener 유지
                                    popupShown = true
                                    childPopupPageUrl.set(popupUrl)
                                    parentView.removeCallbacks(cleanupIfUnused)
                                    parentView.post {
                                        dismissPopupOverlay()
                                        activeChildPopupWebView = childPopupView
                                        popupOverlayUrl = popupUrl
                                        popupOverlayWebView = childPopupView
                                    }
                                    return false
                                }

                                childPopupView.webViewClient = object : WebViewClient() {
                                    override fun shouldInterceptRequest(
                                        popupView: WebView?,
                                        request: WebResourceRequest?
                                    ): WebResourceResponse? {
                                        val reqUrl = request?.url?.toString() ?: return null
                                        val activePage = childPopupPageUrl.get() ?: parentPageSnapshot
                                        if (adBlockManager.shouldBlock(reqUrl, activePage, request.isForMainFrame)) {
                                            popupBlockedAds.incrementAndGet()
                                            recordBlockedAd(parentView)
                                            return adBlockManager.createEmptyBlockedResponse()
                                        }
                                        return super.shouldInterceptRequest(popupView, request)
                                    }

                                    override fun shouldOverrideUrlLoading(
                                        popupView: WebView?,
                                        request: WebResourceRequest?
                                    ): Boolean {
                                        val popupUrl = request?.url?.toString().orEmpty()
                                        if (!popupShown) {
                                            return evaluateInitialPopupNavigation(popupUrl)
                                        }

                                        if (!isAllowedWebUrl(popupUrl)) {
                                            if (SystemClock.elapsedRealtime() - popupCreatedAtMs <= 4_000L) {
                                                closeBlockedPopup()
                                            }
                                            return true
                                        }
                                        val isRedirect = request?.isRedirect == true
                                        val blockedByRule = adBlockManager.shouldBlockNavigation(
                                            targetUrl = popupUrl,
                                            pageUrl = popupOverlayUrl.ifBlank { parentPageSnapshot },
                                            isRedirect = isRedirect
                                        )
                                        // 팝업이 동일 사이트 중계로 열린 직후(4초 이내) 비인증 타 도메인으로 302 리다이렉트되면 팝언더로 간주해 즉시 닫음
                                        val targetHost = AdBlockFilterParser.extractHost(popupUrl)
                                        val parentHost = AdBlockFilterParser.extractHost(parentPageSnapshot)
                                        val isEarlyCrossSiteRedirect = isRedirect &&
                                            SystemClock.elapsedRealtime() - popupCreatedAtMs <= 4_000L &&
                                            adBlockManager.isEnabled() &&
                                            !adBlockManager.isSiteAllowlisted(parentPageSnapshot) &&
                                            targetHost != null &&
                                            parentHost != null &&
                                            !AdBlockRuleMatcher.isSameSiteDomain(parentHost, targetHost) &&
                                            !AdBlockRuleMatcher.isLegitimateAuthHost(targetHost)

                                        if (blockedByRule || isEarlyCrossSiteRedirect) {
                                            if (SystemClock.elapsedRealtime() - popupCreatedAtMs <= 4_000L) {
                                                closeBlockedPopup()
                                            } else {
                                                recordBlockedAd(parentView)
                                            }
                                            return true
                                        }
                                        return false
                                    }

                                    override fun onPageStarted(
                                        popupView: WebView?,
                                        url: String?,
                                        favicon: Bitmap?
                                    ) {
                                        if (destroyed) return
                                        val startedUrl = url.orEmpty()
                                        if (!popupShown) {
                                            if (evaluateInitialPopupNavigation(startedUrl)) {
                                                popupView?.stopLoading()
                                            }
                                            return
                                        }
                                        if (startedUrl.isNotBlank() && isAllowedWebUrl(startedUrl)) {
                                            if (SystemClock.elapsedRealtime() - popupCreatedAtMs <= 4_000L &&
                                                adBlockManager.shouldBlockNavigation(startedUrl, parentPageSnapshot, isRedirect = true)
                                            ) {
                                                popupView?.stopLoading()
                                                closeBlockedPopup()
                                                return
                                            }
                                            childPopupPageUrl.set(startedUrl)
                                            popupOverlayUrl = startedUrl
                                        }
                                    }

                                    override fun onPageFinished(popupView: WebView?, url: String?) {
                                        if (destroyed) return
                                        val finishedUrl = url.orEmpty()
                                        if (finishedUrl.isNotBlank() && isAllowedWebUrl(finishedUrl)) {
                                            childPopupPageUrl.set(finishedUrl)
                                            popupOverlayUrl = finishedUrl
                                        }
                                        // 팝업이 열린 직후 광고만 차단되어 빈 화면으로 남았으면 자동 닫기 (OAuth 도메인 제외)
                                        val elapsed = SystemClock.elapsedRealtime() - popupCreatedAtMs
                                        val finishedHost = AdBlockFilterParser.extractHost(finishedUrl)
                                        if (popupShown &&
                                            popupView != null &&
                                            elapsed <= 6_000L &&
                                            adBlockManager.isEnabled() &&
                                            !adBlockManager.isSiteAllowlisted(parentPageSnapshot) &&
                                            (finishedHost == null || !AdBlockRuleMatcher.isLegitimateAuthHost(finishedHost)) &&
                                            (finishedUrl.equals("about:blank", ignoreCase = true) || popupBlockedAds.get() > 0)
                                        ) {
                                            popupView.postDelayed({
                                                if (destroyed || !popupView.isAttachedToWindow) return@postDelayed
                                                popupView.evaluateJavascript(BLANK_PAGE_CHECK_JS) { raw ->
                                                    if (raw?.trim('"') == "BLANK") {
                                                        closeBlockedPopup()
                                                    }
                                                }
                                            }, 300L)
                                        }
                                    }
                                }

                                childPopupView.webChromeClient = object : WebChromeClient() {
                                    override fun onCloseWindow(window: WebView?) {
                                        parentView.post { dismissPopupOverlay() }
                                    }
                                }

                                parentView.postDelayed(cleanupIfUnused, 4000L)
                                transport.webView = childPopupView
                                resultMsg.sendToTarget()
                                return true
                            }

                            override fun onShowCustomView(
                                view: View?,
                                callback: CustomViewCallback?
                            ) {
                                if (view == null) {
                                    callback?.onCustomViewHidden()
                                    return
                                }
                                val previousCallback = fullscreenCustomViewCallback
                                fullscreenCustomViewCallback = callback
                                fullscreenCustomView = view
                                previousCallback?.onCustomViewHidden()
                            }

                            override fun onHideCustomView() {
                                val callback = fullscreenCustomViewCallback
                                fullscreenCustomView = null
                                fullscreenCustomViewCallback = null
                                callback?.onCustomViewHidden()
                            }

                            override fun onGeolocationPermissionsShowPrompt(
                                origin: String?,
                                callback: GeolocationPermissions.Callback?
                            ) {
                                if (origin.isNullOrBlank() || callback == null) {
                                    callback?.invoke(origin, false, false)
                                    return
                                }
                                // 직전 미응답 요청이 남아 있다면 안전하게 거부 처리 후 새 요청 표시
                                pendingGeolocationRequest?.let { (prevOrigin, prevCb) ->
                                    prevCb.invoke(prevOrigin, false, false)
                                }
                                pendingGeolocationRequest = origin to callback
                            }

                            override fun onGeolocationPermissionsHidePrompt() {
                                pendingGeolocationRequest = null
                            }

                            override fun onPermissionRequest(request: PermissionRequest?) {
                                val req = request ?: return
                                if (req.resources.contains(PermissionRequest.RESOURCE_PROTECTED_MEDIA_ID)) {
                                    req.grant(arrayOf(PermissionRequest.RESOURCE_PROTECTED_MEDIA_ID))
                                } else {
                                    req.deny()
                                }
                            }

                            override fun onJsAlert(
                                view: WebView?,
                                url: String?,
                                message: String?,
                                result: JsResult?
                            ): Boolean {
                                if (adBlockManager.shouldBlockJsDialog(url, currentPageUrlForAdBlock)) {
                                    result?.cancel()
                                    view?.post { blockedAdsCount++ }
                                    return true
                                }
                                return super.onJsAlert(view, url, message, result)
                            }

                            override fun onJsConfirm(
                                view: WebView?,
                                url: String?,
                                message: String?,
                                result: JsResult?
                            ): Boolean {
                                if (adBlockManager.shouldBlockJsDialog(url, currentPageUrlForAdBlock)) {
                                    result?.cancel()
                                    view?.post { blockedAdsCount++ }
                                    return true
                                }
                                return super.onJsConfirm(view, url, message, result)
                            }

                            override fun onJsBeforeUnload(
                                view: WebView?,
                                url: String?,
                                message: String?,
                                result: JsResult?
                            ): Boolean {
                                if (adBlockManager.shouldBlockJsDialog(url, currentPageUrlForAdBlock)) {
                                    result?.confirm()
                                    view?.post { blockedAdsCount++ }
                                    return true
                                }
                                return super.onJsBeforeUnload(view, url, message, result)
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
                        activeWebView = this
                        networkPrivacyController.ensureReadyForWebView {
                            if (activeWebView !== this) return@ensureReadyForWebView
                            var restoredNatively = false
                            if (factoryStateBundle != null) {
                                val restoredList = runCatching { restoreState(factoryStateBundle) }.getOrNull()
                                val restoredCurrentUrl = restoredList?.currentItem?.url
                                if (restoredList != null &&
                                    restoredList.size > 0 &&
                                    !restoredCurrentUrl.isNullOrBlank() &&
                                    isAllowedWebUrl(restoredCurrentUrl) &&
                                    !WebNavigationStateStore.isTransientInterstitialUrl(restoredCurrentUrl)
                                ) {
                                    restoredNatively = true
                                    currentUrl = restoredCurrentUrl
                                    latestVisitedUrl = restoredCurrentUrl
                                    updateAdBlockPageContext(restoredCurrentUrl)

                                    val (nativeUrls, nativeIndex) = extractNativeHistory(restoredList)
                                    if (factoryRestoredState != null && factoryRestoredState.historyUrls.isNotEmpty()) {
                                        historyFallbackNavigator.seedMissingEdges(
                                            savedHistoryUrls = factoryRestoredState.historyUrls,
                                            savedIndex = factoryRestoredState.currentHistoryIndex,
                                            nativeUrls = nativeUrls,
                                            nativeIndex = nativeIndex
                                        )
                                    }
                                    if (factoryRestoredState?.lastUrl != restoredCurrentUrl) {
                                        pendingRestoreScroll = null
                                        isAwaitingInitialScrollRestore = false
                                    }
                                    canGoBack = hasEffectiveBackHistory(this)
                                    canGoForward = hasEffectiveForwardHistory(this)
                                } else {
                                    navigationStateStore.clearWebViewStateBlob(profile.profileKey)
                                    clearHistory()
                                }
                            }
                            isRestoringInitialSession = false

                            if (!restoredNatively) {
                                if (factoryRestoredState != null && factoryRestoredState.historyUrls.isNotEmpty()) {
                                    historyFallbackNavigator.seedFullFallback(
                                        historyUrls = factoryRestoredState.historyUrls,
                                        currentIndex = factoryRestoredState.currentHistoryIndex
                                    )
                                }
                                canGoBack = hasEffectiveBackHistory(this)
                                canGoForward = hasEffectiveForwardHistory(this)
                                loadUrl(factoryInitialUrl)
                            }
                        }
                    }
                },
                onRelease = { view ->
                    pendingGeolocationRequest?.let { (origin, cb) ->
                        cb.invoke(origin, false, false)
                    }
                    pendingGeolocationRequest = null
                    dismissPopupOverlay()
                    pendingScrollSaveRunnable?.let { view.removeCallbacks(it) }
                    pendingScrollSaveRunnable = null
                    cancelPendingSnapshotSave(view)
                    if (!isPurgedByDeletion) {
                        persistActiveNavigationState(includeWebViewSnapshot = true, asyncBlobWrite = false)
                        activeProfileKey?.let { flushCookiesThrottled(it, force = true) }
                    }
                    if (activeWebView === view) {
                        activeWebView = null
                    }
                    view.stopLoading()
                    view.destroy()
                }
            )
            }

            // 상단 바 오버레이 (상태바 배경 포함 · 숨김 시 함께 슬라이드·페이드 아웃해 투명 상태바 뒤까지 개방)
            if (isTopBarMounted || isEditingAddress) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .graphicsLayer {
                            val p = topHideProgressState.value
                            translationY = -p * totalTopChromePx
                            alpha = (1f - p * 1.15f).coerceIn(0f, 1f)
                        }
                        .background(AppTheme.colors.edgeFadeColor.copy(alpha = 0.94f))
                        .statusBarsPadding()
                        .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))
                        .windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Horizontal))
                ) {
                    WebChromeTopBar(
                        isEditingAddress = isEditingAddress,
                        addressField = addressField,
                        onAddressFieldChange = { addressField = it },
                        addressFocusRequester = addressFocusRequester,
                        onSubmitAddress = submitAddress,
                        onCancelAddressEdit = {
                            isEditingAddress = false
                            keyboardController?.hide()
                        },
                        onStartAddressEdit = { isEditingAddress = true },
                        accentColorHex = profile.accentColorHex,
                        displayHost = displayHost,
                        isAdBlockActiveOnSite = isAdBlockActiveOnSite,
                        onOpenAdBlockSheet = { showAdBlockSheet = true },
                        loading = isLoadingState.value,
                        onReload = {
                            if (isLoadingState.value) {
                                webViewRef?.stopLoading()
                                isLoadingState.value = false
                            } else webViewRef?.reload()
                        }
                    )
                }
            }

            // 진행 표시줄도 상단 바 안쪽 하단에 맞춰 웹페이지 시작 부분을 가리지 않는다.
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .graphicsLayer {
                        alpha = 1f - topHideProgressState.value
                        translationY = (1f - topHideProgressState.value) * totalTopChromePx - size.height
                    }
            ) {
                WebLoadingProgressBar(
                    isLoading = { isLoadingState.value },
                    progress = { loadProgressState.floatValue },
                    showIdleDivider = layout.top
                )
            }

            // 하단 바 오버레이 (시스템 내비게이션 바 배경 포함 · 숨김 시 함께 슬라이드·페이드 아웃해 하단 끝까지 개방)
            if (isBottomBarMounted) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .graphicsLayer {
                            val p = bottomHideProgressState.value
                            translationY = p * totalBottomChromePx
                            alpha = (1f - p * 1.15f).coerceIn(0f, 1f)
                        }
                        .background(AppTheme.colors.edgeFadeColor.copy(alpha = 0.94f))
                        .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))
                        .windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Horizontal))
                        .navigationBarsPadding()
                ) {
                    WebChromeBottomBar(
                        canGoBack = canGoBack,
                        canGoForward = canGoForward,
                        onHome = navigateToProfileHome,
                        onSearch = { isEditingAddress = true },
                        onOpenMore = {
                            choosingMode = false
                            showMoreToolsSheet = true
                        },
                        onBack = {
                            forceShowBars()
                            navigateBackSkippingInterstitial(webViewRef)
                        },
                        onForward = {
                            forceShowBars()
                            navigateForward(webViewRef)
                        }
                    )
                }
            }

            // 우측 가장자리 초슬림 반투명 세로 복원 손잡이 (위·아래 본문 0dp 점유 · 하단 웹 컨트롤 비간섭)
            if (layout.handle && !isBottomBarMounted && popupOverlayWebView == null && fullscreenCustomView == null) {
                ToolbarHandle(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.End))
                        .windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.End))
                        .offset(y = 56.dp),
                    reveal = {
                        revealed = true
                        forceShowBars()
                    }
                )
            }
        }

        // 정상 window.open() 자식 팝업 오버레이 (OAuth 로그인 등 window.opener 유지)
        popupOverlayWebView?.let { childView ->
            FrostedGlassCanvas(modifier = Modifier.fillMaxSize()) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        .navigationBarsPadding()
                        .imePadding()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .background(AppTheme.colors.glassSurface)
                            .padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = Uri.parse(popupOverlayUrl).host.orEmpty().removePrefix("www.")
                                .ifBlank { "팝업 창" },
                            style = MaterialTheme.typography.titleMedium,
                            color = AppTheme.colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = dismissPopupOverlay,
                            modifier = Modifier.size(34.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "팝업 닫기",
                                tint = AppTheme.colors.textSecondary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    TossHairlineDivider()
                    AndroidView(
                        modifier = Modifier.fillMaxSize(),
                        factory = { ctx ->
                            FrameLayout(ctx).apply {
                                (childView.parent as? ViewGroup)?.removeView(childView)
                                addView(
                                    childView,
                                    FrameLayout.LayoutParams(
                                        ViewGroup.LayoutParams.MATCH_PARENT,
                                        ViewGroup.LayoutParams.MATCH_PARENT
                                    )
                                )
                            }
                        },
                        onRelease = { container ->
                            container.removeAllViews()
                        }
                    )
                }
            }
        }

        // HTML5 동영상 전체 화면 오버레이
        fullscreenCustomView?.let { customView ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black)
            ) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { ctx ->
                        FrameLayout(ctx).apply {
                            (customView.parent as? ViewGroup)?.removeView(customView)
                            addView(
                                customView,
                                FrameLayout.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT
                                )
                            )
                        }
                    },
                    onRelease = { container ->
                        container.removeAllViews()
                    }
                )
            }
        }
        }

        pendingGeolocationRequest?.let { (geoOrigin, geoCallback) ->
            val geoHost = remember(geoOrigin) {
                Uri.parse(geoOrigin).host.orEmpty().removePrefix("www.").ifBlank { geoOrigin }
            }
            ModalBottomSheet(
                onDismissRequest = {
                    geoCallback.invoke(geoOrigin, false, false)
                    pendingGeolocationRequest = null
                },
                sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
                containerColor = AppTheme.colors.glassSheet,
                shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
                dragHandle = { AppleSheetHandle() }
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 22.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Text(
                        text = "위치 정보 요청",
                        style = MaterialTheme.typography.titleLarge,
                        color = AppTheme.colors.textPrimary
                    )
                    Text(
                        text = "'$geoHost' 사이트가 기기의 위치 정보를 요청했어요. 허용하더라도 이번 세션에만 임시 적용되며 프로필 삭제 시 함께 정리됩니다.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = AppTheme.colors.textSecondary
                    )
                    TossPrimaryButton(
                        text = "이번만 허용",
                        onClick = {
                            geoCallback.invoke(geoOrigin, true, false)
                            pendingGeolocationRequest = null
                        }
                    )
                    TossSecondaryButton(
                        text = "거부",
                        onClick = {
                            geoCallback.invoke(geoOrigin, false, false)
                            pendingGeolocationRequest = null
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                }
            }
        }

        if (showMoreToolsSheet) {
            ModalBottomSheet(
                onDismissRequest = {
                    if (choosingMode) choosingMode = false else showMoreToolsSheet = false
                },
                sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
                containerColor = AppTheme.colors.glassSheet,
                shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
                dragHandle = { AppleSheetHandle() }
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .navigationBarsPadding()
                        .padding(horizontal = 20.dp, vertical = 8.dp)
                ) {
                    if (choosingMode) {
                        ToolbarSettings(mode, persistMode, { save ->
                            persistMode = save
                            navigationStateStore.saveToolbarMode(profile.profileKey, mode.takeIf { save })
                        }, selectMode)
                        return@Column
                    }
                    Text(
                        text = profile.displayName,
                        style = MaterialTheme.typography.titleLarge,
                        color = AppTheme.colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    TossHairlineDivider()

                    Text(
                        text = displayHost,
                        style = MaterialTheme.typography.bodySmall,
                        color = AppTheme.colors.textSecondary
                    )
                    Row(
                        Modifier.fillMaxWidth().clickable { choosingMode = true }
                            .padding(horizontal = 6.dp, vertical = 15.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("툴바 표시 설정", Modifier.weight(1f), color = AppTheme.colors.textPrimary)
                        Text(mode.label, color = AppTheme.colors.accent)
                    }
                    Row(
                        Modifier.fillMaxWidth().clickable {
                            desktopMode = !desktopMode
                            showMoreToolsSheet = false
                            webViewRef?.let { view ->
                                applyUserAgent(view, desktopMode)
                                view.reload()
                            }
                        }.padding(horizontal = 6.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.Computer, null, tint = AppTheme.colors.textPrimary, modifier = Modifier.size(21.dp))
                        Spacer(Modifier.width(14.dp))
                        Text("데스크톱 모드", Modifier.weight(1f), color = AppTheme.colors.textPrimary)
                        Switch(checked = desktopMode, onCheckedChange = null)
                    }
                    TossHairlineDivider()

                    if (allowPinShortcut) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable {
                                    showMoreToolsSheet = false
                                    onPinShortcut()
                                }
                                .padding(horizontal = 6.dp, vertical = 15.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PushPin,
                                contentDescription = null,
                                tint = AppTheme.colors.textPrimary,
                                modifier = Modifier.size(21.dp)
                            )
                            Spacer(modifier = Modifier.width(14.dp))
                            Text(
                                text = "홈 화면 바로가기 추가",
                                style = MaterialTheme.typography.bodyLarge,
                                color = AppTheme.colors.textPrimary
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable {
                                showMoreToolsSheet = false
                                showAdBlockSheet = true
                            }
                            .padding(horizontal = 6.dp, vertical = 15.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (isAdBlockActiveOnSite) Icons.Rounded.GppGood else Icons.Rounded.GppMaybe,
                            contentDescription = null,
                            tint = if (isAdBlockActiveOnSite) AppTheme.colors.accent else AppTheme.colors.textPrimary,
                            modifier = Modifier.size(21.dp)
                        )
                        Spacer(modifier = Modifier.width(14.dp))
                        Text(
                            text = "광고 차단 설정",
                            style = MaterialTheme.typography.bodyLarge,
                            color = AppTheme.colors.textPrimary
                        )
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable {
                                showMoreToolsSheet = false
                                webViewRef?.reload()
                            }
                            .padding(horizontal = 6.dp, vertical = 15.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = null,
                            tint = AppTheme.colors.textPrimary,
                            modifier = Modifier.size(21.dp)
                        )
                        Spacer(modifier = Modifier.width(14.dp))
                        Text(
                            text = "새로고침",
                            style = MaterialTheme.typography.bodyLarge,
                            color = AppTheme.colors.textPrimary
                        )
                    }

                    TossHairlineDivider()

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable {
                                showMoreToolsSheet = false
                                onClose()
                            }
                            .padding(horizontal = 6.dp, vertical = 15.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = null,
                            tint = AppTheme.colors.textPrimary,
                            modifier = Modifier.size(21.dp)
                        )
                        Spacer(modifier = Modifier.width(14.dp))
                        Text(
                            text = "닫기",
                            style = MaterialTheme.typography.bodyLarge,
                            color = AppTheme.colors.textPrimary
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                }
            }
        }

        if (showAdBlockSheet) {
            ModalBottomSheet(
                onDismissRequest = { showAdBlockSheet = false },
                sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
                containerColor = AppTheme.colors.glassSheet,
                shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
                dragHandle = { AppleSheetHandle() }
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 22.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Text(
                        text = currentHost ?: profile.displayName,
                        style = MaterialTheme.typography.titleLarge,
                        color = AppTheme.colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    val statusSubtitle = when {
                        !adBlockState.enabled -> "전체 웹 광고 차단이 꺼져 있어요."
                        isSiteAllowlisted -> "이 사이트는 예외 허용 목록에 등록되어 있어요."
                        else -> "이 페이지에서 광고·추적기 ${blockedAdsCount}건을 차단했어요. (규칙 %,d개)".format(
                            adBlockState.totalRuleCount
                        )
                    }
                    Text(
                        text = statusSubtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = AppTheme.colors.textSecondary
                    )

                    if (adBlockState.enabled && currentHost != null) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .frostedGlass(
                                    shape = RoundedCornerShape(16.dp),
                                    containerColor = AppTheme.colors.glassSurface,
                                    borderWidth = 0.85.dp
                                )
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "이 사이트에서 광고 차단",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = AppTheme.colors.textPrimary
                                )
                                Text(
                                    text = "로그인·결제 화면이 깨지면 끌 수 있어요",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = AppTheme.colors.textSecondary
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Switch(
                                checked = !isSiteAllowlisted,
                                onCheckedChange = { enableForSite ->
                                    adBlockManager.setSiteAllowlisted(currentHost, allowlisted = !enableForSite)
                                    isCurrentPageAllowlistedForAdBlock = !enableForSite
                                    resetBlockedAdsCount()
                                    webViewRef?.reload()
                                    val msg = if (enableForSite) {
                                        "'$currentHost'에서 광고 차단을 다시 켰습니다."
                                    } else {
                                        "'$currentHost'을(를) 예외 허용 사이트에 추가했습니다."
                                    }
                                    Toast.makeText(this@WebProfileActivity, msg, Toast.LENGTH_SHORT).show()
                                },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Color.White,
                                    checkedTrackColor = AppTheme.colors.accent
                                )
                            )
                        }
                    } else if (!adBlockState.enabled) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .frostedGlass(
                                    shape = RoundedCornerShape(16.dp),
                                    containerColor = AppTheme.colors.glassSurface,
                                    borderWidth = 0.85.dp
                                )
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "웹 컨테이너 광고 차단",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = AppTheme.colors.textPrimary
                                )
                                Text(
                                    text = "전체 광고 차단을 켜고 페이지를 새로고침해요",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = AppTheme.colors.textSecondary
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Switch(
                                checked = false,
                                onCheckedChange = { turnOn ->
                                    if (turnOn) {
                                        adBlockManager.setEnabled(true)
                                        resetBlockedAdsCount()
                                        webViewRef?.reload()
                                    }
                                },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Color.White,
                                    checkedTrackColor = AppTheme.colors.accent
                                )
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))
                }
            }
        }
    }

    @Composable
    private fun WebIsolationBlockedScreen(
        profileName: String,
        onClose: () -> Unit
    ) {
        FrostedGlassCanvas(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(horizontal = 28.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    imageVector = Icons.Rounded.GppMaybe,
                    contentDescription = null,
                    tint = AppTheme.colors.danger,
                    modifier = Modifier.size(44.dp)
                )
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = "독립 격리 환경을 사용할 수 없어요",
                    style = MaterialTheme.typography.titleLarge,
                    color = AppTheme.colors.textPrimary
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "'$profileName'의 개인정보가 다른 공간과 섞이지 않도록 실행을 차단했습니다. Play 스토어에서 Android System WebView를 최신 버전으로 업데이트한 뒤 다시 시도해 주세요.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = AppTheme.colors.textSecondary
                )
                Spacer(modifier = Modifier.height(24.dp))
                TossPrimaryButton(
                    text = "창 닫기",
                    onClick = onClose
                )
            }
        }
    }

    @Composable
    private fun WebChromeTopBar(
        modifier: Modifier = Modifier,
        isEditingAddress: Boolean,
        addressField: TextFieldValue,
        onAddressFieldChange: (TextFieldValue) -> Unit,
        addressFocusRequester: FocusRequester,
        onSubmitAddress: () -> Unit,
        onCancelAddressEdit: () -> Unit,
        onStartAddressEdit: () -> Unit,
        accentColorHex: Long,
        displayHost: String,
        isAdBlockActiveOnSite: Boolean,
        onOpenAdBlockSheet: () -> Unit,
        loading: Boolean,
        onReload: () -> Unit
    ) {
        Row(
            modifier = modifier
                .fillMaxWidth()
                .height(AddressBarHeight)
                .clipToBounds()
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                Spacer(
                    Modifier.fillMaxWidth().height(32.dp)
                        .frostedGlass(
                            shape = RoundedCornerShape(11.dp),
                            containerColor = AppTheme.colors.glassSurfaceElevated
                        )
                )
                Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                    if (isEditingAddress) {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = "주소 또는 검색",
                            tint = AppTheme.colors.textTertiary,
                            modifier = Modifier.padding(start = 14.dp).size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        BasicTextField(
                            value = addressField,
                            onValueChange = onAddressFieldChange,
                            modifier = Modifier
                                .weight(1f)
                                .focusRequester(addressFocusRequester),
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyLarge.copy(
                                color = AppTheme.colors.textPrimary
                            ),
                            cursorBrush = SolidColor(AppTheme.colors.accent),
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Uri,
                                imeAction = ImeAction.Go
                            ),
                            keyboardActions = KeyboardActions(
                                onGo = { onSubmitAddress() },
                                onSearch = { onSubmitAddress() },
                                onDone = { onSubmitAddress() }
                            ),
                            decorationBox = { innerTextField ->
                                Box(contentAlignment = Alignment.CenterStart) {
                                    if (addressField.text.isEmpty()) {
                                        Text(
                                            text = "주소 입력 또는 검색",
                                            style = MaterialTheme.typography.bodyLarge,
                                            color = AppTheme.colors.textTertiary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    innerTextField()
                                }
                            }
                        )
                        if (addressField.text.isNotEmpty()) {
                            IconButton(
                                onClick = { onAddressFieldChange(TextFieldValue("")) },
                                modifier = Modifier.width(48.dp).height(AddressBarHeight)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "입력 지우기",
                                    tint = AppTheme.colors.textTertiary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    } else {
                        IconButton(onClick = onOpenAdBlockSheet, modifier = Modifier.size(48.dp)) {
                            Icon(
                                imageVector = if (isAdBlockActiveOnSite) Icons.Rounded.GppGood else Icons.Rounded.GppMaybe,
                                contentDescription = "광고 차단 설정",
                                tint = if (isAdBlockActiveOnSite) AppTheme.colors.accent else AppTheme.colors.textSecondary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Row(
                            modifier = Modifier.weight(1f).height(AddressBarHeight)
                                .clickable(onClickLabel = "주소 입력 또는 검색", onClick = onStartAddressEdit),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(Modifier.size(6.dp).clip(CircleShape).background(Color(accentColorHex)))
                            Spacer(Modifier.width(6.dp))
                            androidx.compose.runtime.key(displayHost) {
                                Text(
                                    text = displayHost,
                                    style = MaterialTheme.typography.labelMedium.copy(fontSize = 14.sp),
                                    color = AppTheme.colors.textPrimary,
                                    maxLines = 1,
                                    modifier = Modifier.horizontalScroll(rememberScrollState(), reverseScrolling = true)
                                )
                            }
                        }
                        IconButton(onClick = onReload, modifier = Modifier.size(48.dp)) {
                            Icon(
                                imageVector = if (loading) Icons.Rounded.Close else Icons.Rounded.Refresh,
                                contentDescription = if (loading) "불러오기 중지" else "새로고침",
                                tint = AppTheme.colors.textPrimary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
            if (isEditingAddress) {
                Spacer(modifier = Modifier.width(4.dp))
                TextButton(
                    onClick = onCancelAddressEdit,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "취소",
                        style = MaterialTheme.typography.labelLarge,
                        color = AppTheme.colors.accent
                    )
                }
            }
        }
    }

    @Composable
    private fun WebChromeBottomBar(
        modifier: Modifier = Modifier,
        canGoBack: Boolean,
        canGoForward: Boolean,
        onHome: () -> Unit,
        onSearch: () -> Unit,
        onOpenMore: () -> Unit,
        onBack: () -> Unit,
        onForward: () -> Unit
    ) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .height(NavigationBarHeight)
                .clipToBounds()
        ) {
            TossHairlineDivider()
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onBack,
                    enabled = canGoBack,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "뒤로",
                        tint = if (canGoBack) AppTheme.colors.textPrimary else AppTheme.colors.textTertiary.copy(alpha = 0.4f),
                        modifier = Modifier.size(20.dp)
                    )
                }
                IconButton(
                    onClick = onForward,
                    enabled = canGoForward,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                        contentDescription = "앞으로",
                        tint = if (canGoForward) AppTheme.colors.textPrimary else AppTheme.colors.textTertiary.copy(alpha = 0.4f),
                        modifier = Modifier.size(20.dp)
                    )
                }
                IconButton(
                    onClick = onHome,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Home,
                        contentDescription = "프로필 홈으로 이동",
                        tint = AppTheme.colors.textPrimary,
                        modifier = Modifier.size(21.dp)
                    )
                }
                IconButton(
                    onClick = onSearch,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = "주소 입력 또는 검색",
                        tint = AppTheme.colors.textPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                }
                IconButton(
                    onClick = onOpenMore,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MoreHoriz,
                        contentDescription = "더보기",
                        tint = AppTheme.colors.textSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }

    @Composable
    private fun WebLoadingProgressBar(
        isLoading: () -> Boolean,
        progress: () -> Float,
        showIdleDivider: Boolean = true
    ) {
        val currentProgress = progress()
        if (isLoading() && currentProgress < 1f) {
            LinearProgressIndicator(
                progress = { currentProgress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp),
                color = AppTheme.colors.accent,
                trackColor = Color.Transparent
            )
        } else if (showIdleDivider) {
            TossHairlineDivider()
        }
    }

    private fun extractNativeHistory(
        history: android.webkit.WebBackForwardList?
    ): Pair<List<String>, Int> {
        if (history == null || history.size <= 0) return emptyList<String>() to -1
        val rawUrls = ArrayList<String>(history.size)
        for (i in 0 until history.size) {
            rawUrls.add(history.getItemAtIndex(i)?.url.orEmpty())
        }
        val fallbackUrl = history.currentItem?.url
            ?.takeIf { isAllowedWebUrl(it) && !WebNavigationStateStore.isTransientInterstitialUrl(it) }
            ?: return emptyList<String>() to -1
        return WebNavigationStateStore.sanitizeHistory(
            urls = rawUrls,
            currentIndex = history.currentIndex,
            fallbackLastUrl = fallbackUrl
        )
    }

    private fun extractNativeSlice(webView: WebView, fromCurrentToEnd: Boolean): List<String> {
        val history = runCatching { webView.copyBackForwardList() }.getOrNull() ?: return emptyList()
        val (urls, currentIndex) = extractNativeHistory(history)
        if (urls.isEmpty() || currentIndex !in urls.indices) {
            val current = webView.url?.takeIf {
                isAllowedWebUrl(it) && !WebNavigationStateStore.isTransientInterstitialUrl(it)
            }
            return if (current != null) listOf(current) else emptyList()
        }
        return if (fromCurrentToEnd) {
            urls.subList(currentIndex, urls.size)
        } else {
            urls.subList(0, currentIndex + 1)
        }
    }

    private fun findPreviousNonInterstitialIndex(webView: WebView?): Int {
        val history = runCatching { webView?.copyBackForwardList() }.getOrNull() ?: return -1
        val currentIdx = history.currentIndex
        if (currentIdx <= 0) return -1
        var targetIdx = currentIdx - 1
        while (targetIdx >= 0 &&
            WebNavigationStateStore.isTransientInterstitialUrl(history.getItemAtIndex(targetIdx)?.url)
        ) {
            targetIdx--
        }
        return targetIdx
    }

    private fun hasEffectiveBackHistory(webView: WebView?): Boolean {
        if (!pendingClearHistoryAfterFallback && findPreviousNonInterstitialIndex(webView) >= 0) {
            return true
        }
        return historyFallbackNavigator.canGoBack()
    }

    private fun hasEffectiveForwardHistory(webView: WebView?): Boolean {
        if (!pendingClearHistoryAfterFallback && webView?.canGoForward() == true) {
            return true
        }
        return historyFallbackNavigator.canGoForward()
    }

    private fun navigateBackSkippingInterstitial(webView: WebView?) {
        val view = webView ?: return
        isAwaitingInitialScrollRestore = false
        if (!pendingClearHistoryAfterFallback) {
            val history = runCatching { view.copyBackForwardList() }.getOrNull()
            val currentIdx = history?.currentIndex ?: -1
            val targetIdx = findPreviousNonInterstitialIndex(view)
            if (targetIdx >= 0 && currentIdx > targetIdx) {
                val steps = targetIdx - currentIdx
                if (view.canGoBackOrForward(steps)) {
                    pendingNativeHistoryStep = true
                    view.goBackOrForward(steps)
                    return
                }
            }
        }
        if (historyFallbackNavigator.canGoBack()) {
            val nativeCurrentAndForward = if (pendingClearHistoryAfterFallback) {
                listOfNotNull(latestVisitedUrl)
            } else {
                extractNativeSlice(view, fromCurrentToEnd = true)
            }
            val prevUrl = historyFallbackNavigator.stepBackFromNativeStart(nativeCurrentAndForward)
            if (prevUrl != null) {
                isNavigatingViaFallback = true
                pendingClearHistoryAfterFallback = true
                latestVisitedUrl = prevUrl
                view.loadUrl(prevUrl)
            }
            return
        }
        if (!pendingClearHistoryAfterFallback && view.canGoBack()) {
            pendingNativeHistoryStep = true
            view.goBack()
        }
    }

    private fun navigateForward(webView: WebView?) {
        val view = webView ?: return
        isAwaitingInitialScrollRestore = false
        if (!pendingClearHistoryAfterFallback && view.canGoForward()) {
            pendingNativeHistoryStep = true
            view.goForward()
            return
        }
        if (historyFallbackNavigator.canGoForward()) {
            val nativeBackAndCurrent = if (pendingClearHistoryAfterFallback) {
                listOfNotNull(latestVisitedUrl)
            } else {
                extractNativeSlice(view, fromCurrentToEnd = false)
            }
            val nextUrl = historyFallbackNavigator.stepForwardFromNativeEnd(nativeBackAndCurrent)
            if (nextUrl != null) {
                isNavigatingViaFallback = true
                pendingClearHistoryAfterFallback = true
                latestVisitedUrl = nextUrl
                view.loadUrl(nextUrl)
            }
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun configureChromeWebSettings(webView: WebView, desktopMode: Boolean) {
        webView.setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, true)
        webView.overScrollMode = View.OVER_SCROLL_IF_CONTENT_SCROLLS
        webView.scrollBarStyle = View.SCROLLBARS_INSIDE_OVERLAY
        webView.isVerticalScrollBarEnabled = true
        webView.importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS
        webView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            allowContentAccess = false
            allowFileAccess = false
            @Suppress("DEPRECATION")
            saveFormData = false
            setGeolocationEnabled(true)
            setSupportMultipleWindows(true)
            javaScriptCanOpenWindowsAutomatically = false
            mediaPlaybackRequiresUserGesture = false
            loadWithOverviewMode = true
            useWideViewPort = true
            setSupportZoom(true)
            builtInZoomControls = true
            displayZoomControls = false
            cacheMode = WebSettings.LOAD_DEFAULT
            safeBrowsingEnabled = true
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
        }
        applyUserAgent(webView, desktopMode)
    }

    private fun attachDownloadListener(webView: WebView, profileKey: String) {
        webView.setDownloadListener { url, userAgent, contentDisposition, mimeType, _ ->
            if (!isAllowedWebUrl(url)) return@setDownloadListener
            val blockDownloads = isHiddenProfileWindow ||
                privacyConfigStore.preferences.value.blockExternalWebDownloads
            if (blockDownloads) {
                val reason = if (isHiddenProfileWindow) {
                    "숨겨진 프로필에서는 시스템 흔적 방지를 위해 외부 다운로드가 차단되어 있어요."
                } else {
                    "설정에서 웹 외부 다운로드가 차단되어 있어요."
                }
                Toast.makeText(this@WebProfileActivity, reason, Toast.LENGTH_SHORT).show()
                return@setDownloadListener
            }
            runCatching {
                val guessed = URLUtil.guessFileName(url, contentDisposition, mimeType)
                val safeFileName = WebChromeCompatHelper.sanitizeDownloadFileName(guessed, url)
                val request = DownloadManager.Request(Uri.parse(url)).apply {
                    if (!mimeType.isNullOrBlank()) setMimeType(mimeType)
                    val cookies = profileManager.getCookieManager(profileKey)?.getCookie(url)
                    if (!cookies.isNullOrBlank()) addRequestHeader("Cookie", cookies)
                    if (!userAgent.isNullOrBlank()) addRequestHeader("User-Agent", userAgent)
                    setTitle(safeFileName)
                    setDescription("MultiClone 웹 다운로드")
                    setNotificationVisibility(
                        DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED
                    )
                    setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, safeFileName)
                }
                val dm = getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
                dm.enqueue(request)
                Toast.makeText(
                    this@WebProfileActivity,
                    "다운로드를 시작합니다: $safeFileName",
                    Toast.LENGTH_SHORT
                ).show()
            }.onFailure { err ->
                Toast.makeText(
                    this@WebProfileActivity,
                    "다운로드 요청 실패: ${err.message}",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    private fun applyUserAgent(webView: WebView, desktopMode: Boolean) {
        webView.settings.userAgentString = if (desktopMode) {
            DESKTOP_USER_AGENT
        } else {
            cachedMobileChromeUserAgent ?: WebChromeCompatHelper.buildMobileChromeUserAgent(
                WebSettings.getDefaultUserAgent(this)
            ).also { cachedMobileChromeUserAgent = it }
        }
    }

    companion object {
        private val AddressBarHeight = 40.dp
        private val NavigationBarHeight = 44.dp
        const val ACTION_OPEN_WEB_PROFILE = "com.multiclone.app.ACTION_OPEN_WEB_PROFILE"
        const val EXTRA_PROFILE_KEY = "extra_profile_key"
        private const val SNAPSHOT_DEBOUNCE_MS = 1200L
        private const val COOKIE_FLUSH_THROTTLE_MS = 5000L

        @Volatile
        private var cachedMobileChromeUserAgent: String? = null

        private const val DESKTOP_USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

        private const val BLANK_PAGE_CHECK_JS =
            "(function(){try{if(!document.body)return 'BLANK';" +
                "var txt=(document.body.innerText||'').replace(/\\s+/g,'');" +
                "if(txt.length>0)return 'CONTENT';" +
                "var nodes=document.body.querySelectorAll('video,audio,img,canvas,svg,iframe,form,input,button');" +
                "for(var i=0;i<nodes.length;i++){var r=nodes[i].getBoundingClientRect();" +
                "if(r.width>=16&&r.height>=16)return 'CONTENT';}" +
                "return 'BLANK';}catch(e){return 'CONTENT';}})();"

        fun isAllowedWebUrl(rawUrl: String): Boolean {
            val trimmed = rawUrl.trim()
            if (trimmed.isEmpty()) return false
            val lower = trimmed.lowercase()
            return lower.startsWith("https://") || lower.startsWith("http://")
        }

        fun createLaunchIntent(context: Context, profile: WebProfile): Intent {
            return Intent(context, WebProfileActivity::class.java).apply {
                action = ACTION_OPEN_WEB_PROFILE
                data = Uri.parse("multiclone://web/${profile.profileKey}")
                putExtra(EXTRA_PROFILE_KEY, profile.profileKey)
                addFlags(Intent.FLAG_ACTIVITY_NEW_DOCUMENT)
                addFlags(Intent.FLAG_ACTIVITY_MULTIPLE_TASK)
                if (profile.isHidden) {
                    addFlags(Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS)
                }
            }
        }
    }
}
