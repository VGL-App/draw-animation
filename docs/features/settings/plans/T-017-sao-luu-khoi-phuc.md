---
ticket: T-017
title: Sao lưu tất cả dự án và khôi phục từ Cài đặt
status: done                    # draft | approved | stopped | done
version: 1                   # tăng khi plan được sửa lại sau phản hồi hoặc sau khi dừng
risk_score:                  # tổng điểm theo risk-scoring.md, để trống nếu chạm điểm chặn
risk_level: high             # low | medium | high
token_estimate: 20.1M        # tổng token dự kiến, ví dụ 20M; số gợi ý: scripts/token-usage.py estimate (docs/ops/token-usage.md)
blocking_points: [analytics] # các điểm chặn bị chạm, ví dụ [ads, sdk]
run_order: 2 # AI điền khi lập danh sách chạy
reviewer: Nhật # người duyệt
cross_reviewer: Nhật # bắt buộc khi risk_level là high
approved_at: 2026-12-03
lane:                        # để trống: phiên tự chạy; quick: đường làm nhanh có người theo dõi (ADR-0048)
---

# PLAN T-017: SAO LƯU TẤT CẢ DỰ ÁN VÀ KHÔI PHỤC TỪ CÀI ĐẶT

## 1. Tóm tắt

Nối hai dòng "Back up all projects" và "Restore from a file" của màn Cài đặt (đang báo "Coming soon" từ T-016). Sao lưu: bộ chọn file tạo file `Frameloop-backup-<ngày>.frameloop`, `SettingsViewModel` gọi `ProjectBackup.exportAll` có sẵn của `:core:project` qua một kho mỏng của feature, dòng hiện vòng chờ khi đang ghi, mờ với "No projects yet" khi chưa có dự án, thông báo kết quả, ghi `backup_export` với `source=settings`. Khôi phục: bộ chọn file mở file, `:app` gọi `NavController.restoreBackupInProjects(uri)` có sẵn từ T-013 để về danh sách dự án và khôi phục bằng hộp thoại của danh sách (đã ghi `backup_restore` với `source=settings`). Kiểm chứng bằng unit test, test giao diện Robolectric, bốn ảnh chuẩn cùng tên ảnh thiết kế, test vỏ app và một dòng thêm vào kịch bản emulator của T-016. Đang ghi thì không rời được màn bằng Back, vì bộ chọn file cho ghi đè bản sao lưu cũ và một lần ghi dở làm mất bản đó.

## 2. Hiểu yêu cầu

Ticket xử lý các kịch bản sau trong `features/settings/spec.md`:

| Kịch bản | Tiêu chí chấp nhận | Cách hiểu của AI |
| --- | --- | --- |
| KB-5 | Bấm "Back up all projects" mở bộ chọn file, tên gợi ý có tên app và ngày, chọn được Google Drive | `ActivityResultContracts.CreateDocument("application/octet-stream")` với `BackupFileNames.forAll(hôm nay)`; Google Drive là một nhà cung cấp của bộ chọn hệ thống (kiểm trên máy thật) |
| KB-5 | Chọn chỗ lưu thì ghi mọi dự án vào đúng một file, báo xong kèm số dự án | `ProjectBackup.exportAll(uri)` (đã có, T-003): mọi dự án thường đọc được, không bài học; thông báo "Backed up N projects" |
| KB-5 | File khôi phục trên máy khác thì dự án đủ khung, layer, âm thanh | Thuộc định dạng của `:core:project`, đã có test (mục 4); plan không đổi |
| KB-5 | Đang sao lưu: vòng chờ thay "To a file", không bấm được | Trạng thái `BackupRow.RUNNING`, dòng `enabled = false`, vòng chờ 24 dp, nét 3 dp, màu `primary` (thiết kế `backing-up`) |
| KB-5 | Xong: thông báo số dự án; lỗi: "Couldn't save the backup. Try again." có "Retry" | Thông báo ngắn khi xong; lỗi giữ trong `Ready.backupError` (còn sau khi xoay máy), Snackbar không tự ẩn có "Retry" và nút đóng, như danh sách dự án |
| KB-5 | Đóng bộ chọn: không ghi, không báo | Kết quả `null`: không gọi kho, không thông báo |
| KB-5 | Chưa có dự án: dòng mờ, "No projects yet", bấm không mở bộ chọn | `BackupRow.NO_PROJECTS` khi danh sách dự án không có dự án đọc được nào (dự án không đọc được không sao lưu được, câu hỏi 2); cả dòng độ mờ 0,38 như thiết kế `no-projects`, `enabled = false` |
| KB-5 | Ghi thất bại: báo, thử lại được, dự án không đổi, file dở không dùng được | `exportAll` trả `Failure` (không ném); file dở không có thư mục trung tâm nên không khôi phục được (đã có test ở `:core:project`); "Retry" ghi lại đúng file đó |
| KB-5 | Đọc dự án từ bản đã lưu trên máy | `exportAll` đọc `ProjectStore`; màn vẽ chưa có (T-018), không có gì phải chờ lưu |
| KB-6 | Bấm "Restore from a file" mở bộ chọn file, chọn được file trên máy và Google Drive | `ActivityResultContracts.OpenDocument()` với `*/*`, như danh sách dự án |
| KB-6 | Chọn file hợp lệ: về danh sách, khôi phục bằng hộp thoại có tiến độ, xong thì có trong danh sách | Cài đặt gọi `onRestoreFile(uri)`; `:app` gọi `restoreBackupInProjects(uri)` (T-013): về danh sách, danh sách gọi `startRestore(uri, RestoreSource.SETTINGS)` |
| KB-6 | Không xóa hay ghi đè dự án đang có; dự án khôi phục là dự án mới, giữ tên | Đã có ở `:core:project` và `:feature:projects` (mục 4) |
| KB-6 | Đóng bộ chọn: không đổi gì | Kết quả `null`: không gọi `onRestoreFile`, ở lại Cài đặt |
| KB-6 | File sai, hỏng, đọc dở; máy hết chỗ: báo lỗi như hộp thoại lỗi của danh sách, không thêm dự án dở | Hộp thoại lỗi của danh sách (T-013), đã có test |
| KB-6 | App bị tắt giữa lúc khôi phục: lần sau không có dự án hỏng | `ProjectStore` dọn thư mục nhập dở khi khởi động, đã có test |

Thiết kế tham chiếu: `features/settings/design/README.md`, ảnh `SettingsScreen_backing-up_light`, `SettingsScreen_backing-up_dark`, `SettingsScreen_no-projects_light`, `SettingsScreen_no-projects_dark` và số liệu cùng tên trong `design/context/`. Thông báo dùng Snackbar chuẩn, không có frame riêng (spec mục 4).

ADR liên quan: ADR-0001, ADR-0003, ADR-0019, ADR-0020, ADR-0024, ADR-0045

## 3. Giải pháp

### 3.1. Cách làm

**Phụ thuộc.** `feature/settings/build.gradle.kts` thêm `implementation(project(":core:project"))`, như `:feature:projects`. Không thêm thư viện.

**Kho của feature** (`data/`), theo mẫu `:feature:sample` và `ProjectsRepository`:

```kotlin
interface SettingsBackupRepository {
    /** True while at least one readable user project exists (ProjectRepository.projects). */
    val hasProjects: Flow<Boolean>
    /** BackupFileNames.forAll(today), for example "Frameloop-backup-2026-11-21.frameloop". */
    fun suggestedFileName(): String
    /** ProjectBackup.exportAll(Uri.parse(target)). Never throws IOException. */
    suspend fun backUpAll(target: String): BackupExportResult
}
```

`DefaultSettingsBackupRepository(backup: ProjectBackup, projects: ProjectRepository, today: () -> LocalDate)` là lớp `internal`; `hasProjects = projects.projects.map { list -> list.any { it is ProjectListItem.Readable } }.distinctUntilChanged()`. `di/SettingsBackupModule.kt` (`@InstallIn(SingletonComponent::class)`) cung cấp nó với `today = { LocalDate.now() }`. `ProjectBackup`, `ProjectRepository` đã có trong Hilt (`BackupModule`, `ProjectRepositoryModule`).

**Trạng thái** (`SettingsUiState.kt`):

- `Ready` thêm hai trường cuối có mặc định, để các chỗ dựng `Ready` hiện có không đổi: `backup: BackupRow = BackupRow.AVAILABLE`, `backupError: BackupError? = null`.
- `enum class BackupRow { AVAILABLE, NO_PROJECTS, RUNNING }`. `RUNNING` thắng `NO_PROJECTS`.
- `data class BackupError(val kind: BackupErrorKind, val attempt: Int)`; `enum class BackupErrorKind { WRITE_FAILED, TOO_LARGE }`. `attempt` tăng mỗi lần thất bại, để lần "Retry" thất bại ngay vẫn hiện lại thông báo (như `BackupUi.Failed.attempt` của danh sách).
- `SettingsEffect` thêm `PickBackupFile(val suggestedName: String)`, `PickRestoreFile`, `RestoreFile(val uri: String)`, `BackupDone(val projectCount: Int)`, `BackupRunning` (bấm khôi phục hay Back khi đang sao lưu), `PickerUnavailable`.

**`SettingsViewModel(repository, backupRepository, featureFlags, analytics, logger)`.**

- `uiState`: `combine` các giá trị cũ với `backupRepository.hasProjects` và `backupState` (một `MutableStateFlow` gồm `running: Boolean`, `error: BackupError?`, `pickerOpen: Boolean`). `combine` có kiểu chỉ tới năm luồng: gộp ba giá trị cài đặt thành một luồng trước. `Ready` chỉ hiện khi đã có cả danh sách dự án.
- **Một bộ chọn mỗi lúc:** `pickerOpen` bật ngay trước khi gửi `PickBackupFile` hay `PickRestoreFile`, tắt khi có kết quả, trong `onBackupFileChosen`, `onRestoreFileChosen` và `onPickerUnavailable`. Có uri để ghi thì `pickerOpen = false` và `running = true` đổi trong **một** lần `update`; `onBackupClick` cũng đổi `error = null` và `pickerOpen = true` trong một lần. Tách làm hai thì khối chờ của cờ Cài đặt chen vào giữa, đóng màn và cắt ngang lần ghi (đã chạy thử). Cờ đang bật thì `onBackupClick()` và `onRestoreClick()` không làm gì. `onBackupRetry()` không xét cờ này: Snackbar đã đóng khi bấm, bỏ qua thì người dùng mất "Retry". Nhờ vậy bấm nhanh hai dòng không mở hai bộ chọn chồng nhau.
- `onBackupClick()`: `running` của `backupState` đang bật, hay `uiState` là `NO_PROJECTS`, thì chỉ ghi log, không làm gì (dòng đã tắt, đây là lớp chặn thứ hai; không đọc `RUNNING` từ `uiState` vì nó có thể tới chậm); ngược lại xóa `backupError` và gửi `PickBackupFile(backupRepository.suggestedFileName())`.
- `onBackupFileChosen(uri: String?)`: `null` thì ghi log "Backup cancelled", dừng. Đang chạy thì bỏ qua. Ngược lại `writeBackup(uri)`.
- `writeBackup(target)`: `running = true`, gọi `backUpAll`. `Success(n)`: `running = false`, `analytics.log(AnalyticsEvent("backup_export", mapOf("source" to "settings", "project_count" to "$n")))`, gửi `BackupDone(n)`. `Failure(reason)`: `running = false`, `error = BackupError(kindOf(reason), ++failures)`, giữ `target` cho "Retry". `NO_SPACE`, `WRITE_FAILED`, `NOTHING_TO_EXPORT` là `WRITE_FAILED`; `TOO_LARGE` là `TOO_LARGE` (câu hỏi 3). Sự kiện chỉ ghi ở nhánh `Success`, nên mọi đường (lần đầu, "Retry") cùng đi qua một chỗ ghi.
- `onBackupRetry()`: chỉ khi `error.kind == WRITE_FAILED` và còn `target`; xóa `error`, `writeBackup(target)`. `onBackupErrorDismissed()`: xóa `error`.
- `onRestoreClick()`: đang sao lưu thì gửi `BackupRunning` (câu hỏi 4); ngược lại gửi `PickRestoreFile`.
- `onRestoreFileChosen(uri: String?)`: `null` thì dừng; đang sao lưu thì gửi `BackupRunning` (lớp chặn thứ hai); ngược lại gửi `RestoreFile(uri)`, Route gọi `onRestoreFile(uri)`.
- `val backupState: StateFlow<BackupState>` công khai cho Route. `BackupState` là `data class` ở `SettingsUiState.kt`.
- `onBack(): Boolean`: đang ghi thì gửi `BackupRunning` và trả `false`; ngược lại trả `true` (Route rời màn).
- `writeBackup` đặt `running = true` ngay trong lời gọi, trước khi mở coroutine, và tắt nó trong cùng một lần `update` với `error`; `finally` cũng tắt `running`, để một lần ghi dừng bất thường không giữ người dùng trong màn. "Retry" đổi `error` về `null` và `running` thành `true` trong cùng một lần `update`.
- **Cờ Cài đặt tắt từ xa giữa lúc ghi:** khối theo dõi cờ trong `init` chờ `backupState.first { !it.running && it.error == null && !it.pickerOpen }` rồi mới gửi `Close`, để không cắt ngang lần ghi và không đóng màn khi người dùng chưa thấy lỗi hay "Retry". Ghi thành công thì màn đóng ngay, thông báo số dự án có thể không kịp hiện; chấp nhận.
- `onPickerUnavailable()`: gửi `PickerUnavailable`.
- Hằng: `EVENT_BACKUP_EXPORT = "backup_export"`, `PARAM_SOURCE = "source"`, `PARAM_PROJECT_COUNT = "project_count"`, `SOURCE_SETTINGS = "settings"`. Cùng tên với hằng của `ProjectsViewModel`; `scripts/ads-plan.py` gộp theo tên sự kiện (`setdefault`), không sinh dòng trùng.
- Log thẻ `Settings`: bắt đầu, xong (số dự án), lỗi (loại), hủy chọn file, thử lại, chặn vì đang chạy. Không ghi uri hay tên file.
- Sao lưu chạy trong `viewModelScope`: xoay máy không dừng. Rời màn thì ViewModel bị hủy và lần ghi dừng giữa chừng. `DefaultProjectBackup` mở file đích bằng `"wt"` (cắt file về rỗng), nên người dùng chọn ghi đè bản sao lưu cũ sẽ mất cả bản cũ lẫn bản mới. Vì vậy đang ghi thì không rời được màn (mục `SettingsRoute` dưới, câu hỏi 5).

**Bộ chọn file** (`SettingsFilePickers.kt`): `interface SettingsFilePickers { fun createBackupFile(suggestedName: String); fun openBackupFile() }` và `rememberSettingsFilePickers(onBackupFileCreated, onBackupFileOpened, onPickerUnavailable, onBeforePicker = null, onPickerResult = null)`: chép cách làm của `rememberSystemFilePickers` trong `:feature:projects` (hai `rememberLauncherForActivityResult`, giữ quảng cáo tự hiện bằng `rememberAdSuppression()` trước khi mở và nhả ở dòng đầu kết quả, `ActivityNotFoundException` thì nhả rồi gọi `onPickerUnavailable`). Không import `:feature:projects` (ADR-0001). Kết quả của bộ chọn về trên luồng chính, nên điều hướng gọi thẳng.

**`SettingsRoute`** thêm tham số `onRestoreFile: (String) -> Boolean` và `filePickers: @Composable (onCreated: (String?) -> Unit, onOpened: (String?) -> Unit, onUnavailable: () -> Unit) -> SettingsFilePickers = { a, b, c -> rememberSettingsFilePickers(a, b, c) }`.

- `onBackupClick = viewModel::onBackupClick`, `onRestoreClick = viewModel::onRestoreClick`.
- Hiệu ứng: `PickBackupFile` gọi `pickers.createBackupFile(name)`; `PickRestoreFile` gọi `pickers.openBackupFile()`; `BackupDone(n)` hiện `pluralStringResource(R.plurals.settings_backup_done, n, n)`; `BackupRunning`, `PickerUnavailable` hiện chữ của mục Chữ.
- Back khi đang ghi: Route đọc `viewModel.backupState.collectAsState()`, không dựa vào `uiState.backup`. Bộ chọn che màn quá 5 giây thì `uiState` (`WhileSubscribed`) ngừng, và khi quay lại nó chờ đọc lại mọi dự án rồi mới có `RUNNING`. `BackHandler(enabled = running || pickerOpen)` và nút quay lại trên thanh trên cùng gọi `if (viewModel.onBack()) onBack()`. Nhờ điều kiện `pickerOpen`, `BackHandler` đã bật sẵn lúc kết quả của bộ chọn về. Hiệu ứng `Close` vẫn gọi thẳng `onBack`.
- Kết quả bộ chọn tạo file đi vào `viewModel.onBackupFileChosen(uri)`, kết quả bộ chọn mở file đi vào `viewModel.onRestoreFileChosen(uri)`. Hiệu ứng `RestoreFile(uri)` gọi `onRestoreFile(uri)`, trả `false` thì hiện "Couldn't restore the backup. Try again." (câu hỏi 6).
- `uiState.backupError` khác `null`: `LaunchedEffect(error)` hiện Snackbar `duration = Indefinite`, `withDismissAction = true`, nút "Retry" chỉ khi `WRITE_FAILED`; `ActionPerformed` gọi `onBackupRetry`, `Dismissed` gọi `onBackupErrorDismissed`. Như `ProjectsScreen` (khối `BackupUi.Failed`), thông báo này có `SnackbarHostState` riêng: `SettingsScreen` nhận thêm `backupHostState: SnackbarHostState = remember { SnackbarHostState() }` và chỉ vẽ `SnackbarHost(backupHostState)` khi `snackbarHostState.currentSnackbarData == null`, cùng chỗ với host cũ. Host cũ gọi `dismiss()` trước mỗi thông báo mới (hàm `show` của Route); dùng chung thì một thông báo khác sẽ xóa lỗi sao lưu và mất "Retry".

**`SettingsScreen`, dòng "Back up all projects"** theo `uiState.backup`:

- `AVAILABLE`: như hiện nay, giá trị "To a file".
- `RUNNING`: chỗ giá trị là `CircularProgressIndicator(Modifier.size(24.dp).testTag(SettingsTestTags.BACKUP_PROGRESS), strokeWidth = 3.dp, color = primary)`; dòng `clickable(enabled = false)`, không mờ (thiết kế không đổi độ mờ).
- `NO_PROJECTS`: giá trị "No projects yet", cả dòng `Modifier.alpha(0.38f)` (số liệu `no-projects`: "độ mờ của lớp 0.38"), `clickable(enabled = false)`.
- `SettingRow` nhận thêm `trailing: (@Composable () -> Unit)? = null` thay cho chữ giá trị khi có, và `enabled: Boolean = true`. Nhánh chữ giá trị (`value != null`, `Text` với `widthIn(max = ValueMaxWidth)`) giữ nguyên từng dòng code; `trailing` là nhánh riêng, chỉ dòng sao lưu ở `RUNNING` dùng. Nhờ vậy `SettingsScreen_default_*`, `SettingsScreen_default_small`, `SettingsScreen_frameRatePicker_*` không đổi; ảnh nào trong số đó lệch thì dừng (ảnh chuẩn ngoài plan).

**Điều hướng.** `settingsScreen(onBack, onRestoreFile: (String) -> Boolean)`. Vỏ app: `SettingsCallbacks(onBack, onRestoreFile)`; `AppNavHost` truyền `onRestoreFile = { navController.restoreBackupInProjects(it) }`; `AppScreens.settings` mặc định truyền `it.onRestoreFile`. Chạy thử đã xác nhận: gọi từ màn Cài đặt thì về danh sách và mục danh sách có uri ở khóa `projects_restore_request` (mục 4.1). `restoreBackupInProjects` trả `false` chỉ khi danh sách không còn trong back stack; Cài đặt chỉ mở từ danh sách, và danh sách chỉ tự rời khi cờ tắt lúc nó đang hiện, nên gần như không xảy ra.

**Chữ.** Theo bảng chữ của thiết kế và spec: "No projects yet", "Backed up 1 project" / "Backed up %d projects" (`plurals`), "Couldn't save the backup. Try again.", "Retry" (cùng câu với spec projects KB-8). Chữ không có trong spec, AI đề xuất (câu hỏi 7): "Your projects are too large to back up.", "Wait for the backup to finish.", "Couldn't open the file picker.", "Couldn't restore the backup. Try again." (bốn câu lấy theo chữ của danh sách dự án). Bản tiếng Việt cùng tên ở `values-vi`, `plurals` tiếng Việt chỉ có `other`. Bỏ chuỗi `settings_coming_soon` (không còn dùng; lint báo tài nguyên thừa).

### 3.2. Danh sách file

| Thao tác | Đường dẫn | Nội dung thay đổi |
| --- | --- | --- |
| Sửa | `feature/settings/build.gradle.kts` | Thêm `implementation(project(":core:project"))` |
| Tạo | `feature/settings/src/main/kotlin/com/vgl/draw/animation/feature/settings/data/SettingsBackupRepository.kt` | Interface của mục 3.1 |
| Tạo | `feature/settings/src/main/kotlin/com/vgl/draw/animation/feature/settings/data/DefaultSettingsBackupRepository.kt` | Lớp `internal` của mục 3.1 |
| Tạo | `feature/settings/src/main/kotlin/com/vgl/draw/animation/feature/settings/di/SettingsBackupModule.kt` | Hilt module |
| Tạo | `feature/settings/src/main/kotlin/com/vgl/draw/animation/feature/settings/SettingsFilePickers.kt` | `SettingsFilePickers`, `rememberSettingsFilePickers` |
| Sửa | `feature/settings/src/main/kotlin/com/vgl/draw/animation/feature/settings/SettingsUiState.kt` | `BackupRow`, `BackupError`, `BackupErrorKind`, trường mới của `Ready`, hiệu ứng mới |
| Sửa | `feature/settings/src/main/kotlin/com/vgl/draw/animation/feature/settings/SettingsViewModel.kt` | Sao lưu, khôi phục, sự kiện, log |
| Sửa | `feature/settings/src/main/kotlin/com/vgl/draw/animation/feature/settings/SettingsScreen.kt` | Route: bộ chọn file, thông báo, `onRestoreFile`; Screen: ba trạng thái dòng sao lưu; tag `settings_backup_progress` |
| Sửa | `feature/settings/src/main/kotlin/com/vgl/draw/animation/feature/settings/navigation/SettingsNavigation.kt` | `settingsScreen(onBack, onRestoreFile)` |
| Sửa | `feature/settings/src/main/res/values/strings.xml` | Chữ mới, `plurals`, bỏ `settings_coming_soon` |
| Sửa | `feature/settings/src/main/res/values-vi/strings.xml` | Bản tiếng Việt cùng tên |
| Sửa | `feature/settings/src/test/kotlin/com/vgl/draw/animation/feature/settings/Fakes.kt` | `FakeSettingsBackupRepository` (danh sách có hay không có dự án đổi được, kết quả lần ghi đặt trước, có thể treo bằng `CompletableDeferred`, ghi lại các `target`), `RecordingAnalytics`, `FakeSettingsFilePickers` (ghi lại lần gọi, trả kết quả bằng tay) |
| Sửa | `feature/settings/src/test/kotlin/com/vgl/draw/animation/feature/settings/SettingsViewModelTest.kt` | Chỉ hàm dựng ViewModel nhận thêm kho giả và `RecordingAnalytics` (dữ liệu, ADR-0029) |
| Tạo | `feature/settings/src/test/kotlin/com/vgl/draw/animation/feature/settings/SettingsBackupViewModelTest.kt` | Unit test sao lưu, khôi phục, sự kiện |
| Tạo | `feature/settings/src/test/kotlin/com/vgl/draw/animation/feature/settings/DefaultSettingsBackupRepositoryTest.kt` | Test kho (Robolectric, vì `Uri`) |
| Tạo | `feature/settings/src/test/kotlin/com/vgl/draw/animation/feature/settings/FakeResultRegistry.kt` | Chép `FakeResultRegistry` từ `feature/projects/src/test/.../FakeFilePickers.kt` (ghi `launch` vào danh sách thứ tự, trả lời `Now(uri)` hay `Fail`) |
| Tạo | `feature/settings/src/test/kotlin/com/vgl/draw/animation/feature/settings/SettingsFilePickersTest.kt` | Theo `FilePickersTest` của `:feature:projects`: Intent của hai bộ chọn, thứ tự giữ, mở, nhả, kết quả; mở thất bại |
| Sửa | `feature/settings/src/test/kotlin/com/vgl/draw/animation/feature/settings/SettingsRouteTest.kt` | Dựng Route với kho giả, bộ chọn giả, `onRestoreFile` giả; `backupRows_showComingSoon` viết lại thành `backupRows_openPickers` (mục 3.5); test mới ở mục 4 |
| Sửa | `feature/settings/src/test/kotlin/com/vgl/draw/animation/feature/settings/SettingsScreenTest.kt` | Test mới cho ba trạng thái dòng sao lưu |
| Sửa | `feature/settings/src/test/kotlin/com/vgl/draw/animation/feature/settings/SettingsScreenScreenshotTest.kt` | `noProjects_light`, `noProjects_dark` |
| Tạo | `feature/settings/src/test/kotlin/com/vgl/draw/animation/feature/settings/SettingsBackingUpScreenshotTest.kt` | `backingUp_light`, `backingUp_dark` với đồng hồ dừng (`runComposeUiTest`), vì vòng chờ chạy mãi |
| Tạo | `feature/settings/src/test/screenshots/SettingsScreen_backing-up_light.png` | Ảnh chuẩn, cùng tên ảnh thiết kế |
| Tạo | `feature/settings/src/test/screenshots/SettingsScreen_backing-up_dark.png` | Ảnh chuẩn, cùng tên ảnh thiết kế |
| Tạo | `feature/settings/src/test/screenshots/SettingsScreen_no-projects_light.png` | Ảnh chuẩn, cùng tên ảnh thiết kế |
| Tạo | `feature/settings/src/test/screenshots/SettingsScreen_no-projects_dark.png` | Ảnh chuẩn, cùng tên ảnh thiết kế |
| Sửa | `app/src/main/kotlin/com/vgl/draw/animation/navigation/AppNavHost.kt` | `SettingsCallbacks.onRestoreFile`, truyền `restoreBackupInProjects`, `AppScreens.settings`, KDoc |
| Sửa | `app/src/test/kotlin/com/vgl/draw/animation/navigation/AppNavHostTest.kt` | Đích giả Cài đặt có nút gọi `onRestoreFile`; đích giả danh sách ghi khóa `projects_restore_request`; test mới |
| Sửa | `app/src/deviceScenarios/T-016-cai-dat.txt` | Thêm một dòng `wait text="No projects yet" 10` ngay sau `wait id=settings_screen 15` |
| Tạo | `docs/features/settings/design/review/SettingsScreen_backing-up_light_compare.png` | Do `scripts/design-compare.sh settings` sinh |
| Tạo | `docs/features/settings/design/review/SettingsScreen_backing-up_dark_compare.png` | Do `scripts/design-compare.sh settings` sinh |
| Tạo | `docs/features/settings/design/review/SettingsScreen_no-projects_light_compare.png` | Do `scripts/design-compare.sh settings` sinh |
| Tạo | `docs/features/settings/design/review/SettingsScreen_no-projects_dark_compare.png` | Do `scripts/design-compare.sh settings` sinh |
| Sửa | `docs/features/settings/design/review/summary.md` | Do `scripts/design-compare.sh settings` sinh |

Nơi khác đọc file mà plan sửa:

- `T-016-cai-dat.txt`: T-015 cũng sửa tệp này (thêm các bước onboarding sau `fresh`), ở chỗ khác. Không thêm tệp kịch bản mới, nên ngân sách 1300 giây của lượt kịch bản không đổi.
- `feature/settings/build.gradle.kts`: chỉ Gradle đọc; `checkModuleDependencies` cho phép feature phụ thuộc core.
- `AppNavHost.kt`: `AppNavHostFoldTest` dựng `AppNavHost` với đích mặc định của danh sách và không mở Cài đặt; `AppScreens()` mặc định chỉ dựng đích khi được mở. Không ảnh hưởng.
- `docs/features/settings/design/review/summary.md` (tệp sinh): `.github/workflows/device-session.yml`, `scripts/device-session.sh` nhắc một `summary.md` khác (của thư mục phiên thử trong `test-sessions/`); `scripts/design-compare/DesignCompare.java` là chương trình sinh ra tệp này (plan chạy nó, không sửa); `scripts/tests/run.sh` kiểm `summary.md` trong thư mục tạm của test. Không file nào bị ảnh hưởng.
- Ảnh chuẩn mới: `scripts/design-compare.sh` đọc theo tên ảnh thiết kế (đúng mục đích); `scripts/check.sh` kiểm mọi ảnh có lệnh `captureRoboImage` ghi đường dẫn. `SettingsScreen_default_*`, `SettingsScreen_frameRatePicker_*` không đổi vì dòng sao lưu ở trạng thái `AVAILABLE` vẽ như cũ.

### 3.3. Cờ tính năng, quảng cáo, dữ liệu, quyền, thư viện

- Cờ tính năng: `feature_settings_enabled` (`FeatureFlag.SETTINGS`), đã có, không đổi
- Quảng cáo: Không chạm. Bộ chọn file giữ quảng cáo tự hiện bằng `rememberAdSuppression()` có sẵn (như danh sách dự án); hộp thoại khôi phục và `restore_mrec` là của danh sách dự án (T-013)
- Sự kiện phân tích: `backup_export` với `source=settings`, `project_count` (spec mục 6), chỉ khi ghi xong; `backup_restore` với `source=settings` đã do danh sách dự án ghi (T-013), plan không đổi
- File R2: Không chạm
- **Quyền truy cập:** Không thêm. Bộ chọn file của hệ thống (`ACTION_CREATE_DOCUMENT`, `ACTION_OPEN_DOCUMENT`) cấp quyền tạm cho uri, không cần quyền bộ nhớ từ API 26 tới 36 (spec mục 6); không thêm: `WRITE_EXTERNAL_STORAGE`, `READ_EXTERNAL_STORAGE`
- **Thư viện và SDK:** Không thêm. `:feature:settings` thêm phụ thuộc module `:core:project` (đã có); `androidx.activity` (`rememberLauncherForActivityResult`, `ActivityResultContracts`) và Material 3 (`CircularProgressIndicator`) đã có trên classpath của module qua plugin `template.android.feature`, như `:feature:projects` dùng

### 3.4. Phương án dự phòng

Không có. Mọi phần là mẫu đã có trong `:feature:projects` (bộ chọn file, thông báo lỗi có "Retry", sự kiện) và hàm điều hướng đã chạy thử (mục 4.1).

### 3.5. Hành vi đã có bị đổi

`scripts/existing-tests.py` (kết quả ở cuối mục). Hành vi bị đổi:

| Hành vi cũ | Hành vi mới (câu của mục 3.1) | Test có sẵn khẳng định hành vi cũ | Giữ, hay câu khẳng định mới |
| --- | --- | --- | --- |
| Bấm "Back up all projects" hay "Restore from a file" hiện "Coming soon" | Bấm sao lưu mở bộ chọn tạo file với tên gợi ý; bấm khôi phục mở bộ chọn mở file | `SettingsRouteTest.backupRows_showComingSoon` | Viết lại tại chỗ thành `backupRows_openPickers`: bấm `settings_backup` thì `FakeSettingsFilePickers.created == listOf("Frameloop-backup-2026-11-21.frameloop")`; bộ chọn giả trả `null` (không trả thì `pickerOpen` còn bật và lần bấm sau bị bỏ qua), rồi bấm `settings_restore` thì `opened == 1`; không có "Coming soon"; `repository.writes` vẫn rỗng (giữ câu cũ) |
| `SettingsViewModel(repository, featureFlags, logger)` | Thêm `backupRepository`, `analytics` | Mọi test của `SettingsViewModelTest`, `SettingsRouteTest` (qua hàm dựng) | Giữ mọi câu khẳng định; chỉ hàm dựng truyền thêm `FakeSettingsBackupRepository()` (có dự án) và `RecordingAnalytics()` (dữ liệu, ADR-0029) |
| `Ready` hiện ngay khi có ba giá trị cài đặt | `Ready` chờ thêm danh sách dự án | `SettingsViewModelTest.nothingStored_showsDefaults` | Giữ: kho giả phát `hasProjects` ngay, trạng thái vẫn là `Ready(12, "9:16", true, null)` (hai trường mới mặc định) |
| `settingsScreen(onBack)`, `SettingsCallbacks(onBack)` | Thêm `onRestoreFile` | `AppNavHostTest` (đích giả Cài đặt, `settings_*`) | Giữ mọi câu khẳng định; đích giả chỉ thêm nút mới (dữ liệu) |

Kết quả `python3 scripts/existing-tests.py docs/features/settings/plans/T-017-sao-luu-khoi-phuc.md` (chạy lại 2026-12-03 sau khi sửa plan theo rà soát): 259 test dùng tên hay tag của các file plan sửa; 21 ở nhóm "Cần xem trước", 112 ở nhóm "Nên xem". Đã đọc từng test:

- 21 test "Cần xem trước": 6 `SampleScreenTest.*` của `:feature:sample` và 15 test của `:core:ads` (`BottomAdBarTest`, `InListAdsTest`, `NativeAdCellTest`, `NativeAdSlotTest`, `NativeEligibleReportTest`, `NativeFlowStepTest`), chỉ trùng tên `Ready`, `Loading` của lớp khác. Không ảnh hưởng.
- Nhóm "Nên xem": phần lớn trùng tên `Ready`, `Loading` của lớp khác (`:core:ads`, `:core:assets`, `:core:lessons`, `:feature:sample`, `NewProjectViewModelTest`). Không ảnh hưởng.
- `AppNavHostTest.recreate_keepsSettingsScreen`, `recreate_keepsProjectsScreen`, `recreate_keepsNewProjectScreen`, `ScreenNameTest.reportedScreen_nullBeforeFirstEntryAndOnLoading`, `NetworkDialogControllerTest.sameScreenReportedAgain_keepsDialogAndRecordsNothing`: không dựa vào chữ ký của `SettingsCallbacks` hay `settingsScreen()`. Giữ.
- `SettingsScreenScreenshotTest.frameRatePicker_dark` (và các ảnh `default_*`, `frameRatePicker_light`): dựng `Ready` không có hai trường mới, dòng sao lưu ở `AVAILABLE` vẽ như cũ. Giữ, ảnh không đổi.
- `SettingsScreenTest.frameRatePicker_listsChoices_marksCurrent`, `stylusRow_isSwitch`: không chạm dòng sao lưu. Giữ.
- `SettingsViewModelTest.flagTurnsOff_closes`, `flagFlowEnds_staysOpen`, `writeFails_keepsValueAndReports`: so danh sách hiệu ứng; kho giả không tự gửi hiệu ứng sao lưu nào khi không có thao tác. Giữ, chỉ đổi hàm dựng (dòng thứ hai của bảng).

## 4. Kiểm thử

Test giao diện có đo kích thước dùng `GraphicsMode.NATIVE`. Ngày của kho giả là 2026-11-21. Kho giả mặc định có dự án và ghi thành công `Success(4)`.

| Tiêu chí chấp nhận | Loại test | Tên test hoặc cách kiểm tra |
| --- | --- | --- |
| KB-5: bấm sao lưu mở bộ chọn, tên gợi ý | Unit test, Compose UI test | `SettingsBackupViewModelTest.backupClick_asksPickerWithDatedName`: hiệu ứng `PickBackupFile("Frameloop-backup-2026-11-21.frameloop")`; `SettingsRouteTest.backupRows_openPickers` (mục 3.5); `DefaultSettingsBackupRepositoryTest.suggestedFileName_hasAppAndDate` (`today = { LocalDate.of(2026, 11, 21) }`); tên dạng chung đã có: `BackupFileNamesTest.forAll_datedName` |
| KB-5: chọn được Google Drive | Kiểm tra thủ công (máy thật: khác, cần tài khoản Google Drive) | Bấm "Back up all projects", chọn Google Drive trong bộ chọn, lưu; file có trên Drive |
| KB-5: ghi mọi dự án vào một file, báo số dự án | Unit test, Compose UI test | `SettingsBackupViewModelTest.fileChosen_writesAllAndReportsCount`: `backupRepository.targets == listOf("content://t/1")`, hiệu ứng `BackupDone(4)`; `SettingsRouteTest.backupDone_showsCount`: bộ chọn giả trả `content://t/1`, có "Backed up 4 projects"; với `Success(1)` có "Backed up 1 project". Ghi mọi dự án thường, bỏ bài học: `DefaultProjectBackupTest.exportAllThenRestore_threeProjects_allRestoredWithTotalFrames`, `export_skipsLessonsAndUnreadable` (đã có). Kho truyền đúng uri: `DefaultSettingsBackupRepositoryTest.backUpAll_passesParsedUri` (`ProjectBackup` giả ghi lại `Uri`, so `Uri.parse("content://t/1")`) |
| KB-5: khôi phục trên máy khác đủ khung, layer, âm thanh | Đã có, và kiểm tra thủ công (máy thật: khác, cần hai máy hay cài lại app) | `DefaultProjectBackupTest.exportThenRestore_oneProject_identical`, `exportThenRestore_largeSound_roundTrips`. Trên máy thật: sao lưu, xóa dữ liệu app, khôi phục từ Cài đặt, mở từng dự án |
| KB-5: đang sao lưu, vòng chờ, không bấm được | Unit test, Compose UI test | `SettingsBackupViewModelTest.writing_rowRunning_secondClickIgnored`: kho treo, `Ready.backup == RUNNING`; `onBackupClick()` lần nữa không gửi hiệu ứng nào; xong thì `AVAILABLE`. `SettingsScreenTest.backupRunning_showsProgressAndIsDisabled`: có `settings_backup_progress`, không có chữ "To a file", node `settings_backup` `assertIsNotEnabled()`, bấm không gọi `onBackupClick`; đối chứng `AVAILABLE`: có "To a file", không có vòng chờ, bấm gọi một lần |
| KB-5: lỗi có "Retry", cùng câu với projects KB-8 | Unit test, Compose UI test | `SettingsBackupViewModelTest.writeFails_errorKept_retryWritesSameFile`: `Failure(WRITE_FAILED)` thì `backupError.kind == WRITE_FAILED`, `attempt == 1`; `onBackupRetry()` ghi lại `content://t/1` (`targets` có hai phần tử bằng nhau); thất bại lần nữa thì `attempt == 2`. `noSpace_isRetryable`, `nothingToExport_isRetryable`; `tooLarge_noRetry`: `backupError.kind == TOO_LARGE`, rồi `onBackupRetry()` không ghi thêm. `SettingsRouteTest.backupFails_showsRetry`: có "Couldn't save the backup. Try again." và "Retry"; bấm "Retry" thì kho ghi lần hai; `recreate_keepsBackupError`: sau `scenario.recreate()` thông báo vẫn có; `backupTooLarge_noRetry`: có "Your projects are too large to back up.", không có "Retry" |
| KB-5: đóng bộ chọn không ghi, không báo | Unit test, Compose UI test | `SettingsBackupViewModelTest.pickerClosed_writesNothing`: `onBackupFileChosen(null)` thì `targets` rỗng, không hiệu ứng, không sự kiện; đối chứng: với uri thì có một lần ghi. `SettingsRouteTest.backupPickerClosed_noMessage`: bộ chọn giả trả `null`, sau 500 ms không có Snackbar nào và kho không ghi; đối chứng trong cùng test (vì phần đầu qua ngay trên khung rỗng): bấm lại, bộ chọn giả trả `content://t/1`, sau 500 ms có "Backed up 4 projects" |
| KB-5: chưa có dự án, dòng mờ, bấm không mở bộ chọn | Unit test, Compose UI test | `DefaultSettingsBackupRepositoryTest.hasProjects_onlyReadableCount`: `[]` và `[Unreadable]` là `false`; thêm một `Readable` (`Project.create(...)`) thì `true` (đối chứng). `SettingsBackupViewModelTest.noProjects_rowNoProjects_clickIgnored`: `Ready.backup == NO_PROJECTS`, `onBackupClick()` không gửi hiệu ứng; đối chứng: kho chuyển sang có dự án thì `AVAILABLE` và bấm gửi `PickBackupFile`. `SettingsScreenTest.noProjects_dimmedAndDisabled` (`@GraphicsMode(GraphicsMode.Mode.NATIVE)`): dòng có "No projects yet", không có "To a file", `assertIsNotEnabled()`, bấm không gọi. Độ mờ: `windowBitmap()`, rồi `inkColorsIn(bitmap, vùng icon, colors.background.toArgb())` với vùng icon là 24 × 24 dp tính từ `boundsInWindow` của `settings_backup` cộng 16 dp lề trái và căn giữa theo chiều cao (đổi dp ra px); khẳng định `size >= MIN_INK` và `shareCloser(ink, onSurface.copy(alpha = 0.38f).compositeOver(background).toArgb(), onSurface.toArgb()) > CLOSER_SHARE`. Đối chứng trong cùng test: dựng lại với `BackupRow.AVAILABLE`, cùng vùng thì `shareCloser(ink, onSurface, màu pha) > CLOSER_SHARE`. Hai hàm `windowBitmap`, `inkColorsIn`, `shareCloser` đã có trong `SettingsScreenTest`; chạy thử cách đo ở mục 4.1 |
| KB-5: ghi thất bại, dự án không đổi, file dở không dùng được | Đã có | `DefaultProjectBackupTest.export_writeFails_reportsKind`, `export_cancelledMidway_fileNotRestorable`, `export_storeReadFails_fileNotRestorable`, `export_neverWritesToProjects` |
| KB-5: đọc dự án từ bản đã lưu | Đã có | `exportAll` đọc `ProjectStore` (`DefaultProjectBackupTest.exportAllThenRestore_threeProjects_allRestoredWithTotalFrames`). Màn vẽ chưa có (T-018) |
| KB-5: sự kiện `backup_export` | Unit test | `SettingsBackupViewModelTest.success_logsBackupExportOnce`: đúng một sự kiện `AnalyticsEvent("backup_export", mapOf("source" to "settings", "project_count" to "4"))`. Mọi đường tới lời gọi ghi: lần đầu (test này), "Retry" (`retrySuccess_logsOnce`: thất bại rồi thử lại thành công, đúng một sự kiện), thất bại (`failure_logsNothing`: không sự kiện nào; đối chứng trong cùng test: lần ghi thành công sau đó có đúng một sự kiện), đóng bộ chọn (`pickerClosed_writesNothing` kiểm không có sự kiện) |
| KB-6: bấm khôi phục mở bộ chọn | Unit test, Compose UI test | `SettingsBackupViewModelTest.restoreClick_asksPicker`; `SettingsRouteTest.backupRows_openPickers` |
| KB-6: chọn được file trên máy và Google Drive | Kiểm tra thủ công (máy thật: khác, cần file sao lưu và Google Drive) | Bấm "Restore from a file", chọn file trên Drive |
| KB-6: chọn file thì về danh sách, khôi phục bằng hộp thoại của danh sách | Compose UI test, test vỏ app, đã có | `SettingsRouteTest.restoreFileChosen_callsOnRestoreFile`: bộ chọn giả trả `content://t/9`, `onRestoreFile` nhận `["content://t/9"]` đúng một lần; `restoreFileChosen_listGone_showsMessage`: `onRestoreFile` trả `false` thì có "Couldn't restore the backup. Try again.". `AppNavHostTest.settings_restoreFile_returnsToProjectsWithRequest`: mở Cài đặt giả, bấm nút giả gọi `callbacks.onRestoreFile("content://t/9")`; lời gọi trả `true`, có `projects_screen`, không có `settings_screen`, đích giả danh sách đọc `entry.savedStateHandle.get<String>("projects_restore_request")` (chữ của khóa ghi thẳng: `RESTORE_REQUEST_KEY` là `internal` của `:feature:projects`) và thấy `"content://t/9"`. Phần danh sách: `RestoreDialogTest.settingsRequest_startsRestoreOnceWithSettingsSource`, `ProjectsNavigationTest.restoreBackupInProjects_deliversOnce` (đã có). Nối thật trong `projectsScreen()` (dùng `hiltViewModel()`) kiểm tay ở dòng máy thật dưới |
| KB-6: đủ luồng trên app thật | Kiểm tra thủ công (máy thật: khác, cần file sao lưu thật trong bộ chọn) | Có ít nhất một dự án, sao lưu ra file; ở Cài đặt bấm "Restore from a file", chọn file đó: về danh sách, hộp thoại khôi phục có tiến độ, xong thì danh sách có thêm các dự án cùng tên, dự án cũ còn nguyên |
| KB-6: không xóa, không ghi đè, dự án mới giữ tên | Đã có | `DefaultProjectBackupTest.restore_projectStillPresent_createsNewOneAlongside`, `restore_commitTargetExists_keepsExistingProject` |
| KB-6: đóng bộ chọn không đổi gì | Compose UI test | `SettingsRouteTest.restorePickerClosed_staysOnSettings`: bộ chọn giả trả `null`, `onRestoreFile` không được gọi, `settings_screen` còn; đối chứng: trả uri thì gọi một lần |
| KB-6: file sai, hỏng, đọc dở; hết chỗ | Đã có | `DefaultProjectBackupTest.restore_notABackup_failsWithNotABackup`, `restore_truncatedAtEntryBoundary_notABackup`, `restore_noSpace_failsWithNoSpaceAndLeavesNothing`; hộp thoại lỗi: `BackupRestoreViewModelTest` (lỗi với `RestoreSource.SETTINGS`) và `RestoreDialogTest` |
| KB-6: app bị tắt giữa lúc khôi phục | Đã có | `FileProjectStoreTest.deleteAbandonedImports_removesOnlyInactive`, `DefaultProjectBackupTest.restore_cancelledMidway_leavesNothing` |
| KB-6: sự kiện `backup_restore` với `source=settings` | Đã có | `RestoreDialogTest.settingsRequest_startsRestoreOnceWithSettingsSource` (repo trả `Success` thì có `backup_restore` với `source=settings`) |
| Khôi phục khi đang sao lưu | Unit test, Compose UI test | `SettingsBackupViewModelTest.restoreWhileWriting_blocked`: kho treo, `onRestoreClick()` gửi `BackupRunning`, không gửi `PickRestoreFile`; `restoreResultWhileWriting_blocked`: kho treo, `onRestoreFileChosen("content://t/9")` gửi `BackupRunning`, không gửi `RestoreFile`; đối chứng: xong rồi thì gửi `RestoreFile("content://t/9")`. `SettingsRouteTest.restoreWhileWriting_showsWait`: có "Wait for the backup to finish.", bộ chọn giả `opened == 0` |
| Không rời màn khi đang ghi (bản sao lưu cũ bị ghi đè không bị hỏng vì Back) | Compose UI test | `SettingsRouteTest.systemBackWhileWriting_staysAndShowsWait`: kho treo, `onBackPressedDispatcher.onBackPressed()`: activity không `isFinishing`, có "Wait for the backup to finish.", kho vẫn đang ghi (lần ghi không bị hủy); đối chứng: hoàn tất kho rồi Back thì activity `isFinishing`. `topBarBackWhileWriting_staysAndShowsWait`: như trên với nút quay lại, `backCalls == 0`; đối chứng: hoàn tất kho rồi bấm thì `backCalls == 1`. `backWhileWriting_afterBackground_stays`: đưa activity về `CREATED` rồi `RESUMED` giữa lúc ghi, Back vẫn bị chặn. `backRightAfterFileChosen_stays`: kho giả không phát lại `hasProjects` ở lần theo dõi thứ hai (bộ chọn mở, activity về `CREATED` hơn 5 giây rồi `RESUMED`, bộ chọn trả `content://t/1`, kho treo), Back ngay sau đó vẫn bị chặn; đối chứng: bộ chọn trả `null` thì Back rời màn |
| Cờ tắt giữa lúc ghi | Unit test | `SettingsBackupViewModelTest.flagOffWhileWriting_closesAfterWrite`: kho treo, cờ tắt: chưa có `Close`; hoàn tất kho: có `BackupDone(4)` và `Close`. `flagOffWhileWriting_failureKeepsScreen`: kho trả `WRITE_FAILED` thì chưa có `Close`; `onBackupErrorDismissed()` thì có. `flagOffWhilePickerOpen_closesAfterWrite`: bộ chọn đang mở, cờ tắt, rồi `onBackupFileChosen("content://t/1")` với kho treo: chưa có `Close`, kho đang ghi; ghi xong mới có. Đối chứng: `onBackupFileChosen(null)` thì có `Close` |
| Một bộ chọn mỗi lúc | Unit test | `SettingsBackupViewModelTest.secondClickWhilePickerOpen_ignored`: `onBackupClick()`, `onBackupClick()`, `onRestoreClick()` liền nhau chỉ gửi một `PickBackupFile`; sau `onBackupFileChosen(null)` thì `onRestoreClick()` gửi `PickRestoreFile`; sau `onPickerUnavailable()` thì `onBackupClick()` lại gửi `PickBackupFile`. `retryWhilePickerOpen_writes`: có lỗi, `onRestoreClick()` rồi `onBackupRetry()` thì kho ghi lần hai |
| Lỗi sao lưu không mất vì thông báo khác | Compose UI test | `SettingsRouteTest.backupError_survivesOtherMessage`: kho trả `WRITE_FAILED`, có "Retry"; rồi lần lưu "Stylus pressure" thất bại hiện thông báo khác; cho thông báo đó tự ẩn (`mainClock`): "Couldn't save the backup. Try again." và "Retry" hiện lại, `backupError` còn |
| Intent của hai bộ chọn | Robolectric | Như `FilePickersTest` của `:feature:projects`, trên registry của activity: `SettingsFilePickersTest.create_launchesCreateDocument`: `createBackupFile("Frameloop-backup-2026-11-21.frameloop")`, `shadowOf(activity).nextStartedActivityForResult.intent` có `ACTION_CREATE_DOCUMENT`, type `application/octet-stream`, `EXTRA_TITLE` bằng tên gợi ý; `open_launchesOpenDocument`: `ACTION_OPEN_DOCUMENT`, `*/*` ở `type` hay `EXTRA_MIME_TYPES` |
| Bộ chọn mở thì giữ quảng cáo tự hiện | Robolectric | `FakeResultRegistry` cấp qua `CompositionLocalProvider(LocalActivityResultRegistryOwner provides owner)`, `onBeforePicker = { order += "hold" }`, `onPickerResult = { order += "release" }`: `create_holdsBeforeLaunchReleasesFirstInCallback` và `open_holdsBeforeLaunchReleasesFirstInCallback`: trả `Now(content://t/1)` thì `order == ["hold", "launch", "release", "result:content://t/1"]`; trả `Now(null)` thì `[..., "release", "result:null"]` |
| Không có ứng dụng bộ chọn file | Robolectric, Compose UI test | `SettingsFilePickersTest.launchFails_releasesAndReportsUnavailable`: `FakeResultRegistry.Answer.Fail`, với cả hai bộ chọn `order == ["hold", "launch", "release", "unavailable"]`; `SettingsRouteTest.pickerUnavailable_showsMessage`: có "Couldn't open the file picker." |
| Xoay máy khi đang sao lưu | Compose UI test | `SettingsRouteTest.recreate_whileWriting_keepsProgress`: kho treo, `scenario.recreate()`, vẫn có `settings_backup_progress`; hoàn tất kho thì có "Backed up 4 projects" một lần, kho chỉ ghi một lần |
| Đúng thiết kế | Screenshot test | `SettingsScreen_no-projects_light.png`, `SettingsScreen_no-projects_dark.png` (lớp `SettingsScreenScreenshotTest`, khung `en-w411dp-h891dp-xxhdpi`, như ảnh `default`); `SettingsScreen_backing-up_light.png`, `SettingsScreen_backing-up_dark.png` (lớp mới `SettingsBackingUpScreenshotTest` với `@RunWith(AndroidJUnit4::class)`, `@GraphicsMode(GraphicsMode.Mode.NATIVE)`, `@Config(qualifiers = "en-w411dp-h891dp-xxhdpi")`, mỗi test `@OptIn(ExperimentalTestApi::class)`, `runComposeUiTest { mainClock.autoAdvance = false; setContent { Frame(...) }; mainClock.advanceTimeBy(500); onRoot().captureRoboImage("src/test/screenshots/SettingsScreen_backing-up_light.png") }`, không có `createComposeRule()` trong lớp `SettingsScreenScreenshotTest`). Cùng dữ liệu như `default`: 12 fps, 9:16, On, "1.0.0", có dòng "Ad privacy choices", thanh đáy giả. `scripts/design-compare.sh settings` |
| Ảnh thiết kế của ticket khác (T-016): `SettingsScreen_default_light`, `SettingsScreen_default_dark` | Screenshot test | Đã có từ T-016, không đổi (mục 3.2, nơi khác đọc file) |
| Màn hình thấp | Screenshot test khung `w360dp-h640dp-xxhdpi` | `SettingsScreen_default_small.png` đã có (trạng thái nhiều nội dung nhất; hai trạng thái mới không thêm dòng) |
| Chữ đúng bảng chữ | Compose UI test | `SettingsScreenTest.noProjects_dimmedAndDisabled` ("No projects yet"), `SettingsRouteTest.backupDone_showsCount`, `backupFails_showsRetry` |
| Cài mới, chưa có dự án: dòng sao lưu ghi "No projects yet" | Kiểm tra thủ công (emulator: `app/src/deviceScenarios/T-016-cai-dat.txt`) | Dòng `wait text="No projects yet" 10` thêm vào kịch bản có sẵn, chạy sau `fresh` nên chưa có dự án. Bấm không mở bộ chọn: `SettingsBackupViewModelTest.noProjects_rowNoProjects_clickIgnored`, `SettingsScreenTest.noProjects_dimmedAndDisabled` |

**Ngoại lệ viết test trước:** chuỗi (tài nguyên), file build, Hilt module (nối, không có logic); ảnh chuẩn và ảnh so sánh thiết kế (ghi khi màn đã vẽ); kịch bản emulator (chạy ở `device-session` cuối phiên). Phần chia commit:

- **Bước 3 (test và khung rỗng, để mọi test biên dịch được và thất bại đúng lý do):** mọi file test của mục 3.2 (`Fakes.kt`, `FakeResultRegistry.kt`, hàm dựng mới trong `SettingsViewModelTest.kt`, `SettingsRouteTest.kt`, test mới), cùng khung trong code:
  - interface `SettingsBackupRepository` đủ ba thành viên; `DefaultSettingsBackupRepository` có hàm dựng thật, thân trả giá trị giả (`hasProjects = flowOf(false)`, `suggestedFileName() = ""`, `backUpAll` trả `Failure(WRITE_FAILED)`); `SettingsBackupModule` chưa cần;
  - `BackupRow`, `BackupError`, `BackupErrorKind`, hai trường mới của `Ready` có mặc định, sáu `SettingsEffect` mới (`PickBackupFile`, `PickRestoreFile`, `RestoreFile`, `BackupDone`, `BackupRunning`, `PickerUnavailable`), `SettingsTestTags.BACKUP_PROGRESS`;
  - hàm dựng mới của `SettingsViewModel` (năm tham số) và `onBackupFileChosen`, `onBackupRetry`, `onBackupErrorDismissed`, `onRestoreClick`, `onRestoreFileChosen`, `onPickerUnavailable` không làm gì; `onBack()` trả `true`; `BackupState` và `backupState` với giá trị ban đầu; `onBackupClick` không làm gì;
  - `SettingsFilePickers` và chữ ký `rememberSettingsFilePickers(...)` với thân trả một đối tượng không mở gì;
  - tham số `onRestoreFile`, `filePickers` của `SettingsRoute` (chưa dùng), `settingsScreen(onBack, onRestoreFile)`, `SettingsCallbacks.onRestoreFile`; khung của `AppNavHost` truyền `onRestoreFile = { false }`, để `AppNavHostTest.settings_restoreFile_returnsToProjectsWithRequest` thất bại trước (ở lại Cài đặt, khóa không có uri).
- **Bước 4 (code):** thân thật của mọi phần trên, `SettingsBackupModule`, giao diện của ba trạng thái dòng, chữ, `AppNavHost` truyền `restoreBackupInProjects`.

### 4.1. Chạy thử

- **Đã chạy thử:** điểm nối của test vỏ app (đích giả đọc khóa `projects_restore_request` của mục danh sách từ `:app`), bằng test tạm `app/src/test/kotlin/com/vgl/draw/animation/navigation/TmpRestoreProbeTest.kt`, 2026-12-03, trên `e680547`, không commit, đã xóa. Test tạm dựng `NavHost` thật với `ProjectsDestination` (đọc `entry.savedStateHandle.get<String>("projects_restore_request")` trong composition) và `SettingsDestination`, mở Cài đặt rồi gọi `restoreBackupInProjects("content://t/9")`.
- **Lệnh:** `./gradlew :app:testStagingDebugUnitTest --tests '*TmpRestoreProbeTest*'`. Không chạy `scripts/check.sh`: E dưới 2, không thêm thư viện hay module.
- **Kết quả:** 1 test, 0 lỗi. Hàm trả `true`, chỉ còn đích danh sách, giá trị đọc được qua các lần vẽ: `[null, null, null, content://t/9, content://t/9, content://t/9]`, tức câu khẳng định của `AppNavHostTest.settings_restoreFile_returnsToProjectsWithRequest` đọc được uri từ `:app`.
- **Chặn Back bằng `BackHandler` bên trong `NavHost`:** test tạm `TmpBackProbeTest` (`:app`, `./gradlew :app:testStagingDebugUnitTest --tests '*TmpBackProbe*'`, 2026-12-03, trên `676593d`), không commit, đã xóa. `NavHost` thật, đích thứ hai có `BackHandler`. Back bị chặn và đích còn nguyên trong cả ba trường hợp: bình thường; sau khi activity về `CREATED` rồi `RESUMED` (như khi bộ chọn file đóng); activity ra nền giữa lúc đang chặn.
- **Độ mờ của dòng "No projects yet":** test tạm `TmpProbeAlphaTest` (`:feature:settings`, `GraphicsMode.NATIVE`, khung `en-w411dp-h891dp-xxhdpi`, theme sáng), không commit, đã xóa. Vẽ icon `ic_save_alt` 24 dp màu `onSurface` hai lần, một lần trong `Modifier.alpha(0.38f)`, vẽ `decorView` ra `Bitmap`, lọc điểm khác nền quá 24 (như `inkColorsIn`), đếm phần gần màu pha `onSurface` 0,38 trên nền hơn gần `onSurface` (như `shareCloser`). Kết quả: icon mờ 774 điểm, tỉ lệ 1,0; icon đủ màu (đối chứng) 782 điểm, tỉ lệ 0,095. Ngưỡng `CLOSER_SHARE = 0.8` và `MIN_INK = 20` của `SettingsScreenTest` tách được hai trường hợp.
- **Ảnh có vòng chờ với đồng hồ dừng:** test tạm `TmpProbeSpinnerTest` (cùng ba chú thích lớp như `SettingsBackingUpScreenshotTest`), `runComposeUiTest { mainClock.autoAdvance = false; setContent { SettingsScreen mặc định + CircularProgressIndicator 24 dp, nét 3 dp }; mainClock.advanceTimeBy(500); onRoot()` chụp ra một ảnh tạm trong `src/test/screenshots/` `}`, lệnh `./gradlew :feature:settings:recordRoborazziDebug :feature:settings:testDebugUnitTest --tests '*TmpProbe*' --rerun`. Kết quả: test xong trong 0,87 giây (thân test 787 ms), ảnh 1233 × 2673 px, cùng cỡ `SettingsScreen_default_light.png`; đã mở ảnh: vòng chờ vẽ một cung khoảng ba phần tư vòng, không chồng lên chữ. Đã xóa test và ảnh tạm.
- **Không chạy thử:** bộ chọn file thật, Google Drive, `SettingsFilePickersTest` (chép từ `FilePickersTest` đang qua của `:feature:projects`), dòng thêm vào kịch bản emulator trên máy ảo.

## 5. Chấm rủi ro

**Điểm chặn bị chạm:** 4 (thu thập dữ liệu: ghi sự kiện `backup_export` từ nơi mới, `source=settings`, đã có trong spec)

| Tiêu chí | Điểm (0 đến 3) | Lý do |
| --- | --- | --- |
| A. Phạm vi thay đổi | 3 | Hai module (`:feature:settings`, vỏ app), đổi giao diện công khai của `settingsScreen()`, `SettingsCallbacks`, `SettingsUiState` |
| B. Độ rõ của yêu cầu | 1 | Spec, thiết kế đã duyệt; AI tự quyết vài chữ, cách xử lý dự án quá lớn, rời màn khi đang ghi (mục 8) |
| C. Khả năng kiểm chứng tự động | 1 | Phần lớn có test JVM; Google Drive và luồng thật qua `hiltViewModel()` cần máy thật |
| D. Ảnh hưởng chéo | 2 | Sửa `AppNavHost.kt`, `AppNavHostTest.kt` mà T-015, T-018 cũng sửa |
| E. Độ mới của kỹ thuật | 1 | Lặp lại mẫu của `:feature:projects` (bộ chọn file, lỗi có "Retry") và hàm điều hướng của T-013 |
| **Tổng** | 8 | **Mức: Cao** (chạm điểm chặn) |

## 6. Ảnh hưởng chéo

- File hoặc thành phần dùng chung bị chạm: `AppNavHost.kt`, `AppNavHostTest.kt`. Dùng, không sửa: `ProjectBackup`, `ProjectRepository`, `BackupFileNames` (`:core:project`), `rememberAdSuppression` (`:core:ads`), `restoreBackupInProjects` (`:feature:projects`, gọi từ `:app`).
- `SettingsFilePickers.kt` chép cách làm của `rememberSystemFilePickers` (`:feature:projects`). Khi có feature thứ ba cần bộ chọn file, đề xuất đưa vào một module core (ghi vào mô tả PR).
- Task khác có thể xung đột: T-015 (onboarding) cùng sửa `AppNavHost.kt`, `AppNavHostTest.kt`: giữ cả hai phần; `T-016-cai-dat.txt` cả hai cùng sửa, ở chỗ khác nhau. T-018 (màn vẽ) sửa `ProjectsCallbacks`, `AppScreens` ở chỗ khác.
- Đề xuất thứ tự chạy: sau T-015 nếu cùng danh sách.

## 7. Điều kiện dừng riêng

- Phải sửa `:core:project` (định dạng sao lưu, `ProjectBackup`) hay `:feature:projects` (hộp thoại khôi phục, `restoreBackupInProjects`) để tiêu chí qua thì dừng.

## 8. Câu hỏi cho người duyệt

Câu 5 và 7 cần người quyết. Các câu còn lại là lựa chọn của AI, ghi để người duyệt biết.

1. **Cỡ ticket.** Ticket đổi từ S thành M trong cùng đợt, vì plan chạm khoảng 30 file. `token_estimate` lấy số của cỡ M (20.1M).
2. **"No projects yet" khi chỉ có dự án không đọc được.** Dự án không đọc được không sao lưu được (`exportAll` bỏ qua), nên dòng ghi "No projects yet" khi không có dự án đọc được nào.
3. **Lỗi sao lưu theo loại.** Hết chỗ, lỗi ghi và "không còn dự án nào" (mọi dự án bị xóa giữa chừng) dùng câu của spec có "Retry". Vượt giới hạn định dạng (`TOO_LARGE`, một dự án hay tổng dung lượng) báo "Your projects are too large to back up.", không có "Retry", vì thử lại vẫn lỗi.
4. **Bấm "Restore from a file" khi đang sao lưu.** Không mở bộ chọn, báo "Wait for the backup to finish.".
5. **Back khi đang sao lưu (cần người quyết).** Đề xuất: không cho rời màn Cài đặt tới khi ghi xong, báo "Wait for the backup to finish.". Lý do: rời màn thì lần ghi dừng, và nếu người dùng đã chọn ghi đè bản sao lưu cũ thì mất cả hai bản mà không có thông báo. Đổi lại, nơi lưu bị treo (ví dụ Google Drive mất mạng) thì người dùng chỉ thoát được bằng Home hay đóng app. Phương án khác: chạy sao lưu ở phạm vi app để rời màn thoải mái, cần thêm phần dùng chung ở core và một nơi báo kết quả, nên là một ticket riêng.
6. **`restoreBackupInProjects` trả `false`** (danh sách không còn trong back stack, gần như không xảy ra). Ở lại Cài đặt, báo "Couldn't restore the backup. Try again.".
7. **Chữ không có trong spec (cần người duyệt chữ).** "Your projects are too large to back up.", "Wait for the backup to finish.", "Couldn't open the file picker.", "Couldn't restore the backup. Try again."; bản tiếng Việt do AI dịch.
8. **Vòng chờ trong thiết kế `backing-up`** lệch 8 dp vào trong so với cột giá trị. Đặt vòng chờ đúng cột giá trị (mép phải 395 dp). Ảnh so sánh thiết kế sẽ lệch quanh vòng chờ cả về chỗ lẫn hình dạng: thiết kế vẽ vòng tròn đủ, ảnh chuẩn với đồng hồ dừng vẽ một cung (mục 4.1).
9. **Màn chờ danh sách dự án.** `Ready` chờ `ProjectRepository.projects`, luồng này đọc lại mọi `project.json`; máy nhiều dự án thì màn Cài đặt chỉ có thanh trên trong một lúc. Chấp nhận ở bản này.
10. **Bấm nhanh hai lần** chỉ mở một bộ chọn (cờ `pickerOpen`).
11. **Giới hạn còn lại.** Hệ thống giết app giữa lúc ghi thì file dở và lần mở sau không báo. Ghi thất bại trên một file đang ghi đè thì bản cũ đã mất, nhưng có báo lỗi và "Retry". Dự án không đọc được bị bỏ qua, số dự án trong thông báo chỉ tính dự án đã ghi.

## 9. Quyết định duyệt

<!-- Người duyệt điền, hoặc AI ghi theo lời đồng ý trong phiên của người duyệt, nguyên văn (ADR-0048, phần C). Plan `lane: quick`: ghi "Duyệt trong phiên làm nhanh" kèm lời đồng ý. -->

- **Quyết định:** Duyệt
- **Người duyệt:** Nhật, **duyệt chéo:** Nhật (nhóm chỉ có một dev)
- **Ghi chú:** Duyệt cả đợt 20261203-03 ngày 2026-12-03, trong phiên, AI ghi theo lời đồng ý nguyên văn: "Duyệt đợt 20261203-03: plan T-017, T-018 và danh sách RUN-20261203-03, làm tiếp T-015 với cùng plan, bắt đầu phiên khi merge; đồng ý mọi đề xuất ở mục 8 của các plan; đóng PR #62. Tôi vừa duyệt vừa duyệt chéo vì nhóm chỉ có một dev." Mọi câu hỏi ở mục 8 theo đề xuất.

## 10. Nhật ký thực hiện

<!-- AI ghi khi task đã có kết quả cuối (đã merge hoặc đã dừng), trên nhánh báo cáo của phiên (auto-run.md, bước 10). Mục mới thêm vào cuối, không sửa mục cũ. -->

### RUN-20261203-03, phiên bản plan 1

- **Kết quả:** đã merge (commit 1e0ec98 trên nhánh chính, 2026-12-03 17:53 UTC).
- **Nhánh, PR:** `claude/T-017-sao-luu-khoi-phuc`, PR #66.
- **Đã làm:** mọi file của mục 3.2 (33 file): kho sao lưu của Cài đặt, bộ chọn file, trạng thái sao lưu trong `SettingsViewModel`, dòng sao lưu (vòng chờ, mờ khi chưa có dự án) và dòng khôi phục, Back bị giữ khi đang ghi, `AppNavHost` nối `onRestoreFile` vào `restoreBackupInProjects`, chữ `values` và `values-vi`, kịch bản `T-016-cai-dat.txt`, 4 ảnh chuẩn, `design/review/`.
- **Test viết trước:** commit 4cc8b9e, 52 test mới; 48 thất bại đúng lý do trên khung rỗng, 4 screenshot test qua vì chưa có ảnh chuẩn (ngoại lệ ảnh chuẩn của mục 4). Test JVM mọi module lúc đó: 3327 test, chỉ đỏ đúng 48 test mới. 0 test viết chặt thêm. Không file test nào đổi sau commit test. Đối chứng thêm: đổi tạm `BackHandler` sang chỉ dựa `uiState.backup == RUNNING` thì `backRightAfterFileChosen_stays` đỏ.
- **Rà soát độc lập:** 0 chặn, 0 nên sửa, 6 ghi chú (mô tả PR #66 và báo cáo phiên). Không sửa gì sau rà soát.
- **Kết quả CI:** `scripts/check.sh` trên máy: QUA, 3327 test JVM, 0 lỗi, 160 ảnh. `pr-check` của 455d489 xanh ở vòng đầu. `main-guard` của commit merge: ghi ở báo cáo phiên.
- **Lệch so với plan:**
  - ADR-0032/L5: `SettingsBackupModule.kt` và dòng phụ thuộc `:core:project` của `feature/settings/build.gradle.kts` vào ngay commit test, vì `:app` không biên dịch được khi Hilt thiếu binding và khung rỗng dùng `ProjectBackup`; nội dung đúng plan.
  - ADR-0032/L5: chữ "Backed up N projects" lấy bằng `getQuantityString` thay cho `pluralStringResource` (chỗ gọi không phải composable); hằng `DISABLED_ALPHA` (ktlint).
  - Bước 4 (chi tiết test): `secondClickWhilePickerOpen_ignored` thêm một câu; `writeFails_errorKept_retryWritesSameFile` thêm phần `onBackupErrorDismissed()`; "không có Snackbar" đo bằng số node `LiveRegion`, có đối chứng; tag `settings_backup_progress` tra ở cây chưa gộp; "không có To a file" kiểm bằng cả danh sách chữ của dòng; `backupError_survivesOtherMessage` đọc `backupState.value.error`. Rà soát: mọi câu của mục 4 còn đủ, không nới.
  - Chi tiết plan không nêu, rà soát xét không phải lệch: `onRestoreFileChosen` gửi `RestoreFile` trước khi tắt `pickerOpen`; `onBackupRetry()` còn bỏ qua khi đang ghi; `backupHostState` là tham số cuối của `SettingsScreen`.
  - Mục 3.5: `SettingsRouteTest.backupRows_showComingSoon` viết lại tại chỗ thành `backupRows_openPickers`, đúng câu viết sẵn. Không có file ngoài mục 3.2.
- **Việc còn lại:** không có.
- **Cần người xem:** 4 ảnh chuẩn mới; bản dịch tiếng Việt (câu 7 mục 8); các dòng kiểm tay của mục 4 (bộ chọn file thật, Google Drive); chú thích ở `AppNavHost.kt` về nơi gọi `onRestoreFile` chưa chính xác (ghi chú 3 của rà soát).
