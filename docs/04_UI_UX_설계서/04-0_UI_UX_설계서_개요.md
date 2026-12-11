---
title: "UI/UX 설계서 개요"
doc_id: SPEC-UI-04-0
version: "1.0.0"
baseline_commit: "4213f12"
working_tree: "깨끗함(커밋됨)"
updated: "2026-12-11"
status: "활성"
tags:
  - UIUX
  - 개요허브
  - MultiClone
related:
  - "../01_제품요구사항정의서.md"
  - "../02_아키텍처_설계서.md"
  - "04-1_디자인시스템_및_공통레이아웃.md"
  - "04-2_주요화면_상세설계.md"
  - "../08_기능명세서/08-0_기능명세서_개요.md"
---

# 04-0. UI/UX 설계서 개요

## 기준선 메타데이터

| 항목 | 값 |
| --- | --- |
| 문서 ID | `SPEC-UI-04-0` |
| 기준 커밋 | `4213f12` |
| 작업 트리 | `깨끗함(커밋됨)` |
| UI 프레임워크 | Jetpack Compose (Material 3, Compose BOM 2025.02.00) |
| 최종 갱신일 | `2026-12-11` |

---

## 문서 맵

```mermaid
flowchart LR
    PRD["01_제품요구사항정의서"] --> UI0["04-0_UI_UX_설계서_개요"]
    UI0 --> UI1["04-1_디자인시스템_및_공통레이아웃"]
    UI0 --> UI2["04-2_주요화면_상세설계"]
    UI0 --> FT0["08-0_기능명세서_개요"]
```

---

## 화면 인벤토리

| 화면 ID | 화면명 | 진입 경로 | 구현 파일 | 상세 문서 |
| --- | --- | --- | --- | --- |
| `SCR-01` | 통합 홈 대시보드 | 하단 탭 1 (`홈`) | [HomeScreen.kt](../../app/src/main/java/com/multiclone/app/ui/screens/home/HomeScreen.kt) | [04-2_주요화면_상세설계.md](04-2_주요화면_상세설계.md) |
| `SCR-02` | APK 앱 복제 | 하단 탭 2 (`앱 복제`) | [AppCloneScreen.kt](../../app/src/main/java/com/multiclone/app/ui/screens/appclone/AppCloneScreen.kt) | [04-2_주요화면_상세설계.md](04-2_주요화면_상세설계.md) |
| `SCR-03` | 다중 계정 웹 컨테이너 | 하단 탭 3 (`웹 컨테이너`) | [WebContainerScreen.kt](../../app/src/main/java/com/multiclone/app/ui/screens/webcontainer/WebContainerScreen.kt) | [04-2_주요화면_상세설계.md](04-2_주요화면_상세설계.md) |
| `SCR-04` | 독립 웹 프로필 실행창 | 프로필 카드 열기 / 홈 바로가기 | [WebProfileActivity.kt](../../app/src/main/java/com/multiclone/app/ui/screens/webcontainer/WebProfileActivity.kt) | [04-2_주요화면_상세설계.md](04-2_주요화면_상세설계.md) |
| `SCR-05` | 환경 점검 및 설정 | 하단 탭 4 (`설정`) | [SettingsScreen.kt](../../app/src/main/java/com/multiclone/app/ui/screens/settings/SettingsScreen.kt) | [04-2_주요화면_상세설계.md](04-2_주요화면_상세설계.md) |

---

## 개정 이력

| 버전 | 일자 | 변경 요약 |
| --- | --- | --- |
| `1.0.0` | `2026-12-11` | 초기 4탭 Compose 구조 및 독립 `WebProfileActivity` UI 설계 작성 |

---

개요 | [다음: 04-1 디자인시스템 및 공통레이아웃 →](04-1_디자인시스템_및_공통레이아웃.md)
