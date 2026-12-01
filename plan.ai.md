# 작업 계획: 데이터 백업/복원

## 개요
- 목표: 기기를 바꾸거나 앱을 다시 설치해도 식물·일기·사진·물주기·할일·알람을 잃지 않도록 한다.
  - 설정에서 들어가는 백업 화면을 만들고, 여기서 zip 백업 파일을 내보내고 가져온다(SAF).
  - 클라우드 자동 백업은 끄고, 기기 간 직접 전송(D2D)은 유지한다.
  - D2D나 백업 가져오기로 데이터가 바뀐 뒤에도 알람이 다시 등록되게 한다.
- 범위
  - 포함: 백업 화면, 내보내기/가져오기, 자동 백업 규칙 정리, 알람 재등록 UseCase 분리와 앱 시작 시 재등록(마커), 실행 도중 중단됐을 때 남은 파일 정리
  - 제외: Google Drive API 연동(후속 작업, SAF 선택기에서 드라이브를 고르는 건 지원), 사진 경로를 상대경로로 바꾸는 DB 마이그레이션, 내보낸 PDF(MediaStore) 백업
- 영향 범위
  - `core/database`: DB 빌더 공유, 체크포인트, 지정 경로로 DB 열기, `PictureDao` 경로 갱신 쿼리
  - `core/file`: zip 쓰기/풀기, SAF Uri 스트림
  - `domain`: `BackupRepository`, 백업·알람 UseCase, 모델
  - `data`: `BackupRepositoryImpl`, `PendingRestoreApplier`
  - `app`: `AppApplication`(복원 적용, 알람 재등록 마커), `BootReceiver`, DI, `backup_rules.xml`, `data_extraction_rules.xml`
  - `feature/setting`: 백업 화면(`BackupNavKey`), 설정 항목, 다이얼로그, 문자열(ko/en/ja)
  - `core/common_ui`: 앱 재시작 유틸
  - DB 스키마 변경 없음(Room v10 유지)

## 결정 사항
- [확정] DataStore: 수동 백업과 D2D 모두에서 제외한다. 정렬과 기간 단위 설정은 새 기기에서 기본값으로 시작한다. `is_child_user`가 다른 기기로 넘어가는 문제가 원천적으로 사라진다.
- [확정] 자동 백업 규칙
  - `allowBackup="true"`를 유지한다(`false`면 Android 10~11에서 D2D도 막힘).
  - `data_extraction_rules.xml`(12+): `<cloud-backup>`은 모든 domain을 제외하고, `<device-transfer>`는 `file/datastore/`만 제외한다.
  - `backup_rules.xml`(10~11): 클라우드와 D2D를 구분할 수 없으므로 `file/datastore/`만 제외한다(10~11은 클라우드 백업이 남음).
- [확정] 백업 파일
  - 이름: `gardenlog_backup_yyyyMMdd_HHmm.zip`(ASCII, 이후 Drive API 검색에 그대로 쓸 수 있음). MIME `application/zip`.
  - 구성: `garden.db`(WAL 체크포인트 후 복사), `plantPicture/*.jpg`, `manifest.json`(`formatVersion=1`, `dbVersion`, `appVersionCode`, `createdAt`, `pictureCount`).
  - `manifest.json`은 마지막에 쓴다. 중간에 끊긴 파일은 manifest나 zip 목차가 없어 가져오기에서 "손상된 파일"로 거부된다.
  - 사진은 이미 JPEG라 압축 없이(level 0) 넣고, DB만 압축한다(시간 단축).
- [확정] 버전 호환
  - 백업의 `dbVersion`이 현재보다 높으면 거부하고 "앱을 최신 버전으로 업데이트" 안내를 띄운다.
  - 같거나 낮으면 허용한다. Room 마이그레이션으로 현재 버전까지 올린다.
  - `formatVersion`이 모르는 값이면 거부한다.
- [확정] 가져오기 흐름: 2단계 적용
  1. 준비(앱 실행 중): zip을 `noBackupFilesDir/restore_staging/`에 풀고 검증한다.
     - Zip Slip(`../`, 절대경로) 항목은 거부한다.
     - 전체 크기만큼 남은 공간이 있는지 먼저 확인한다.
     - 풀어 놓은 DB를 Room으로 열어 마이그레이션하고 `PRAGMA integrity_check`를 돌린다.
     - 사진 경로를 현재 기기의 `filesDir/plantPicture/<파일명>`으로 바꾼다.
     - 다 통과하면 `alarm_synced` 마커를 먼저 지운다. 그다음 현재 DB 기준으로 기존 알람을 모두 취소하고, 마지막에 `restore_pending` 마커를 쓴다.
     - `alarm_synced`를 먼저 지우는 이유: 알람을 취소한 직후, `restore_pending`을 쓰기 전에 앱이 죽으면 기존 데이터는 남는데 알람만 사라진다. 마커가 없으면 다음 시작 때 기존 데이터 기준으로 알람이 다시 등록된다.
  2. 적용(재시작 직후, `AppApplication.onCreate`에서 `super.onCreate()` 전, DB를 열기 전): 마커가 있으면 아래를 순서대로 한다.
     - 기존 `garden.db`/`-wal`/`-shm`과 `plantPicture/`를 지운다.
     - 스테이징 파일을 옮긴다.
     - 알림을 모두 닫는다. 옛 plantId를 가진 알림 버튼이 다른 식물에 작동하는 걸 막기 위해서다.
     - 알람 재등록 마커를 지운다.
     - 마지막으로 스테이징 폴더와 `restore_pending`을 지운다.
  - 이렇게 하면 열린 Room 인스턴스 밑에서 파일을 바꾸는 일이 없다.
  - 검증이 끝나기 전에는 기존 데이터를 전혀 건드리지 않는다.
- [확정] 재시작: 준비가 끝나면 "복원이 완료되어 앱을 다시 시작합니다" 다이얼로그를 띄운다. 확인 버튼만 있고, 누르면 런처 Intent(`CLEAR_TASK`)로 앱을 다시 띄운 뒤 프로세스를 종료한다. 다이얼로그 밖을 눌러도 닫히지 않는다.
- [확정] 중단 대비(앱 목록에서 지우기, 강제 중지, OS의 프로세스 종료)
  - 작업은 ViewModel이 아니라 앱 범위(`@ApplicationScope` 또는 repository의 앱 스코프)에서 돌린다. 화면을 나가도 작업은 이어진다. 프로세스가 죽으면 아래 규칙으로 정리한다.
  - 가져오기 준비 중에 죽은 경우: `restore_pending` 마커가 없다. 다음 앱 시작 때 남은 `restore_staging/`을 지우고, 기존 데이터는 그대로다. 사용자는 가져오기를 다시 하면 된다. 알람을 이미 취소한 뒤였다면 `alarm_synced`가 없으므로 기존 데이터 기준으로 다시 등록된다.
  - 마커를 쓴 뒤, 재시작 전에 죽은 경우: 사용자가 이미 확인한 복원이므로 다음 시작 때 그대로 적용한다.
  - 적용 도중 죽은 경우: 적용 단계는 여러 번 실행해도 결과가 같다(옮긴 파일은 건너뜀, 마커는 마지막에 지움). 다음 시작 때 이어서 끝낸다.
  - 내보내기 중에 죽은 경우: SAF 위치에 일부만 쓰인 zip이 남을 수 있다. 프로세스가 죽으면 그 Uri에 대한 권한도 사라져서 앱이 지울 수 없다. 이 파일은 manifest가 없어서 가져오기에서 거부된다. 안내 문구에 "내보내기 중 앱을 종료하면 불완전한 파일이 남을 수 있다"를 넣지는 않는다(드문 경우라 화면만 복잡해짐). 임시 zip은 앱 내부 cache에 만들지 않고 바로 SAF에 쓴다(용량 2배 사용 방지).
- [확정] 진행 표시: 진행률 다이얼로그(파일 수 기준 `n / 전체`, 막대 표시)를 띄우고 취소 버튼은 두지 않는다. 끝날 때까지 뒤로가기와 바깥 터치로 닫히지 않는다. 다이얼로그에 "끝날 때까지 앱을 종료하지 마세요"를 표시한다.
- [확정] 작업 중 화면 이탈
  - 진행 상태(`Idle / Running(n, total) / Done / Failed`)는 ViewModel이 아니라 앱 범위의 저장소(`BackupRepository`의 `StateFlow`)가 들고 있다. 화면이나 ViewModel이 다시 만들어져도 진행 중이면 진행 다이얼로그가, 끝났으면 결과 다이얼로그가 다시 뜬다. 결과는 사용자가 확인을 눌러야 `Idle`로 돌아간다.
  - 뒤로가기: 진행 다이얼로그가 막는다(`BackHandler`, `dismissOnBackPress=false`). 화면을 벗어날 수 없다.
  - 홈으로 나가기: 작업은 앱 범위 코루틴에서 계속 돈다. 돌아오면 그때 상태가 보인다. 가져오기가 백그라운드에서 끝났으면 돌아왔을 때 "다시 시작" 다이얼로그가 뜬다. 다시 시작하지 않고 나중에 앱이 종료돼도 다음 실행 때 복원이 적용된다(`restore_pending`).
- [확정] 백그라운드 실행 보장: 포그라운드 서비스 없이 진행한다. Android 14부터는 백그라운드로 간 앱의 프로세스가 곧 얼려져서(cached app freezer), 작업이 멈췄다가 앱으로 돌아오면 이어진다. 오래 백그라운드에 있으면 OS가 프로세스를 종료할 수도 있다(이 경우 위 "중단 대비" 규칙으로 정리).
  - 이유: 몇 초~수십 초짜리 작업이고, 중단돼도 데이터가 안전하다. 포그라운드 서비스를 쓰면 알림 권한 처리, FGS 타입 선언, Play Console 신고가 추가된다.
  - 예상 시간: 사진은 압축하지 않고 넣으므로 대부분 파일 복사 속도다. 사진 500장(약 150MB) 기준으로 내보내기는 수 초~십수 초, 가져오기는 풀기와 검증까지 십수 초 수준으로 예상한다.
- [확정] 알람 재등록
  - `BootReceiver`의 로직을 `ResetAllAlarmsUseCase`로 옮기고, 세 곳에서 쓴다.
    - `BootReceiver`(재부팅, `MY_PACKAGE_REPLACED`): 동작은 지금과 같다.
    - 앱 시작: `noBackupFilesDir/alarm_synced` 마커가 없을 때만 실행한다.
    - 복원 적용: 마커를 지워서 재시작 시 다시 등록되게 한다.
  - 마커는 재등록이 끝까지 성공하고, 정확한 알람 권한(`canScheduleExactAlarms`)이 있을 때만 만든다. 등록할 알람이 0개여도 만든다.
  - 알람을 모두 취소하는 `CancelAllAlarmsUseCase`도 추가한다(가져오기 준비 단계에서 사용).
- [확정] 권한과 복원
  - 알림 권한(`POST_NOTIFICATIONS`): 알람 등록과 무관하다(알림을 띄울 때만 확인). 재등록 흐름은 바꾸지 않는다.
  - 정확한 알람 권한(`SCHEDULE_EXACT_ALARM`): Android 14+에서는 새로 설치된 앱(D2D, 재설치 후 가져오기 포함)에 기본으로 꺼져 있다. 그러면 DB에는 알람이 켜져 있는데 실제 등록은 조용히 건너뛰어진다.
  - 권한 요청 시점: `alarm_synced` 마커가 없는 첫 실행(D2D·재설치·복원 직후)에서, 켜진 알람이 있고 `canScheduleExactAlarms()`가 false이면 기존 `ExactAlarmPermissionDialog`를 **한 번** 띄운다.
    - 알림 권한 시스템 다이얼로그가 뜨는 경우에는 그 결과가 나온 뒤에 띄운다(두 다이얼로그가 겹치지 않게).
    - 한 번 띄웠다는 표시로 `noBackupFilesDir/exact_alarm_prompted` 파일을 쓴다. 이 파일도 D2D로 옮겨지지 않으므로 새 기기에서는 다시 묻는다.
    - 거부하면 다시 묻지 않는다. 이후에는 지금처럼 알람 스위치를 켤 때 묻는다.
  - 권한이 허용되면 `ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED`를 `BootReceiver`의 intent-filter에 추가해 받고, `ResetAllAlarmsUseCase`를 실행한다(설정에서 나중에 허용한 경우도 포함). 성공하면 `alarm_synced` 마커도 쓴다. 마커 확인·작성은 app 모듈의 작은 헬퍼(`AlarmSyncMarker`) 하나로 모아 앱 시작과 리시버가 같이 쓴다.
  - 권한이 없을 때 시각이 덜 정확한 일반 알람으로 대신 등록하는 방식은 이번 범위에서 제외한다.
- [확정] 사진 경로 보정: 행마다 `File(path).name`을 먼저 쓰고, 그 파일이 없으면 `fileName`으로 복원된 사진 파일을 찾는다. 찾으면 `path`를 새 절대경로로 바꾸고, 못 찾으면 그대로 둔다(현재 앱 동작과 같음).
- [확정] Analytics: 화면 진입에 `ScreenView("backup")`을 남기고, 성공 이벤트 `BackupExport`와 `BackupImport`를 추가한다. 개수나 용량 같은 값은 남기지 않는다.
- [확정] UI: 목업 컨펌됨 (설정에 "백업 및 복원" 항목 추가. 백업 화면은 내보내기 섹션(채워진 버튼)과 가져오기 섹션(errorContainer 경고 박스 + 테두리 버튼). 다이얼로그 4종: 가져오기 확인("삭제하고 가져오기", error 색), 진행률(막대 + n/전체, 버튼 없음), 완료("다시 시작"), 오류("확인"). 라이트·다크 모두 앱 테마 색 사용)

## 작업 분할
실제 작업은 `token-saver` 방식으로 진행한다. 메인 세션은 판단과 검증을 맡고, 구현은 Worker 서브 에이전트가 맡는다.

| # | 작업 | 대상 파일/모듈 | 선행 작업 | 병렬 가능 |
|---|------|----------------|-----------|-----------|
| 1 | DB 파일 접근 API | `core/database` (DatabaseModule, 새 `DatabaseFileSource`, PictureDao) | - | O |
| 2 | zip 아카이브 데이터 소스 | `core/file` (새 `BackupArchiveDataSource`) | - | O |
| 3 | 도메인 모델·인터페이스·UseCase | `domain` | - | O |
| 4 | 자동 백업 규칙 XML | `app/src/main/res/xml/*` | - | O |
| 5 | `BackupRepositoryImpl` + `PendingRestoreApplier` | `data` | 1, 2, 3 | X |
| 6 | 앱 연결: 복원 적용, 알람 마커, BootReceiver, DI | `app` (AppApplication, BootReceiver, di/*) | 3, 5 | O(7과) |
| 7 | 백업 화면 + 설정 진입 + 문자열 + 재시작 유틸 + AGENTS.md | `feature/setting`, `core/common_ui`, `core/analytics`, `AGENTS.md` | 3 (화면은 UseCase 인터페이스만 사용) | O(6과) |
| 8 | 단위 테스트 | `core/file`, `data` 테스트 | 2, 5 | O(6, 7과) |

### 구현 방식
- **#1**
  - `DatabaseModule`의 빌더와 마이그레이션 목록을 `GardenDatabase.build(context, name)` 같은 공용 함수로 뺀다. 그래야 임시 경로의 DB도 같은 마이그레이션으로 열 수 있다.
  - `DatabaseFileSource`가 제공할 것: `checkpoint()`(`PRAGMA wal_checkpoint(TRUNCATE)`), 현재 DB 파일 경로, `openAt(file)`, `integrityCheck(db)`.
  - `PictureDao`에 `updatePath(id, path)`를 추가한다. 스키마는 바뀌지 않는다.
- **#2**
  - `BackupArchiveDataSource`가 제공할 것
    - `write(uri, entries, onProgress)`: `ContentResolver.openOutputStream`, 엔트리마다 압축 레벨 지정
    - `extract(uri, targetDir, onProgress)`: Zip Slip 거부, 정해진 이름(`garden.db`, `plantPicture/`, `manifest.json`)만 허용
    - `size(uri)`: `OpenableColumns.SIZE`
  - `java.util.zip`만 쓴다. manifest JSON은 kotlinx.serialization을 쓴다(core/file에 의존성 추가).
- **#3**
  - `BackupRepository`
    - `export(uri, onProgress)`
    - `prepareRestore(uri, onProgress): RestorePrepareResult`(Success / NewerVersion / Corrupted / NotEnoughSpace)
  - UseCase: `ExportBackupUseCase`, `PrepareRestoreUseCase`(준비 → `CancelAllAlarmsUseCase` → 마커 커밋), `ResetAllAlarmsUseCase`, `CancelAllAlarmsUseCase`, `HasActiveAlarmsUseCase`(켜진 물주기·할일 알람이 하나라도 있는지)
  - 알람 ID 조회는 기존 `PlantRepository.getPlantIdsWithAlarmActivation()`과 `PlantTaskRepository.getActiveAlarmTaskIds()`를 재사용하고, 전체 ID가 필요하면 추가한다.
  - Uri는 domain에서 `String`으로 다룬다(기존 `ExportRepository`와 같은 관례).
- **#4**: 결정 사항대로 두 XML을 작성한다. Manifest는 바꾸지 않는다.
- **#5**
  - `BackupRepositoryImpl`
    - 내보내기: 체크포인트 → zip(DB, 사진, manifest 순서)
    - 준비: 공간 확인 → 스테이징에 풀기 → manifest 검증 → `openAt`로 열어 마이그레이션, 무결성 확인, 경로 보정 → 닫기
    - 실패하면 스테이징을 지운다.
  - `PendingRestoreApplier`: Hilt 없이 `Context`만 받는 일반 클래스다. `applyIfPending()`과 `cleanUpStaleStaging()`을 제공하고, 여러 번 실행해도 결과가 같다.
  - 앱 범위 CoroutineScope를 쓴다. 기존에 없으면 `data`에 `@ApplicationScope` 한정자를 둔다.
- **#6**
  - `AppApplication`: `super.onCreate()` 전에 `PendingRestoreApplier(this).applyIfPending()`를 부른다. 이후 앱 스코프에서 `alarm_synced` 마커를 확인하고 `ResetAllAlarmsUseCase`를 실행한다.
  - `BootReceiver`는 UseCase 하나만 호출하도록 바꾼다. Manifest의 intent-filter에 `SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED`를 추가한다.
  - `MainScreen`의 권한 흐름: 알림 권한 요청이 끝난 뒤(또는 요청할 필요가 없으면 바로) "마커 없음 + 켜진 알람 있음 + 정확한 알람 권한 없음 + `exact_alarm_prompted` 없음"이면 `ExactAlarmPermissionDialog`를 띄우고 `exact_alarm_prompted`를 쓴다. 켜진 알람이 있는지는 `HasActiveAlarmsUseCase`(#3에 추가)로 확인한다.
  - `UseCaseModule`에 새 UseCase를 `@Provides`로 등록하고, `data/di/RepositoryModule`에 바인딩을 추가한다(바인딩은 #5에서).
- **#7**
  - `BackupNavKey`(data object), `BackupScreen`/`BackupState`/`BackupViewModel`(BaseViewModel), `BackupDialog.kt`(가져오기 확인, 진행률, 복원 완료→재시작, 오류)
  - SAF는 `rememberLauncherForActivityResult(CreateDocument("application/zip"))`와 `OpenDocument(arrayOf("application/zip", "application/octet-stream"))`를 쓴다.
  - 설정 화면의 "내보낸 일기" 아래에 "백업 및 복원" 항목을 추가하고, `SettingNavGraph`에 entry를 추가한다.
  - 문자열은 ko/en/ja 세 벌을 만든다.
  - 재시작 유틸 `restartApp(context)`는 `core/common_ui`에 둔다.
  - AGENTS.md의 Screens 목록에 `Setting → Backup`을 추가한다.
- **#8**: 아래 "단위 테스트" 참고.

### 서브 에이전트 공통 지시
- AGENTS.md 규칙을 따른다: TopBar는 `private fun TopBar`, 다이얼로그는 `*Dialog.kt`, 문자열은 하드코딩하지 않는다, Preview는 `GardenLogTheme`.
- 주석은 `code-comment-style` 스킬(간결한 한국어)을 따르고, 흐름이 자명하지 않은 곳(2단계 적용, 마커 조건)에만 단다.
- 담당 파일 밖은 수정하지 않는다. 필요하면 보고하고 멈춘다.
- 검증: 담당 모듈 `./gradlew :<module>:compileDebugKotlin`, 테스트가 있으면 `./gradlew :<module>:test`.
- `publish*`/`promote*` 태스크는 절대 실행하지 않는다. 커밋하지 않는다.
- 보고: 바꾼 파일 목록, 설계에서 벗어난 점, 남은 이슈.

## 단위 테스트
- `core/file` — `BackupArchiveDataSource.extract`: `../`나 절대경로 엔트리, 허용되지 않은 엔트리가 있는 zip을 거부하고 대상 폴더 밖에 파일을 만들지 않는지 확인한다. 보안 리스크라서 넣는다.
- `data` (Robolectric + 실제 Room 파일)
  - 내보내기 → 준비 → 적용 왕복: 식물·일기·사진 행과 사진 파일이 그대로 복원되는지 확인한다. 핵심 동작 검증이다.
  - 준비 실패(잘린 zip, manifest 없음, 더 높은 `dbVersion`): 기존 DB와 사진이 그대로이고, `restore_pending`과 스테이징이 남지 않는지 확인한다. "손상된 파일이어도 기존 데이터 유지" 완료 조건을 검증한다.
  - 사진 경로 보정: 다른 사용자 경로(`/data/user/10/...`)와 `file://` 형식을 새 경로로 바꾸는지 확인한다.
  - `PendingRestoreApplier`: 적용을 중간까지만 한 상태에서 다시 실행해도 결과가 같은지, 마커 없이 스테이징만 남았을 때 정리되는지 확인한다. 강제 종료에 대비한 부분이다.
- 넣지 않는 것: UseCase 단순 위임, ViewModel 상태 전환, `ResetAllAlarmsUseCase` 루프(기존 UseCase 호출만 함), XML 규칙(OS 동작이라 단위 테스트 불가).

## 완료 기준
- [x] 전체 빌드가 성공한다 — 확인: `./gradlew assembleDebug`
- [x] 단위 테스트가 통과한다 — 확인: `./gradlew test`
- [x] 설정 → "백업 및 복원"으로 들어가 내보내면 선택한 위치에 `gardenlog_backup_*.zip`이 생긴다 — 확인: 기기 수동 확인(사용자 지시가 있을 때만)
- [x] 가져오기를 누르면 화면 안내 문구와 "기존 데이터가 모두 삭제" 확인 다이얼로그를 거쳐야 파일 선택으로 넘어가고, 취소하면 아무것도 바뀌지 않는다 — 확인: 기기 수동 확인
- [x] 데이터를 지우거나 바꾼 뒤 백업을 가져오면, 재시작 후 식물·일기·사진·물주기·할일이 백업 시점으로 돌아가고 알람이 다시 등록된다 — 확인: 기기 수동 확인(`adb shell dumpsys alarm | grep gardendailylog`로 알람 확인)
- [x] 손상된 파일(아무 zip, 잘린 zip)이나 더 높은 버전의 백업을 가져오면 오류 안내가 뜨고 기존 데이터가 그대로다 — 확인: 단위 테스트 + 기기 수동 확인 (단위 테스트 + 기기: 임의 바이트 파일 → 오류 안내, 데이터 유지)
- [x] 가져오기 도중 앱을 강제 종료해도 다음 실행 때 기존 데이터가 그대로이거나 복원이 끝까지 적용되고, 어느 경우든 알람이 등록돼 있다 — 확인: 단위 테스트(`PendingRestoreApplier`) + 코드 검토(마커 순서)
- [ ] 진행 중 뒤로가기로 화면을 벗어날 수 없고, 홈에 나갔다 돌아오면 진행 또는 결과 다이얼로그가 다시 보인다 — 확인: 기기 수동 확인 (기기: 복원 완료 다이얼로그에서 뒤로가기 막힘 확인. 진행 다이얼로그는 1초 안에 끝나 관찰 못 함, 홈 이탈 후 복귀는 미확인)
- [x] Android 12+에서 클라우드 백업 대상이 비어 있고 D2D에는 DB와 사진이 포함되며 DataStore는 빠진다 — 확인: XML 검토. 필요하면 `adb shell bmgr backupnow`로 수동 확인
- [x] Android 14+에서 정확한 알람 권한 없이 복원된 첫 실행에 권한 다이얼로그가 한 번만 뜨고(알림 권한 다이얼로그와 겹치지 않음), 설정에서 허용하고 돌아오면 알람이 등록된다 — 확인: 기기 수동 확인(`adb shell appops set com.mskwak.gardendailylog SCHEDULE_EXACT_ALARM deny`로 권한 회수 → 앱 데이터의 `no_backup` 마커 삭제 → 실행 → 허용 → `adb shell dumpsys alarm`) (기기 Android 17에서 확인: 알림 권한 허용·거부 두 경우 모두 시스템 다이얼로그 다음에 표시, 재실행 시 다시 안 뜸)
- [x] 재부팅과 앱 업데이트 뒤 알람 재등록이 지금처럼 동작한다 — 확인: `BootReceiver`가 `ResetAllAlarmsUseCase`를 호출하는지 코드 검토 (`AlarmSyncer.resync()` → `ResetAllAlarmsUseCase`)
- [x] `alarm_synced` 마커가 없을 때만 앱 시작 시 재등록이 실행되고, 정확한 알람 권한이 없으면 마커를 만들지 않는다 — 확인: 코드 검토
