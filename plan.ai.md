# 작업 계획: Play 연령 신호 최소 대응 (13세 미만 Analytics 차단)

## 개요
- 목표: 캘리포니아 AB 1043(2027-01-01 시행)과 브라질 디지털 ECA에 대비한다. 앱을 실행할 때 Play Age Signals API로 연령 신호를 요청하고, 13세 미만으로 확인된 사용자는 Firebase Analytics 수집을 끈다.
- 범위
  - 포함: Age Signals SDK 연동, 결과를 DataStore에 저장·재사용, Analytics 수집 on/off 제어, 판정 로직 단위 테스트
  - 제외: 연령에 따른 기능·콘텐츠 제한, Crashlytics 차단, 개인정보처리방침 문구 수정, 13~17세 별도 처리
- 영향 범위
  - `gradle/libs.versions.toml`, `app/build.gradle.kts`
  - `core/datastore` (`UserPreferencesLocalSource`(Impl))
  - `domain` (`UserPreferenceRepository`, `usecase/preference/`)
  - `data` (`UserPreferenceRepositoryImpl`)
  - `app` (`AppApplication`, `MainActivity`, 새 `agesignals/` 패키지, `di/UseCaseModule`)
  - DB 스키마 변경 없음, UI 변경 없음 (Google Play가 띄우는 공유 프롬프트만 새로 노출될 수 있음)

## 결정 사항
- [확정] 결과 저장: DataStore에 `is_child_user`(Boolean, 기본 false)를 저장한다. 앱을 시작하면 저장값으로 바로 Analytics를 설정하고, 비동기로 받은 새 결과로 DataStore를 갱신한다. Analytics는 이 Flow를 구독해 자동으로 반영한다.
  - 첫 실행 때 결과가 오기 전 수백 ms 동안 수집되는 이벤트(first_open 등)는 허용한다.
- [확정] 확인 주기: 콜드 스타트마다 1회. 프로세스 단위 플래그로 중복 호출을 막아, 화면 회전이나 알림으로 Activity가 다시 생성돼도 재호출하지 않는다.
- [확정] 규제 지역 판정: 먼저 `getApplicableAgeFeatures()`를 호출한다. 결과에 `MANDATORY_SHARING`이 없으면 `requestAgeSignalsAccess()`를 호출하지 않는다.
  - 규제 지역 밖 사용자에게는 Play 공유 프롬프트가 뜨지 않는다.
  - 이 경우 저장값을 false로 갱신한다. 지역이 바뀐 사용자를 해제하기 위해서다.
- [확정] 13세 미만 기준: `ageUpper != null && ageUpper < 13`. 연령대가 0–12이면 `ageUpper` = 12다.
- [확정] 불확실한 경우(NOT_SHARED, VERIFICATION_REQUIRED, API 오류): Analytics를 끄지 않는다. 다만 저장값을 덮어쓰지 않고 유지한다.
  - 이유: 이전에 아동으로 확인된 사용자가 네트워크 오류 한 번으로 다시 수집 대상이 되면 안 된다.
  - 저장값이 없으면 기본 false라서 결과적으로 "켠다"와 같다.
- [확정] 오류 처리: 재시도하지 않는다. 다음 콜드 스타트에 다시 확인한다. 오류는 `Timber.w`로만 남긴다. `Timber.e`는 Crashlytics로 보고되므로 쓰지 않는다.
  - 디버그나 사이드로드 설치에서는 APP_NOT_OWNED가 정상적으로 나오기 때문이다.
- [확정] Crashlytics: 그대로 유지한다. COPPA 내부 운영 예외에 해당한다고 본다. 현재 사용자 ID나 개인정보를 넣지 않으며(`setCustomKey("log_priority")`만 사용), Analytics가 꺼지면 breadcrumbs도 자연히 빠진다.
- [확정] DEBUG 빌드: 지금처럼 Analytics 항상 off. 최종 값은 `!DEBUG && !isChild`.
- [확정] 연령 데이터 사용 범위: 판정 결과 Boolean만 저장한다. 연령대 값은 저장하지 않고 Analytics·로그로도 보내지 않는다. Play 약관상 분석·마케팅에 쓸 수 없기 때문이다.
- [확정] SDK 버전: `com.google.android.play:age-signals` 최신 버전(조사 시점 0.0.6, 베타). 착수할 때 릴리스 노트에서 다시 확인한다.
- [확정] 레이어 구성: 앱 모듈은 datastore에 직접 의존하지 않으므로 기존 흐름(UseCase → Repository → DataStore)을 따른다. Age Signals SDK 호출은 Activity가 필요한 플랫폼 코드라 `app` 모듈에 둔다.

## 작업 분할
실제 작업은 `token-saver` 스킬 방식으로 진행한다. 메인 세션은 판단과 검증을 맡고, 구현은 Worker 서브 에이전트가 맡는다.

| # | 작업 | 대상 파일/모듈 | 선행 작업 | 병렬 가능 |
|---|------|----------------|-----------|-----------|
| 1 | 아동 여부 저장값 추가 (datastore → data → domain → UseCase) | `core/datastore`, `data`, `domain`, `app/di/UseCaseModule.kt` | - | O (#2와) |
| 2 | Age Signals SDK 의존성 + 판정 로직 + Checker | `libs.versions.toml`, `app/build.gradle.kts`, `app/.../agesignals/` | - | O (#1과) |
| 3 | 앱 시작 시 연결 (Application 구독, MainActivity 호출) | `AppApplication.kt`, `MainActivity.kt` | #1, #2 | X |
| 4 | 판정 로직 단위 테스트 | `app/src/test/.../agesignals/` | #2 | O (#3과) |

### 구현 방식
- **#1**
  - `UserPreferencesLocalSource`에 `isChildUser: Flow<Boolean>`과 `setChildUser(Boolean)`을 추가한다. 키는 `booleanPreferencesKey("is_child_user")`이고, 기존 `observe`/`set`은 String 전용이라 Boolean용 헬퍼를 따로 둔다. 인터페이스 KDoc의 "enum 이름 문자열로 저장" 설명도 함께 고친다.
  - `UserPreferenceRepository`(Impl)에 같은 쌍을 추가한다.
  - `domain/usecase/preference/`에 `GetIsChildUserUseCase`와 `SetIsChildUserUseCase`를 만들고 `UseCaseModule`에 `@Provides`로 등록한다.
- **#2**
  - 의존성 추가: `age-signals`. `kotlinx-coroutines-play-services`가 app에 없으면 함께 추가한다.
  - 판정 로직은 Android 의존 없는 순수 함수로 만든다: `AgeSignalsDecision.next(current: Boolean, outcome: AgeSignalsOutcome): Boolean`.
    - `AgeSignalsOutcome` sealed: `NotRegulated`, `Shared(ageUpper: Int?)`, `Undetermined`
    - `NotRegulated` → false
    - `Shared` → `ageUpper != null && ageUpper < 13`
    - `Undetermined` → current
  - `AgeSignalsChecker`(@Singleton, `AgeSignalsManagerFactory.create(context)`)는 `suspend fun check(activity): AgeSignalsOutcome`를 제공한다. 순서: getApplicableAgeFeatures → (MANDATORY_SHARING이면) requestAgeSignalsAccess(activity) → SHARED이면 checkAgeSignals. 예외는 모두 `Undetermined`로 바꾼다. 프로세스당 1회 실행은 `AtomicBoolean`으로 보장한다.
  - 주석: 규제 지역에서만 공유를 요청하는 이유와 Undetermined일 때 저장값을 유지하는 이유를 적는다.
- **#3**
  - `AppApplication.initFirebase()`에서 `setAnalyticsCollectionEnabled(!DEBUG)` 한 줄을 지운다. 대신 `appScope`에서 `GetIsChildUserUseCase`를 collect해 `setAnalyticsCollectionEnabled(!DEBUG && !isChild)`를 호출한다.
  - `MainActivity.onCreate`에서 `lifecycleScope.launch`로 `checker.check(this)`를 호출하고, 그 결과를 `AgeSignalsDecision.next(현재값, outcome)`에 넣은 값을 `SetIsChildUserUseCase`로 저장한다. 현재값은 `first()`로 읽는다.
  - Hilt 주입: `MainActivity`가 `@AndroidEntryPoint`가 아니면 추가한다.
- **#4**: 아래 단위 테스트 문단대로 `AgeSignalsDecision`만 테스트한다.

### 서브 에이전트 공통 지시
- AGENTS.md 컨벤션을 따른다. 주석은 `code-comment-style` 스킬을 따른다.
- 맡은 작업의 파일만 수정하고, 커밋하지 않는다.
- 연령 값(ageLower/ageUpper)을 로그, Analytics, Crashlytics에 남기지 않는다.
- 검증: `./gradlew assembleDebug`, 테스트가 있으면 해당 모듈의 `test`.
- 보고: 바꾼 파일 목록, 빌드·테스트 결과, 계획과 달라진 점.

## 단위 테스트
`AgeSignalsDecision.next` 한 곳만 테스트한다. 아동 데이터 수집 여부가 갈리는 핵심 분기라서다. SDK 래퍼와 DataStore 저장은 단순 위임이라 테스트하지 않는다.
- 규제 지역 아님 → 이전 값이 true여도 false
- SHARED + ageUpper 12 → true / ageUpper 15 → false / ageUpper null(18+) → false
- Undetermined → 이전 값 유지 (true → true, false → false)

## 완료 기준
- [x] 빌드 성공 — 확인 방법: `./gradlew assembleDebug`
- [x] 판정 로직 테스트 통과 — 확인 방법: `./gradlew :app:testDebugUnitTest`
- [x] 기존 테스트 회귀 없음 — 확인 방법: `./gradlew test`
- [x] Analytics 수집이 `!DEBUG && !isChild`로만 정해짐 — 확인 방법: 코드 리뷰(`setAnalyticsCollectionEnabled` 호출부가 구독 한 곳뿐인지 grep)
- [x] 연령 값이 외부로 나가지 않음 — 확인 방법: `ageLower|ageUpper` grep으로 로그·Analytics 호출부가 없는지 확인
- [ ] (수동, 사용자) 실제 동작 — 확인 방법: 내부 테스트 트랙으로 설치해 비규제 지역(한국)에서 프롬프트 없이 정상 실행되는지 확인한다. 규제 지역 동작은 기기로 재현하기 어려워 `FakeAgeSignalsManager` 기반 확인은 범위에서 뺀다.
- [ ] (수동, 사용자) Play Console에서 Age Signals API 사용 설정이 필요한지 확인하고 필요하면 켠다
