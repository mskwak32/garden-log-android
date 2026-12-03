# 작업 계획: PDF 내보내기 개선

노션 티켓: [pdf 내보내기 개선](https://app.notion.com/p/4266e29b97d580a1baa0f12c41573de3)

## 개요
- 목표: 일기 PDF의 날짜 줄을 깔끔하게 다듬고, 물주기 기록 출력 여부를 사용자가 고를 수 있게 한다.
  1. 날짜 밑 가로 구분선 제거
  2. 물주기 표시를 오른쪽 끝에서 날짜(요일) 옆으로 옮기고 간격을 띄움
  3. 내보내기 화면에 "물주기 기록 포함" 체크박스 추가 (기본 체크). 해제하면 물주기 표시를 빼고, 물주기만 있는 날은 출력하지 않음
  4. 하루 블록 사이 간격을 조금 넓힘
- 범위: 포함 - PDF 일기 페이지 레이아웃, 내보내기 화면 체크박스, 물주기 필터링 / 제외 - 표지(첫 페이지) 레이아웃, 파일명, 이미지 배치
- 영향 범위:
  - `core/pdf/.../source_impl/PdfDataSourceImpl.kt` (레이아웃)
  - `domain/.../usecase/export/GetDiaryExportDaysUseCase.kt` (+ 테스트)
  - `feature/plant/.../diary_export/` State·ViewModel·Screen
  - `feature/plant/src/main/res/values{,-en,-ja}/strings.xml`
  - DB·DataStore·마이그레이션 변경 없음

## 결정 사항
- [확정] 물주기 필터 위치: `GetDiaryExportDaysUseCase`에 `includeWatering: Boolean` 파라미터 추가. false면 물주기 날짜를 합치지 않고 `hasWateringRecord = false`. 도메인 단위 테스트로 검증 가능하고 PDF 모듈은 받은 데이터만 그린다.
- [확정] 물주기만 있는 기간 + 체크 해제: 결과가 비므로 기존 `ShowNoRecordInRange` 스낵바를 그대로 띄운다.
- [확정] 표지의 "기록 기간": 필터링된 날짜 목록 기준 min/max (기존 코드 그대로라 자동 반영).
- [확정] 내보내기 화면의 날짜 선택 기본 범위(`recordDateRange`): 체크 여부와 무관하게 지금처럼 물주기 포함 전체 범위 유지.
- [확정] 문자열 키: `diary_export_include_watering` — ko "물주기 기록 포함" / en "Include watering records" / ja "水やり記録を含める"
- [확정] 날짜 옆 물주기 표시 형태: 기존 알약 칩(하늘색 배경 + 물방울 + "물주기") 그대로, 위치만 요일 오른쪽으로.
- [확정] 날짜 블록 간격: `DAY_SPACING` 26pt → 34pt.
- [확정] 체크박스 상태 저장: 하지 않음. 화면을 열 때마다 체크된 상태로 시작(첫 페이지 체크박스와 같은 방식).
- [확정] UI: 목업 컨펌됨 ("물주기 기록 포함" 체크박스를 첫 페이지 체크박스 바로 아래에 같은 모양으로 추가)

## 작업 분할
실제 작업은 `token-saver` 방식으로 진행한다(메인 세션은 판단·검증, 구현은 Worker 서브 에이전트).

| # | 작업 | 대상 파일/모듈 | 선행 작업 | 병렬 가능 |
|---|------|----------------|-----------|-----------|
| 1 | PDF 날짜 줄 레이아웃 변경 | core/pdf `PdfDataSourceImpl.kt` | - | O |
| 2 | UseCase 물주기 필터 + 테스트 | domain `GetDiaryExportDaysUseCase(Test).kt` | - | O |
| 3 | 체크박스 UI·상태·문자열 | feature/plant `diary_export/*`, strings 3종 | 2 | X (2의 시그니처 필요) |

### 구현 방식
- **#1** `drawDateLine`에서 구분선 그리기 제거, `dateHeadHeight()`를 날짜 글자 높이 + 아래 간격으로 바꿔 측정·그리기 일치 유지(`DIVIDER_*` 상수 정리). `drawWaterChip`은 오른쪽 정렬 대신 요일 텍스트 끝 x + 12pt에서 시작하고, 칩의 세로 중앙을 날짜 글자 중앙에 맞춘다. `DAY_SPACING` = 34f. `PageBreak`는 변경 없음.
- **#2** `invoke(plantId, startDate, endDate, includeWatering: Boolean = true)`. false면 `wateringLogRepository` 조회를 건너뛰고 날짜 합집합에서 제외.
- **#3** `DiaryExportState.includeWatering = true`, `OnIncludeWateringChanged` 이벤트, ViewModel이 UseCase 호출 시 전달. Screen은 기존 첫 페이지 체크박스 Row와 같은 형태로 바로 아래에 추가. 문자열 ko/en/ja 3종 추가.

### 서브 에이전트 공통 지시
- AGENTS.md 규칙 준수: 문자열 하드코딩 금지(3개 언어), 주석은 짧은 한국어로 필요한 곳만.
- 담당 파일 외 수정 금지. 커밋하지 않는다.
- 검증: 담당 모듈 컴파일(`./gradlew :<module>:compileDebugKotlin` 또는 domain은 `:domain:test`) 후 변경 요약 보고.

## 단위 테스트
- `GetDiaryExportDaysUseCaseTest`에 1건 추가: `includeWatering = false`일 때 물주기만 있는 날은 빠지고, 일기/할일이 있는 날은 `hasWateringRecord = false`로 남는다. (필터 누락 시 PDF에 빈 날짜 블록이 생기는 리스크)
- PDF 레이아웃은 Canvas 렌더링이라 단위 테스트 대상이 아님. `PageBreak` 로직은 변경 없어 기존 테스트로 충분.

## 완료 기준
- [x] 전체 빌드 성공 — 확인: `./gradlew assembleDebug`
- [x] 단위 테스트 통과(신규 1건 포함) — 확인: `./gradlew :domain:test :core:pdf:testDebugUnitTest`
- [x] 문자열 키가 ko/en/ja 3곳에 모두 있음 — 확인: `grep diary_export_include_watering` 결과 3건
- [x] PDF 날짜 밑 구분선 없음, 물주기가 날짜 옆에 표시, 날짜 간 간격 넓어짐 — 확인(수동, 사용자 지시 시): 물주기·일기·할일이 섞인 기간을 내보내 PDF 열람 → 실기기(SM-S931N) 알림테스트B 11/12~11/25 확인
- [x] 체크 해제 시 물주기 표시 없음, 물주기만 있는 날 미출력 — 확인(수동, 사용자 지시 시): 같은 기간을 체크 해제로 내보내 비교 → 물주기만 있던 11/12 제외, 11/25 칩 없이 할일만 출력 확인
