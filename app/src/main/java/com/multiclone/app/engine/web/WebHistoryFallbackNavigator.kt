package com.multiclone.app.engine.web

/**
 * Chromium 네이티브 WebView.restoreState(Bundle)가 실패하거나
 * 이전 폴백 세션에서 네이티브 스택 앞·뒤에 분리된 탐색 기록이 남아 있을 때
 * 뒤로/앞으로 탐색을 연속적으로 이어주는 순수 상태 머신입니다.
 *
 * 불변식:
 * 전체 탐색 기록 = backStack(오래된 순) + WebView 네이티브 BackForwardList + forwardStack(역순, top이 다음 페이지)
 */
class WebHistoryFallbackNavigator(
    private val maxSideEntries: Int = DEFAULT_MAX_SIDE_ENTRIES
) {
    /** 오래된 페이지 -> 직전 이전 페이지(last) 순 */
    private val backStack = ArrayDeque<String>()

    /** 가장 먼 미래 페이지 -> 직후 다음 페이지(last) 순 */
    private val forwardStack = ArrayDeque<String>()

    fun clear() {
        backStack.clear()
        forwardStack.clear()
    }

    fun canGoBack(): Boolean = backStack.isNotEmpty()

    fun canGoForward(): Boolean = forwardStack.isNotEmpty()

    /**
     * 네이티브 restoreState()가 실패한 경우, 저장된 전체 히스토리와 현재 인덱스를 기준으로
     * 현재 페이지 앞/뒤 구간을 폴백 스택에 채웁니다.
     */
    fun seedFullFallback(historyUrls: List<String>, currentIndex: Int) {
        clear()
        if (historyUrls.isEmpty() || currentIndex !in historyUrls.indices) return

        val backSlice = historyUrls.subList(0, currentIndex)
        for (url in backSlice.takeLast(maxSideEntries)) {
            appendBackIfValid(url)
        }

        val forwardSlice = historyUrls.subList(currentIndex + 1, historyUrls.size)
            .take(maxSideEntries)
        for (url in forwardSlice.asReversed()) {
            appendForwardIfValid(url)
        }
    }

    /**
     * 네이티브 restoreState()가 성공했을 때, 저장된 통합 히스토리 중 네이티브 스택 앞·뒤에서
     * 누락된 구간이 정확히 일치하는 경우에만 폴백 스택으로 보완합니다.
     */
    fun seedMissingEdges(
        savedHistoryUrls: List<String>,
        savedIndex: Int,
        nativeUrls: List<String>,
        nativeIndex: Int
    ) {
        clear()
        if (savedHistoryUrls.isEmpty() || nativeUrls.isEmpty()) return
        if (savedIndex !in savedHistoryUrls.indices || nativeIndex !in nativeUrls.indices) return

        val startOffset = savedIndex - nativeIndex
        val endOffset = startOffset + nativeUrls.size
        if (startOffset < 0 || endOffset > savedHistoryUrls.size) return

        val matched = savedHistoryUrls.subList(startOffset, endOffset) == nativeUrls
        if (!matched) return

        val missingBack = savedHistoryUrls.subList(0, startOffset)
        for (url in missingBack.takeLast(maxSideEntries)) {
            appendBackIfValid(url)
        }

        val missingForward = savedHistoryUrls.subList(endOffset, savedHistoryUrls.size)
            .take(maxSideEntries)
        for (url in missingForward.asReversed()) {
            appendForwardIfValid(url)
        }
    }

    /**
     * 네이티브 WebView가 더 이상 뒤로 갈 수 없을 때 호출합니다.
     * 현재 네이티브 페이지 및 앞으로 구간([current, ...forward])을 forwardStack에 보존하고
     * 직전 이전 페이지 URL을 꺼내 반환합니다.
     */
    fun stepBackFromNativeStart(nativeCurrentAndForwardUrls: List<String>): String? {
        if (backStack.isEmpty()) return null
        for (url in nativeCurrentAndForwardUrls.asReversed()) {
            appendForwardIfValid(url)
        }
        return backStack.removeLast()
    }

    /**
     * 네이티브 WebView가 더 이상 앞으로 갈 수 없을 때 호출합니다.
     * 현재 네이티브 과거 및 현재 구간([...back, current])을 backStack에 보존하고
     * 직후 다음 페이지 URL을 꺼내 반환합니다.
     */
    fun stepForwardFromNativeEnd(nativeBackAndCurrentUrls: List<String>): String? {
        if (forwardStack.isEmpty()) return null
        for (url in nativeBackAndCurrentUrls) {
            appendBackIfValid(url)
        }
        return forwardStack.removeLast()
    }

    /**
     * 사용자가 폴백 이동이 아닌 새 링크·주소 입력·홈 이동을 수행하면
     * 브라우저 표준 규칙대로 분리되어 있던 앞으로가기 스택을 비웁니다.
     */
    fun onUserNavigatedToNewPage() {
        forwardStack.clear()
    }

    /**
     * 저장용 통합 히스토리([backStack] + [nativeUrls] + [forwardStack reversed])와
     * 전체 기준 현재 인덱스를 계산합니다.
     */
    fun buildMergedHistory(
        nativeUrls: List<String>,
        nativeIndex: Int
    ): Pair<List<String>, Int> {
        val merged = ArrayList<String>(backStack.size + nativeUrls.size + forwardStack.size)
        merged.addAll(backStack)

        val nativeStartIndex = merged.size
        var effectiveNativeIndex = -1
        for (i in nativeUrls.indices) {
            val url = nativeUrls[i]
            if (merged.isNotEmpty() && merged.last() == url && i == 0) {
                if (i == nativeIndex) {
                    effectiveNativeIndex = merged.lastIndex
                }
                continue
            }
            merged.add(url)
            if (i == nativeIndex) {
                effectiveNativeIndex = merged.lastIndex
            }
        }

        if (effectiveNativeIndex < 0 && nativeUrls.isNotEmpty()) {
            effectiveNativeIndex = (nativeStartIndex + nativeIndex).coerceIn(0, merged.lastIndex)
        }

        for (url in forwardStack.asReversed()) {
            if (merged.isNotEmpty() && merged.last() == url) continue
            merged.add(url)
        }

        return merged to effectiveNativeIndex
    }

    internal fun snapshotBackStack(): List<String> = backStack.toList()

    internal fun snapshotForwardStack(): List<String> = forwardStack.reversed()

    private fun appendBackIfValid(url: String) {
        val trimmed = url.trim()
        if (!isValidHistoryUrl(trimmed)) return
        if (backStack.lastOrNull() == trimmed) return
        backStack.addLast(trimmed)
        while (backStack.size > maxSideEntries) {
            backStack.removeFirst()
        }
    }

    private fun appendForwardIfValid(url: String) {
        val trimmed = url.trim()
        if (!isValidHistoryUrl(trimmed)) return
        if (forwardStack.lastOrNull() == trimmed) return
        forwardStack.addLast(trimmed)
        while (forwardStack.size > maxSideEntries) {
            forwardStack.removeFirst()
        }
    }

    private fun isValidHistoryUrl(url: String): Boolean {
        if (url.isEmpty()) return false
        val lower = url.lowercase()
        if (!lower.startsWith("https://") && !lower.startsWith("http://")) return false
        return !WebNavigationStateStore.isTransientInterstitialUrl(url)
    }

    companion object {
        const val DEFAULT_MAX_SIDE_ENTRIES = 50
    }
}
