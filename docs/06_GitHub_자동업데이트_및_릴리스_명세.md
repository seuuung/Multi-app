---
title: "GitHub 자동 업데이트 및 릴리스 파이프라인 명세"
doc_id: SPEC-UPDATE-06
version: "1.0.0"
baseline_commit: "5a78609"
working_tree: "깨끗함(커밋됨)"
updated: "2026-12-11"
status: "활성"
tags:
  - 기술명세
  - 자동업데이트
  - GitHubReleases
  - 비공개저장소
  - GitHubActions
related:
  - "01_제품요구사항정의서.md"
  - "02_아키텍처_설계서.md"
  - "08_기능명세서/08-0_기능명세서_개요.md"
  - "08_기능명세서/08-3_통합대시보드_및_환경설정.md"
  - "05_변경이력/2026-12-11.md"
---

# 06. GitHub 자동 업데이트 및 릴리스 파이프라인 명세

## 1. 공개 · 비공개 저장소 공용 업데이트 프로토콜

구현 파일:
- [GitHubReleaseClient.kt](../app/src/main/java/com/multiclone/app/engine/update/GitHubReleaseClient.kt)
- [ReleaseVersionComparator.kt](../app/src/main/java/com/multiclone/app/engine/update/ReleaseVersionComparator.kt)
- [UpdateConfigStore.kt](../app/src/main/java/com/multiclone/app/engine/update/UpdateConfigStore.kt)
- [AppUpdateManager.kt](../app/src/main/java/com/multiclone/app/engine/update/AppUpdateManager.kt)

### 1.1 최신 릴리스 조회 및 버전 비교
1. `GET https://api.github.com/repos/{owner}/{repo}/releases/latest` 호출
   - 공통 헤더: `Accept: application/vnd.github+json`, `X-GitHub-Api-Version: 2022-11-28`, `User-Agent: MultiClone-Android-Updater`
   - 토큰 설정 시 추가 헤더: `Authorization: Bearer <Fine-grained PAT>`
   - 조건부 요청(`ETag`): `UpdateConfigStore`에 직전 `ETag`와 릴리스 JSON이 캐시되어 있으면 `If-None-Match` 헤더를 전송하며, `304 Not Modified` 응답 시 GitHub Rate Limit 차감 없이 캐시 결과를 재사용한다.
2. **공개 저장소 403/429 Rate Limit 자동 폴백**: 토큰 미등록(공개 저장소 모드)에서 VPN·공용 IP 등으로 API 호출 제한(`403`/`429`)이 발생하면, `https://github.com/{owner}/{repo}/releases/latest` 리다이렉트(`Location: .../releases/tag/<tag>`) 및 `releases/expanded_assets/<tag>` 공개 웹 경로(HTTPS 강제)로 자동 폴백해 APK 다운로드 주소와 표시된 `sha256:` 다이제스트를 조회한다.
3. 응답의 `tag_name`을 `ReleaseVersionComparator.isNewer(remoteVersion, BuildConfig.VERSION_NAME)`으로 시맨틱 버전 비교한다.
4. 응답의 `assets` 중 `.apk` 확장자를 가진 에셋(`release` > `universal` > 기타 순)을 선택한다.

### 1.2 비공개 저장소 2단계 APK 다운로드
비공개 저장소에서는 `browser_download_url` 직접 요청 시 404가 발생하거나 리다이렉트 대상 스토리지(S3)가 `Authorization` 헤더를 거부(400)하므로 아래 2단계 절차를 따른다.

```mermaid
sequenceDiagram
    participant App as MultiClone
    participant API as GitHub Releases API
    participant CDN as 임시 서명 스토리지 (S3)

    App->>API: GET /repos/{owner}/{repo}/releases/assets/{id}<br/>Accept: application/octet-stream<br/>Authorization: Bearer PAT (followRedirects=false)
    API-->>App: 302 Found (Location: 서명된 임시 URL)
    App->>CDN: GET Location URL (Authorization 헤더 제외, HTTPS 강제)
    CDN-->>App: 200 OK (APK 바이너리 스트림)
    App->>App: 파일명 Path Traversal 정규화 + 크기 + ZIP(PK) + SHA-256 digest 검증
    App->>App: SplitApkInstaller로 자기 자신 업데이트 세션 커밋
```

---

## 2. 비공개 저장소 토큰 보안 규약

- **저장 방식**: [UpdateConfigStore.kt](../app/src/main/java/com/multiclone/app/engine/update/UpdateConfigStore.kt)가 `AndroidKeyStore` 내부의 AES-256-GCM 키(`multiclone_github_token_aes_key`)로 토큰을 암호화해 앱 전용 `SharedPreferences`에 저장한다.
- **APK 노출 방지**: 토큰은 코드·`BuildConfig`·Git 저장소에 포함되지 않으며, 설정 화면 UI에도 마스킹된 요약(`ghp_ab••••1234`)만 표시한다.
- **권장 토큰 최소 권한 (GitHub Fine-grained PAT)**:
  - Repository access: `Only select repositories` → `seuuung/Multi-app`
  - Repository permissions: **`Contents: Read-only`** (다른 권한 불필요)

---

## 3. GitHub Actions 자동 릴리스 파이프라인

워크플로우 파일: [release.yml](../.github/workflows/release.yml)

### 3.1 트리거 및 버전 규칙
- `v*.*.*` 태그 푸시(예: `git tag v1.0.1 && git push origin v1.0.1`) 또는 Actions 탭 수동 실행(`workflow_dispatch`).
- 태그에서 `versionName`(`1.0.1`)과 결정적 `versionCode`(`major * 10000 + minor * 100 + patch`, 예: `10001`)를 자동 계산해 `-PversionName`, `-PversionCode`로 Gradle에 주입한다.
- 빌드 전 `./gradlew testDebugUnitTest`를 선행 실행해 테스트 실패 시 릴리스를 차단한다.

### 3.2 필수 GitHub Repository Secrets 및 로컬 서명 연결 (서명 일관성 유지)
Android에서 기존 설치된 앱을 덮어쓰기 업데이트하려면 모든 릴리스 APK가 동일한 키스토어로 서명되어 있어야 한다.
- **로컬 빌드**: Git에서 제외되는 `local.properties`에 `RELEASE_KEYSTORE_PATH`, `RELEASE_KEYSTORE_PASSWORD`, `RELEASE_KEY_ALIAS`, `RELEASE_KEY_PASSWORD`를 입력하면 `app/build.gradle.kts`가 환경변수 미설정 시 자동으로 읽어 `assembleRelease`에 서명한다.
- **CI 빌드(GitHub Actions)**: GitHub 저장소의 **Settings → Secrets and variables → Actions**에 아래 4개 시크릿을 등록해야 한다.

| 시크릿 이름 | 설명 |
| --- | --- |
| `ANDROID_KEYSTORE_BASE64` | 릴리스 `.jks` / `.keystore` 파일을 Base64로 인코딩한 문자열 |
| `ANDROID_KEYSTORE_PASSWORD` | 키스토어 저장소 비밀번호 |
| `ANDROID_KEY_ALIAS` | 서명 키 별칭(Alias) |
| `ANDROID_KEY_PASSWORD` | 서명 키 비밀번호 |

### 3.3 키스토어 생성 및 Base64 변환 명령 예시 (PowerShell)
```powershell
keytool -genkeypair -v -keystore multiclone-release.jks -keyalg RSA -keysize 2048 -validity 10000 -alias multiclone
[Convert]::ToBase64String([IO.File]::ReadAllBytes("multiclone-release.jks")) | Set-Clipboard
```

---

## 관련 문서

- [제품 요구사항 정의서](01_제품요구사항정의서.md)
- [아키텍처 설계서](02_아키텍처_설계서.md)
- [기능명세서 개요 (RTM)](08_기능명세서/08-0_기능명세서_개요.md)
- [통합 대시보드 및 환경 설정 기능명세](08_기능명세서/08-3_통합대시보드_및_환경설정.md)
