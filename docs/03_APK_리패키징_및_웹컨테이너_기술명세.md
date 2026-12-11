---
title: "APK 리패키징 및 다중 계정 웹 컨테이너 기술 명세"
doc_id: SPEC-TECH-03
version: "1.0.0"
baseline_commit: "4213f12"
working_tree: "깨끗함(커밋됨)"
updated: "2026-12-11"
status: "활성"
tags:
  - 기술명세
  - AXML
  - APK서명
  - WebView
related:
  - "01_제품요구사항정의서.md"
  - "02_아키텍처_설계서.md"
  - "08_기능명세서/08-1_APK_복제_및_호환성진단.md"
  - "08_기능명세서/08-2_다중계정_웹컨테이너.md"
---

# 03. APK 리패키징 및 다중 계정 웹 컨테이너 기술 명세

## 1. Binary `AndroidManifest.xml` (AXML) 패치 명세

구현 파일:
- [BinaryXmlChunks.kt](../app/src/main/java/com/multiclone/app/engine/axml/BinaryXmlChunks.kt)
- [BinaryXmlStringPool.kt](../app/src/main/java/com/multiclone/app/engine/axml/BinaryXmlStringPool.kt)
- [BinaryXmlEditor.kt](../app/src/main/java/com/multiclone/app/engine/axml/BinaryXmlEditor.kt)
- [ManifestPatcher.kt](../app/src/main/java/com/multiclone/app/engine/axml/ManifestPatcher.kt)

### 1.1 StringPool 보존 규칙
- UTF-8(`STRING_POOL_UTF8_FLAG = 0x100`)과 UTF-16LE 인코딩을 모두 파싱 및 직렬화한다.
- 기존 문자열 인덱스는 `ResourceMapChunk` 및 스타일 스팬과 연동되어 있으므로 기존 슬롯을 수정하지 않고, 신규 문자열을 `appendString()`으로 끝에 추가한다.
- 재직렬화 시 `STRING_POOL_SORTED_FLAG`를 해제하고 문자열 블록 및 전체 청크 크기를 4바이트 경계로 패딩한다.

### 1.2 패치 대상 규칙
| 대상 태그/속성 | 패치 규칙 | 목적 |
| --- | --- | --- |
| `<manifest package="...">` | 대상 패키지명(예: `com.orig.app.mc1`)으로 교체 | 독립 패키지 ID 부여 |
| `<application>`, `<activity>`, `<activity-alias>`, `<service>`, `<receiver>`, `<provider>`의 `android:name` 및 `android:targetActivity` | `.Class` 또는 점 없는 `Class`를 `원본패키지.Class` 절대 경로로 변환 | 패키지명 변경 후 클래스 로딩 오류 방지 |
| `<provider android:authorities="...">` | `;`로 분할 후 원본 패키지 접두사 치환 또는 `.접미사` 부착 | `INSTALL_FAILED_CONFLICTING_PROVIDER` 방지 |
| `<permission>`, `<uses-permission>`, 컴포넌트 `android:permission` | Android/Google 표준 권한 제외, 원본 패키지 접두사 또는 앱 선언 커스텀 권한 치환 | `INSTALL_FAILED_DUPLICATE_PERMISSION` 방지 |
| `<application android:label="...">` | 사용자가 원본과 다른 이름을 입력한 경우에만 `TYPE_STRING`으로 교체 (미변경 시 원본 리소스 참조 유지) | 기본은 원본 이름 유지 + 사용자 변경 지원 |

---

## 2. APK 정렬 재패키징 및 v1/v2/v3 서명 명세

구현 파일:
- [ApkRepackager.kt](../app/src/main/java/com/multiclone/app/engine/apk/ApkRepackager.kt)
- [ApkSignerManager.kt](../app/src/main/java/com/multiclone/app/engine/apk/ApkSignerManager.kt)
- [SplitApkInstaller.kt](../app/src/main/java/com/multiclone/app/engine/apk/SplitApkInstaller.kt)

### 2.1 ZIP 재패키징 및 정렬
- `META-INF/` 직하위 기존 서명 파일(`MANIFEST.MF`, `*.SF`, `*.RSA`, `*.DSA`, `*.EC`, `SIG-*`)을 제거한다.
- `resources.arsc`는 무압축(`STORED`) 4바이트 경계 정렬, `.so` 네이티브 라이브러리는 Android 15 16KB 페이지 크기를 고려해 무압축(`STORED`) 16384바이트 경계로 Extra Field 패딩 정렬을 수행한다.
- `CountingOutputStream`으로 현재 스트림 오프셋을 추적해 Local File Header(`30 + nameLen + extraLen`) 직후 데이터 오프셋이 정렬 배수가 되도록 계산한다.

### 2.2 로컬 키스토어 및 `apksig` 서명
- 최초 실행 시 `filesDir/keystore/multiclone_signer.p12`에 2048-bit RSA 키와 25년 유효 자체 서명 X.509 v3 인증서를 생성한다.
- 키스토어 비밀번호는 최초 생성 시 `SecureRandom` 24바이트 URL-safe Base64 문자열로 생성해 앱 전용 `SharedPreferences`에 저장한다.
- Google `com.android.apksig.ApkSigner`로 v1 + v2 + v3 서명을 모두 활성화해 Android 11~15 설치 요건을 충족한다.

### 2.3 Split APK 일괄 설치
- `PackageInstaller.SessionParams(MODE_FULL_INSTALL)` 세션을 열고 `base.apk`와 모든 `split_*.apk`를 스트리밍한 뒤 단일 커밋으로 설치한다.

---

## 3. 다중 계정 웹 컨테이너 기술 명세

구현 파일:
- [WebProfileManager.kt](../app/src/main/java/com/multiclone/app/engine/web/WebProfileManager.kt)
- [WebShortcutManager.kt](../app/src/main/java/com/multiclone/app/engine/web/WebShortcutManager.kt)
- [WebProfileActivity.kt](../app/src/main/java/com/multiclone/app/ui/screens/webcontainer/WebProfileActivity.kt)

### 3.1 프로필 격리 및 생명주기
- 생성 시 고유 식별자(`mc_web_<16자리 hex>`)를 발급한다.
- `WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)` 확인 후 `ProfileStore.getInstance().getOrCreateProfile(profileKey)` 및 `WebViewCompat.setProfile(webView, profileKey)`를 호출한다.
- 프로필 삭제 시 `profile.cookieManager.removeAllCookies`, `profile.webStorage.deleteAllData()`, `ProfileStore.deleteProfile(profileKey)`를 순차 호출해 잔여 세션 데이터를 제거한다.

### 3.2 독립 최근 앱 창 및 홈 바로가기
- `WebProfileActivity`는 `android:documentLaunchMode="intoExisting"`과 `FLAG_ACTIVITY_NEW_DOCUMENT | FLAG_ACTIVITY_MULTIPLE_TASK`, 고유 `data` URI(`multiclone://web/<profileKey>`)로 실행되어 여러 계정이 최근 앱 목록에서 독립 창으로 전환된다.
- `WebShortcutManager`는 프로필 색상과 이니셜로 아이콘 비트맵을 렌더링해 `ShortcutManagerCompat.requestPinShortcut`으로 홈 화면에 고정한다.

---

## 관련 문서

- [아키텍처 설계서](02_아키텍처_설계서.md)
- [APK 복제 및 호환성 진단 기능명세](08_기능명세서/08-1_APK_복제_및_호환성진단.md)
- [다중 계정 웹 컨테이너 기능명세](08_기능명세서/08-2_다중계정_웹컨테이너.md)
