# MultiClone

Android 14~15 이상 기기에서 개인 사용 및 학습·테스트 목적으로 **같은 앱 또는 웹 서비스를 3개 이상 독립적으로 실행**할 수 있도록 설계된 하이브리드 앱 복제 Android 프로젝트입니다.

---

## 핵심 기능 및 기능 ID (`FT-XX`) 매핑

| 기능 ID | 기능명 | 요약 | 상세 명세 |
| --- | --- | --- | --- |
| `FT-01` | 설치된 앱 탐색 및 필터 | 사용자/시스템 앱 목록 조회, 검색, APK 크기·Split 여부 표시 | [08-1_APK_복제_및_호환성진단.md](docs/08_기능명세서/08-1_APK_복제_및_호환성진단.md) |
| `FT-02` | 복제 전 호환성 사전 진단 | Split APK, GMS/Firebase, 네이티브 라이브러리, 서명 검증 앱 안내 | [08-1_APK_복제_및_호환성진단.md](docs/08_기능명세서/08-1_APK_복제_및_호환성진단.md) |
| `FT-03` | Binary Manifest 패치 및 정렬 재패키징 | 패키지명·상대 클래스·Authority·커스텀 권한·앱 이름 패치 및 4B/16KB 정렬 | [08-1_APK_복제_및_호환성진단.md](docs/08_기능명세서/08-1_APK_복제_및_호환성진단.md) |
| `FT-04` | 로컬 v1/v2/v3 서명 및 Split APK 설치 | 기기별 RSA 키스토어, `apksig` 서명, `PackageInstaller.Session` 설치 | [08-1_APK_복제_및_호환성진단.md](docs/08_기능명세서/08-1_APK_복제_및_호환성진단.md) |
| `FT-05` | 웹 서비스 프리셋 및 커스텀 프로필 생성 | 대표 SNS/업무 웹 프리셋 및 직접 URL 입력으로 다중 계정 프로필 생성 | [08-2_다중계정_웹컨테이너.md](docs/08_기능명세서/08-2_다중계정_웹컨테이너.md) |
| `FT-06` | WebView MULTI_PROFILE 독립 실행 창 | 프로필별 쿠키·스토리지 격리, 최근 앱 독립 창, 모바일/데스크톱 전환 | [08-2_다중계정_웹컨테이너.md](docs/08_기능명세서/08-2_다중계정_웹컨테이너.md) |
| `FT-07` | 홈 화면 바로가기 고정 및 세션 삭제 | Pinned Shortcut 생성 및 프로필 삭제 시 쿠키·스토리지 일괄 제거 | [08-2_다중계정_웹컨테이너.md](docs/08_기능명세서/08-2_다중계정_웹컨테이너.md) |
| `FT-08` | 통합 대시보드 관리 | 복제된 APK 앱·웹 프로필 통합 조회, 실행, 제거, 기록 정리 | [08-3_통합대시보드_및_환경설정.md](docs/08_기능명세서/08-3_통합대시보드_및_환경설정.md) |
| `FT-09` | 설치 권한 및 WebView 엔진 점검 | 알 수 없는 앱 설치 권한 이동, `MULTI_PROFILE` 지원 여부 확인 | [08-3_통합대시보드_및_환경설정.md](docs/08_기능명세서/08-3_통합대시보드_및_환경설정.md) |
| `FT-10` | 로컬 서명 키 관리 및 작업 캐시 정리 | SHA-256 지문 조회, 키 재생성, 임시 복제 캐시 정리 | [08-3_통합대시보드_및_환경설정.md](docs/08_기능명세서/08-3_통합대시보드_및_환경설정.md) |
| `FT-11` | GitHub Releases 자동 업데이트 (비공개 저장소 지원) | 시작 시/수동 최신 릴리스 확인, Keystore 암호화 PAT, 2단계 APK 다운로드·설치 | [08-3_통합대시보드_및_환경설정.md](docs/08_기능명세서/08-3_통합대시보드_및_환경설정.md) |
| `FT-12` | GitHub Actions 태그 기반 자동 릴리스 파이프라인 | `v*.*.*` 태그 푸시 시 단위 테스트·서명 APK 빌드·GitHub Release 자동 발행 | [06_GitHub_자동업데이트_및_릴리스_명세.md](docs/06_GitHub_자동업데이트_및_릴리스_명세.md) |
| `FT-13` | 복제 앱 이름 변경 및 원본 최신 버전 동기화 | 데이터 유지 라벨 덮어쓰기, 원본 최신 버전 자동 감지·동기화 | [08-1_APK_복제_및_호환성진단.md](docs/08_기능명세서/08-1_APK_복제_및_호환성진단.md) |
| `FT-14` | Android 직장 공간(Work Profile / Island 방식) | 직장 공간 생성·삭제, 기존 외부 직장 공간 앱 실행, Play Store/원본 APK 복제 | [08-1_APK_복제_및_호환성진단.md](docs/08_기능명세서/08-1_APK_복제_및_호환성진단.md) |

---

## 기술 스택

| 영역 | 기술 / 라이브러리 | 버전 |
| --- | --- | --- |
| 언어 / 빌드 | Kotlin, Gradle Wrapper, AGP, KSP | Kotlin 2.0.21, Gradle 8.14, AGP 8.9.1 |
| 타깃 SDK | Android SDK | `minSdk 29` / `compileSdk 35` / `targetSdk 35` |
| UI | Jetpack Compose (Material 3), Activity Compose | Compose BOM 2025.02.00 |
| 로컬 저장소 | Room (`room-runtime`, `room-ktx`, `room-compiler`) | 2.6.1 |
| 웹 컨테이너 | AndroidX WebKit (`MULTI_PROFILE`, `ProfileStore`) | 1.12.1 |
| APK 서명 | Google `apksig`, BouncyCastle (`bcpkix`, `bcprov`) | apksig 8.9.1, BC 1.79 |
| 테스트 | JUnit 4, `kotlinx-coroutines-test` | JUnit 4.13.2 |

---

## 디렉터리 맵

```text
Multi-app/
├── AGENTS.md                        # AI 에이전트 개발·검증·문서화 기준
├── README.md                        # 저장소 진입 허브
├── build.gradle.kts / settings.gradle.kts / gradle/libs.versions.toml
├── app/
│   ├── build.gradle.kts
│   └── src/
│       ├── main/java/com/multiclone/app/
│       │   ├── data/                # Room DB, DAO, Repository
│       │   ├── domain/model/        # 도메인 모델 및 웹 프리셋
│       │   ├── engine/axml/         # Binary AndroidManifest.xml 파서·패처
│       │   ├── engine/apk/          # 호환성 분석, 추출, 정렬, 서명, 설치
│       │   ├── engine/web/          # WebView MULTI_PROFILE, 홈 바로가기
│       │   ├── engine/update/       # GitHub 릴리스 조회, 2단계 다운로드, Keystore PAT 저장
│       │   ├── engine/workprofile/  # Android 공식 직장 프로필(Work Profile) 관리·실행
│       │   └── ui/                  # Compose 화면, ViewModel, WebProfileActivity
│       └── test/java/com/multiclone/app/engine/
├── .github/workflows/release.yml    # 태그 기반 서명 Release APK 자동 빌드·발행
└── docs/                            # Obsidian 볼트 호환 한국어 문서 체계
```

---

## 빌드 · 테스트 · 실행 요약

```powershell
# 단위 테스트 및 Debug APK 빌드
.\gradlew.bat testDebugUnitTest assembleDebug

# 연결된 Android 기기에 Debug APK 설치
.\gradlew.bat installDebug
```

- 빌드 결과물: `app/build/outputs/apk/debug/app-debug.apk`
- Obsidian 볼트 사용 시 `docs/` 폴더를 Vault 루트로 열면 모든 상대경로 링크와 그래프 뷰가 동작합니다.

---

## 전체 문서 목차 (`docs/`)

- 규칙 허브: [AGENTS.md](AGENTS.md)
- 제품 요구사항: [docs/01_제품요구사항정의서.md](docs/01_제품요구사항정의서.md)
- 아키텍처 설계: [docs/02_아키텍처_설계서.md](docs/02_아키텍처_설계서.md)
- 핵심 기술 명세: [docs/03_APK_리패키징_및_웹컨테이너_기술명세.md](docs/03_APK_리패키징_및_웹컨테이너_기술명세.md)
- 자동 업데이트·릴리스 명세: [docs/06_GitHub_자동업데이트_및_릴리스_명세.md](docs/06_GitHub_자동업데이트_및_릴리스_명세.md)
- UI/UX 설계서 허브: [docs/04_UI_UX_설계서/04-0_UI_UX_설계서_개요.md](docs/04_UI_UX_설계서/04-0_UI_UX_설계서_개요.md)
- 기능명세서 허브 (RTM): [docs/08_기능명세서/08-0_기능명세서_개요.md](docs/08_기능명세서/08-0_기능명세서_개요.md)
- 일자별 변경 이력: [docs/05_변경이력/2026-12-11.md](docs/05_변경이력/2026-12-11.md)
