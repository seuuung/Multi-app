# MultiClone AI 에이전트 기준 문서 (AGENTS.md)

## 1. 프로젝트 개요 및 핵심 목표

- **프로젝트명 / 식별자**: MultiClone (`com.multiclone.app`)
- **프로젝트 유형**: Android 모바일 앱 (Kotlin + Jetpack Compose + Room + AndroidX WebKit + apksig)
- **핵심 목표**: Android 14~15 이상 기기에서 개인 사용 및 학습·테스트 목적으로 **동일한 앱 또는 웹 서비스를 3개 이상 독립적으로 사용**할 수 있는 하이브리드 복제 도구 제공
  1. **APK 리패키징 복제 엔진**: 설치된 앱(단일 APK 및 Split APK)을 추출하고 Binary `AndroidManifest.xml`의 패키지명·상대 클래스 경로·Provider Authority·커스텀 권한·앱 이름을 패치한 뒤, ZIP 정렬(4B / 16KB) 및 로컬 RSA 키 기반 v1/v2/v3 서명을 거쳐 `PackageInstaller.Session`으로 설치한다.
  2. **다중 계정 웹 컨테이너**: `AndroidX WebKit`의 `MULTI_PROFILE`(`ProfileStore` + `WebViewCompat.setProfile`) API를 활용해 쿠키·LocalStorage·IndexedDB·캐시가 분리된 웹 프로필을 개수 제한 없이 생성하고, 홈 화면 바로가기 및 독립 최근 앱 창(`WebProfileActivity`)으로 실행한다.

---

## 2. 최우선 준수 규칙

1. **한국어 작성**: 모든 응답, 설계 문서, 변경 이력, 커밋 요약은 한국어로 작성한다(코드 심볼·식별자·CLI 명령·스펙 원문 키워드 제외).
2. **모호 시 선질문**: 요구사항이나 호환성·보안 정책 판단이 모호한 경우 임의로 가정하지 않고 사용자에게 먼저 질문한다.
3. **임의 기능·UI·API 추가 금지**: 사용자 지시나 합의된 계획에 없는 기능, 화면, 외부 API 연동을 임의로 추가하지 않는다.
4. **더미 데이터·시뮬레이션 금지**: 명시적 요청이 없는 한 프로덕션 코드에 더미 데이터나 가짜 성공 시뮬레이션을 넣지 않는다.
5. **과장·단정 표현 금지**: 근거 없는 수치나 단정 표현을 사용하지 않으며, APK 리패키징의 서명 검증·GMS/FCM 한계를 사실대로 안내한다.
6. **설정·상수 분리**: 키스토어 비밀번호 등 민감 값은 하드코딩하지 않고 런타임에 무작위 생성해 앱 전용 저장소에 보관한다.
7. **삭제 기능 잔여 정리**: 삭제한 기능이나 폐기된 파일·상수·문서 링크를 남기지 않고 즉시 정리한다.
8. **원인 파악 우선**: 빌드·테스트·설치 오류 발생 시 증상만 우회하지 않고 원인을 확인한 뒤 수정한다.
9. **검증 및 수동 확인 절차 안내**: 코드 변경 후 빌드·단위 테스트 결과를 사실대로 보고하고, 실기기에서 수동 검증할 수 있는 시나리오를 함께 제시한다.

---

## 3. 로컬 환경, 빌드·단위 테스트·실행 명령

- **SDK / JDK 기준**:
  - `compileSdk = 35`, `targetSdk = 35`, `minSdk = 29`
  - JDK 17 소스/타깃 호환 (로컬 실행 JDK 21)
  - Gradle Wrapper `8.14` (`gradlew.bat`), AGP `8.9.1`, Kotlin `2.0.21`, KSP `2.0.21-1.0.28`
- **주요 명령 (Windows PowerShell 기준, 저장소 루트에서 실행)**:
  - 단위 테스트 + 디버그 APK 빌드: `.\gradlew.bat testDebugUnitTest assembleDebug`
  - 단위 테스트 단독 실행: `.\gradlew.bat testDebugUnitTest`
  - 디버그 APK 산출물 위치: `app/build/outputs/apk/debug/app-debug.apk`
  - 연결된 기기에 디버그 설치 (ADB): `.\gradlew.bat installDebug`

---

## 4. 아키텍처 및 핵심 디렉터리·모듈 맵

```text
Multi-app/
├── AGENTS.md
├── README.md
├── .github/workflows/release.yml                # 태그 푸시 기반 서명 APK 릴리스 자동화
├── docs/                                        # Obsidian Vault 루트
│   ├── 01_제품요구사항정의서.md
│   ├── 02_아키텍처_설계서.md
│   ├── 03_APK_리패키징_및_웹컨테이너_기술명세.md
│   ├── 04_UI_UX_설계서/
│   ├── 05_변경이력/
│   ├── 06_GitHub_자동업데이트_및_릴리스_명세.md
│   └── 08_기능명세서/
└── app/src/
    ├── main/
    │   ├── AndroidManifest.xml
    │   └── java/com/multiclone/app/
    │       ├── MultiCloneApplication.kt         # 수동 DI 컨테이너(AppContainer)
    │       ├── MainActivity.kt                  # 4탭 진입점 및 설치 확인 인텐트 라우팅
    │       ├── domain/model/                    # 도메인 모델 및 웹 서비스 프리셋
    │       ├── data/local/                      # Room DB(ClonedAppEntity, WebProfileEntity)
    │       ├── data/repository/                 # 설치 앱 조회, 복제 이력, 웹 프로필 저장소
    │       ├── engine/axml/                     # Binary AXML 파서·StringPool·ManifestPatcher
    │       ├── engine/apk/                      # 호환성 분석, 추출, 정렬 재패키징, v2/v3 서명, 설치
    │       ├── engine/web/                      # WebKit MULTI_PROFILE, 홈 화면 바로가기
    │       ├── engine/update/                   # GitHub 릴리스 확인·비공개 2단계 다운로드·Keystore PAT
    │       ├── engine/workprofile/              # Android 공식 직장 프로필(Work Profile) 관리·실행
    │       └── ui/                              # Compose Theme, ViewModel, 4개 탭 및 WebProfileActivity
    └── test/java/com/multiclone/app/engine/     # AXML 패처 및 APK 재패키징·서명 JUnit 테스트
```

---

## 5. 핵심 동작·성능·보안·호환성 유의사항 (회귀 방지 체크리스트)

1. **AXML StringPool 인덱스 불변성**: `BinaryXmlStringPool`에서 기존 문자열을 제자리 덮어쓰기하면 `ResourceMap` 및 스타일 스팬 인덱스가 깨질 수 있으므로, 새 문자열은 반드시 `appendString()`으로 끝에 추가하고 속성의 인덱스만 갱신한다.
2. **상대 클래스 경로 정규화**: `<manifest package="...">` 변경 시 `.MainActivity` 같은 상대 클래스명을 원본 패키지명 기준 절대 경로로 정규화하지 않으면 실행 시 `ClassNotFoundException`이 발생한다.
3. **복제 앱 표시 이름 기본 정책**: 사용자가 앱 이름을 변경하지 않은 경우 `customAppLabel = null`로 전달해 원본 `<application android:label>` 리소스 참조를 보존한다.
4. **ZIP 정렬 및 서명 규격**: `resources.arsc`는 4바이트, `.so` 라이브러리는 Android 15 16KB 페이지를 고려해 16384바이트 무압축(`STORED`) 정렬을 유지하고, 기존 `META-INF/` 서명 파일을 제거한 뒤 `apksig` v1/v2/v3 서명을 수행한다.
5. **WebView Profile 연결 순서**: `WebProfileActivity`에서 `WebViewCompat.setProfile(webView, profileKey)`는 반드시 최초 `loadUrl()` 호출 이전에 실행해야 하며, 쿠키 설정은 프로필 전용 `Profile.cookieManager`에 적용한다.
6. **권한 및 임시 캐시 관리**: `REQUEST_INSTALL_PACKAGES` 미허용 시 설치 세션을 생성하지 않고 시스템 설정으로 유도하며, 복제 파이프라인 종료 시 `cacheDir/clone_work/<uuid>` 임시 디렉터리를 반드시 정리한다.
7. **비공개 GitHub 릴리스 보안 및 리다이렉트 규격**: 비공개 저장소 PAT와 로컬 APK 서명 키스토어 비밀번호는 모두 `KeystoreSecretBox`(`AndroidKeyStore` AES-256-GCM)로 암호화 저장하고 코드/APK에 하드코딩하지 않는다. APK 다운로드 시 프로덕션에서는 `https://` 스킴을 강제하고 2단계 임시 URL 요청에서 `Authorization` 헤더를 제외하며, 릴리스 에셋 `digest`(`sha256:...`)가 존재할 경우 SHA-256 무결성 검증을 통과해야 한다.
8. **Exported WebProfileActivity 및 평문 통신 차단**: `WebProfileActivity`는 외부 인텐트의 URL·이름을 신뢰하지 않고 `EXTRA_PROFILE_KEY`로 Room DB(`web_profiles`)에 등록된 공식 프로필만 로드한다. `AndroidManifest.xml`은 `usesCleartextTraffic="false"`, WebView는 `MIXED_CONTENT_NEVER_ALLOW`를 유지한다.

---

## 6. 문서화(`docs/`) 및 Git 형상관리 규칙

### 문서화(`docs/`) 및 변경 이력 유지 상세 규칙
1. 모든 신규 문서와 `docs/` 하위 파일명은 한국어로 작성하고, 모든 코드·테스트·문서 참조는 Obsidian·GitHub·IDE 모두에서 동작하는 정확한 상대경로 마크다운 링크(`[표시명](상대경로)`)로 연결한다. (`docs/.obsidian/` 작업 공간 파일은 `.gitignore`의 `.obsidian/` 규칙으로 커밋에서 제외한다.)
2. 기능 추가·수정·삭제 후에는 커밋 전에 관련 설계서(`01`, `02`, `04-*`), 기능명세서 RTM(`08-0` 및 `08-1`~`08-N`), 그리고 `docs/05_변경이력/YYYY-MM-DD.md`를 함께 갱신한다.
3. 삭제한 기능이나 폐기된 파일·상수는 관련 명세와 RTM 및 `related`/푸터 링크에서도 즉시 제거하거나 상태를 정리해 고아 문서나 깨진 링크를 남기지 않는다.
4. `docs/05_변경이력/YYYY-MM-DD.md` 각 항목에는 반드시 **[변경 배경 / 수정 파일 및 동작 / 직접 실행한 빌드·테스트 결과(스위트·건수·미실행 범위) / 사용자 수동 확인 시나리오]** 를 사실대로 기록한다.
5. 과장되거나 단정적인 표현이나 근거 없는 수치를 문서에 적지 않는다.

### Git 커밋 컨벤션 (Conventional Commits)
- `docs:` 문서 생성 및 갱신
- `feat:` 새로운 기능 구현
- `perf:` 처리 속도·응답 시간·렌더링·메모리 등 성능 최적화
- `fix:` 버그 및 예외 처리 수정
- `refactor:` 동작 변경 없는 구조·코드 개선
- `test:` 테스트 코드 추가 및 보완
- `chore:` 빌드 설정·의존성·CI·도구 환경 정비
- 커밋 제목은 `<타입>: <한국어 요약>` 형식으로 작성하며(필요 시 `<타입>(<범위>): <한국어 요약>` 선택 사용), 관련 없는 변경을 하나의 커밋에 섞지 않는다.
- 작업 단위 완료 시 반드시 `.\gradlew.bat testDebugUnitTest assembleDebug` 통과 확인 후 `docs/` 갱신과 함께 커밋한다. (원격 저장소 `push`는 명시적 요청 시에만 수행한다.)
