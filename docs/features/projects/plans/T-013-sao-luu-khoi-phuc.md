---
ticket: T-013
title: Sao lưu một dự án và khôi phục từ file
status: approved             # draft | approved | stopped | done
version: 1                   # tăng khi plan được sửa lại sau phản hồi hoặc sau khi dừng
risk_score:                  # tổng điểm theo risk-scoring.md, để trống nếu chạm điểm chặn
risk_level: high             # low | medium | high
token_estimate: 18.7M        # tổng token dự kiến, ví dụ 20M; số gợi ý: scripts/token-usage.py estimate (docs/ops/token-usage.md)
blocking_points: [ads, analytics] # các điểm chặn bị chạm, ví dụ [ads, sdk]
run_order:                   # AI điền khi lập danh sách chạy
reviewer: Nhật               # người duyệt
cross_reviewer: Nhật         # bắt buộc khi risk_level là high
approved_at: 2026-12-03
lane:                        # để trống: phiên tự chạy; quick: đường làm nhanh có người theo dõi (ADR-0048)
---

# PLAN T-013: SAO LƯU MỘT DỰ ÁN VÀ KHÔI PHỤC TỪ FILE

## 1. Tóm tắt

Nối mục "Back up to a file" của menu dự án và nút nhập file trên thanh trên của `:feature:projects` với `ProjectBackup` có sẵn của `:core:project` (plan T-003: `export`, `restore` có tiến độ, hủy được, không để lại dự án dở). Bộ chọn file của hệ thống (`ActivityResultContracts.CreateDocument`, `OpenDocument`) mở từ `ProjectsRoute` qua một lớp mỏng `ProjectsFilePickers` để test thay được; `ProjectsViewModel` giữ việc sao lưu (thông báo "Backup saved", lỗi có "Retry", dấu hiệu đang ghi) và việc khôi phục (`RestoreUi`: đang khôi phục, lỗi), ghi `backup_export`, `backup_restore` khi thành công. Hộp thoại đang khôi phục có `restore_mrec` qua `ProjectsAdSlots`, nội dung cuộn được ở 360 × 640. Có lối vào cho T-017 (`NavController.restoreBackupInProjects`), không có chỗ gọi trong `:app` ở task này. Kiểm chứng bằng unit test ViewModel, test giao diện Robolectric, screenshot test cùng tên bốn ảnh thiết kế `restoring`, `restore-error`.

## 2. Hiểu yêu cầu

Ticket xử lý các kịch bản sau trong `features/projects/spec.md`:

| Kịch bản | Tiêu chí chấp nhận | Cách hiểu của AI |
| --- | --- | --- |
| KB-8 | Bấm "Back up to a file" thì bộ chọn file mở để lưu, tên gợi ý là tên dự án + ".frameloop"; không hỏi quyền | `CreateDocument("application/octet-stream")` với `BackupFileNames.forProject(name)`; bộ chọn của hệ thống không cần quyền (spec mục 6) |
| KB-8 | Lưu xong thì thông báo ngắn "Backup saved", tự ẩn, không nút | `SnackbarDuration.Short`, không `actionLabel`; ghi `backup_export` (`source=projects`, `project_count=1`) |
| KB-8 | Khôi phục file vừa sao lưu được dự án giống hệt | Đã kiểm ở `:core:project` (`DefaultProjectBackupTest`, plan T-003); ở đây kiểm ViewModel truyền đúng id và uri xuống `ProjectsRepository` |
| KB-8 | Đóng bộ chọn không lưu thì không có gì xảy ra | Kết quả `null` của launcher: không gọi repository, không thông báo |
| KB-8, đặc biệt | Ghi file thất bại thì "Couldn't save the backup. Try again." có "Retry"; dự án không đổi | `NO_SPACE`, `WRITE_FAILED`: lời này, "Retry" ghi lại vào cùng uri (quyền tạm của bộ chọn còn trong process). `TOO_LARGE`, `NOTHING_TO_EXPORT` thử lại luôn lỗi: lời riêng, không có "Retry". Thông báo ở lại tới khi người dùng trả lời (mục 8, câu 6) |
| KB-8, đặc biệt | Dự án lớn thì có dấu hiệu đang ghi, người dùng vẫn ở danh sách | Thông báo không tự ẩn "Backing up “<tên>”…" theo đúng mẫu "Duplicating…" của T-012 (host riêng, nhường thông báo khác); chữ chưa có trong spec (mục 8, câu 1) |
| KB-9 | Bấm nút nhập thì bộ chọn file mở để chọn; không hỏi quyền | `OpenDocument` với `arrayOf("*/*")` (đuôi `.frameloop` không có kiểu MIME đăng ký; Drive có thể trả kiểu khác) |
| KB-9 | Chọn file hợp lệ thì hộp thoại "Restoring “<tên>”", "Keep the app open. This takes a few seconds.", thanh tiến độ, "<xong> of <tổng> frames", phần trăm, "Cancel" | `RestoreUi.Restoring` lấy từ `RestoreProgress` của core; phần trăm = `done * 100 / total` làm tròn xuống, `total = 0` thì 100% sau khi xong và 0% trước đó |
| KB-9 | File nhiều dự án thì tiêu đề ghi số dự án; tiến độ theo tổng khung | `BackupSummary.projectName == null` thì tiêu đề "Restoring <n> projects" (plurals; chữ chưa có nguyên văn trong spec, mục 8, câu 2) |
| KB-9 | Xong thì hộp thoại đóng, dự án mới đứng đầu, mở được | Core đặt `updatedAtMillis = now - index` nên dự án khôi phục đứng đầu; ViewModel chờ danh sách có id đầu tiên (giới hạn `SCROLL_WAIT_MILLIS`) rồi gửi `ScrollToTop`, như nhân bản |
| KB-9 | "Cancel" dừng, đóng hộp thoại, không còn dự án dở | Lần khôi phục dừng ở lời gọi tiến độ kế tiếp và core dọn thư mục `.restoring-*`; đã qua lời gọi cuối thì để core xong rồi xóa các dự án vừa tạo (mục 3.1); không ghi sự kiện |
| KB-9 | Đóng bộ chọn không chọn thì không có gì | Kết quả `null` |
| KB-9 | Khôi phục từ trạng thái trống thì chuyển sang có dự án | Tự có từ `repository.items`; có test |
| KB-9, đặc biệt | Dự án còn trong danh sách thì tạo dự án mới, không ghi đè | Core luôn cấp id mới; test ViewModel kiểm danh sách có cả hai |
| KB-9, đặc biệt | Chạm ngoài không đóng; nút quay lại như "Cancel" | `DialogProperties(dismissOnClickOutside = false, dismissOnBackPress = true, usePlatformDefaultWidth = false)`, `onDismissRequest = onRestoreCancel` |
| KB-9, đặc biệt | 360 × 640: nội dung cuộn được, "Cancel" luôn tới được | Phần trên (biểu tượng, tiêu đề, lời, tiến độ, quảng cáo) trong `verticalScroll`, hàng nút ghim đáy hộp thoại (spec câu 13) |
| KB-9, đặc biệt | Rời app rồi quay lại thì vẫn chạy; app bị đóng thì không còn dự án dở | Việc chạy trong `viewModelScope` (sống qua đổi cấu hình và lúc app ở nền khi process còn); process chết thì `DefaultProjectRepository` gọi `deleteAbandonedImports()` lúc mở lại (T-002, T-003); ViewModel không lưu việc đang chạy vào trạng thái khôi phục được |
| KB-9, đặc biệt | Hết chỗ thì dừng, không dự án dở, hộp thoại lỗi "Not enough space on your phone. Free up some space and try again." | `RestoreFailure.NO_SPACE` → `RestoreUi.Error(NO_SPACE)` |
| KB-10 | File không phải bản sao lưu hay hỏng: "Can't open this file", lời của spec, "Close", "Choose another file" | `NOT_A_BACKUP` → `RestoreUi.Error(NOT_A_BACKUP)` |
| KB-10 | "Close" đóng, danh sách giữ nguyên; "Choose another file" mở lại bộ chọn | `onRestoreErrorClose`, `onRestoreChooseAnother` (đóng lỗi rồi gửi `ProjectsEffect.PickRestoreFile` với cùng `source`) |
| KB-10 | Thất bại giữa chừng không để dự án dở | Core bảo đảm; test ViewModel kiểm danh sách không đổi sau `Failure` |
| KB-10, đặc biệt | File của bản mới hơn: "This backup was made with a newer version of Frameloop. Update the app and try again." | `NEWER_VERSION`; cùng tiêu đề và hai nút (spec câu 12: "dùng cùng hộp thoại, đổi lời") |
| KB-12 | Gập mở máy giữ việc khôi phục đang chạy và hộp thoại | Trạng thái ở ViewModel; có test dựng lại activity |
| Phạm vi ticket | Khôi phục gọi từ Cài đặt dùng cùng hộp thoại (cho T-017) | `NavController.restoreBackupInProjects(uri)` đặt uri vào `savedStateHandle` của mục `ProjectsDestination`; `projectsScreen` đọc một lần, xóa khóa, gọi `startRestore(uri, RestoreSource.SETTINGS)`; T-017 gọi hàm này từ `:app` |

Thiết kế tham chiếu: `features/projects/design/README.md`, các ảnh trong `design/screens/`: `ProjectsScreen_restoring_light`, `ProjectsScreen_restoring_dark`, `ProjectsScreen_restore-error_light`, `ProjectsScreen_restore-error_dark`; số liệu ở `design/context/` cùng tên (hộp thoại đang khôi phục 348 dp, lề 24/24/16/24, cách nhau 16, bo góc 20, nền `surfaceContainerHigh`, lớp tối 0.55 (mục 8, câu 10); hộp thoại lỗi 328 dp, nút "Close" chữ `primary`, nút "Choose another file" nền `primary`). Thông báo sao lưu xong, lỗi, đang ghi: thông báo ngắn chuẩn, không có frame riêng (spec mục 4).

ADR liên quan: ADR-0001 (feature chỉ phụ thuộc core), ADR-0003 (theo dõi cờ), ADR-0019 (log), ADR-0020 (screenshot theo thiết kế), ADR-0027 (sự kiện), ADR-0029, ADR-0031 (mục 3.5), ADR-0045 (quảng cáo qua `:core:ads`, MC-13).

## 3. Giải pháp

### 3.1. Cách làm

**Dữ liệu.** `ProjectsRepository` thêm hai hàm, `DefaultProjectsRepository` nhận `ProjectBackup` (Hilt đã cung cấp ở `BackupModule` của `:core:project`) và đổi chuỗi uri thành `Uri` bằng `Uri.parse`:

```kotlin
/** Writes the project to the file the user chose ([target] is the picker's uri as a string). Never throws IOException. */
suspend fun backUp(id: ProjectId, target: String): BackupExportResult
/** Restores every project of [source] as new projects (`ProjectBackup.restore`). Cancelling stops it, leaving nothing. */
suspend fun restore(source: String, onProgress: suspend (RestoreProgress) -> Unit): RestoreResult
```

ViewModel và test ViewModel chỉ thấy chuỗi, nên test ViewModel vẫn là JUnit thường (không cần `android.net.Uri`).

**Bộ chọn file.** `ProjectsFilePickers` (file mới `FilePickers.kt`) là interface hai hàm `createBackupFile(suggestedName: String)` và `openBackupFile()`. `ProjectsRoute` nhận tham số sau, test truyền bản giả ghi lại lời gọi và trả uri bằng tay:

```kotlin
filePickers: @Composable (
    onBackupFileCreated: (String?) -> Unit,
    onBackupFileOpened: (String?) -> Unit,
    onPickerUnavailable: () -> Unit,
) -> ProjectsFilePickers = { created, opened, unavailable -> rememberSystemFilePickers(created, opened, unavailable) }
```

Bản thật `rememberSystemFilePickers(onBackupFileCreated, onBackupFileOpened, onPickerUnavailable, onBeforePicker: (() -> Unit)? = null, onPickerResult: (() -> Unit)? = null)` dùng `rememberLauncherForActivityResult(CreateDocument(BackupFileNames.BACKUP_MIME_TYPE))` và `OpenDocument()` với `arrayOf("*/*")`. Cả hai bộ chọn chặn quảng cáo tự hiện như bộ chọn ảnh của `NewProjectRoute` (G-03 cách 1, `docs/ops/ads-guide.md`): `onBeforePicker` (mặc định `rememberAdSuppression()::hold`) gọi ngay trước `launch`, `onPickerResult` (mặc định `::release`) là dòng đầu của callback. `launch` nằm trong `try`; `ActivityNotFoundException` thì gọi `onPickerResult`, rồi `onPickerUnavailable`. `ProjectsRoute` khi đó xóa dự án đang chờ và gọi `viewModel.onPickerUnavailable()`: log `File picker unavailable`, hiệu ứng `ShowMessage(ProjectsMessage.PICKER_UNAVAILABLE)` (chữ: mục 8, câu 8).

Dự án đang chờ sao lưu giữ trong `rememberSaveable` của `ProjectsRoute` dưới dạng hai `String?` (`id.value` và tên, lưu được trong `Bundle` không cần `Saver`), để kết quả về sau khi activity dựng lại vẫn biết dự án nào; nguồn của lần mở bộ chọn khôi phục (`projects` hay `settings`, khi "Choose another file") cũng giữ ở đó.

**Sao lưu (KB-8).** Luồng: `onMenuBackUp` đóng menu và gửi `ProjectsEffect.BackUpProject(id, name)` như hiện nay, khi không có bản sao lưu nào đang mở (dưới đây); `ProjectsRoute` nhận hiệu ứng này thì gọi `pickers.createBackupFile(BackupFileNames.forProject(name))` thay vì gọi callback hay hiện "Coming soon". Kết quả `null` thì `ProjectsRoute` xóa dự án đang chờ và không gọi ViewModel; có uri thì `viewModel.onBackupFileChosen(id, name, uri)` (`uri: String`, không null):

- **Một trạng thái cho cả màn**, trong `ProjectsMenuState.backup: BackupUi = BackupUi.None`:

  ```kotlin
  /** The one backup of the screen. A failed one stays until the user answers it. */
  sealed interface BackupUi {
      data object None : BackupUi
      data class Writing(val id: ProjectId, val name: String) : BackupUi
      data class Failed(val id: ProjectId, val name: String, val target: String, val kind: BackupErrorKind, val attempt: Int) : BackupUi
  }
  enum class BackupErrorKind { WRITE_FAILED, TOO_LARGE, UNREADABLE }
  ```

- **Chỉ bắt đầu khi `None`.** `CreateDocument` tạo file rỗng ngay khi người dùng chọn chỗ, nên không được bỏ yêu cầu sau lúc đó. Khi trạng thái khác `None`, mục "Back up to a file" của mọi dự án mờ đi và không bấm được (`backUpEnabled`), và `onMenuBackUp` chỉ đóng menu, log `Backup not started: one is open`. `ProjectsRoute` bỏ qua `BackUpProject` thứ hai khi đã có dự án đang chờ (bộ chọn đang mở). Vì vậy không có hai bản sao lưu cùng lúc, không cần hàng chờ, và "Backup saved" của dự án này không đè được lỗi của dự án khác. Nếu `onBackupFileChosen` vẫn được gọi lúc khác `None`, người dùng thấy thông báo ngắn "Couldn't save the backup. Try again." (`ProjectsMessage.BACKUP_NOT_SAVED`), không im lặng bỏ qua.
- `onBackupFileChosen` đặt `Writing` rồi gọi `repository.backUp`. `Success` → `None`, `ShowMessage(BACKUP_SAVED)`, `analytics.log(AnalyticsEvent("backup_export", mapOf("source" to "projects", "project_count" to "${result.projectCount}")))`, log `Backup done`. `Failure` → `Failed`, log `Backup failed: <reason>`, không ghi sự kiện; `NO_SPACE`, `WRITE_FAILED` → `WRITE_FAILED`, `TOO_LARGE` → `TOO_LARGE`, `NOTHING_TO_EXPORT` → `UNREADABLE`.
- **Thông báo của trạng thái** dùng một host riêng cạnh host "Duplicating…" (`ProjectsSnackbars`), nhường mọi thông báo ngắn rồi hiện lại; khi "Duplicating…" đang hiện thì chờ nó. `Writing`: "Backing up “<tên>”…". `Failed`: `SnackbarDuration.Indefinite`, `withDismissAction = true` (nút đóng); `WRITE_FAILED` ghi "Couldn't save the backup. Try again." và có `actionLabel = "Retry"`; `TOO_LARGE` ghi `projects_backup_too_large`; `UNREADABLE` ghi `projects_cannot_open` có sẵn; hai loại sau không có "Retry". "Retry" → `onBackupRetry()` (`Writing` lại với cùng `target`); nút đóng → `onBackupErrorDismissed()` (`None`). `ProjectsScreen` nhận hai callback này, mặc định rỗng. Thông báo không tự ẩn vì menu hay hộp thoại có thể đang che nó lúc lỗi xảy ra. `attempt` tăng mỗi lần `backUp` trả lỗi và là một phần khóa của `LaunchedEffect`: "Retry" lỗi lại ngay thì `Writing` có thể không kịp thành một khung hình, và `Failed` mới phải khác `Failed` cũ để thông báo hiện lại; nếu không, các mục menu mờ mà không còn nút nào để trả lời.
- **Việc khác trên dự án đang sao lưu.** Core bỏ qua tệp không còn mà vẫn báo thành công, nên mọi việc xóa tệp của dự án phải chờ (đo ở mục 4.1: xóa giữa chừng cho bản sao lưu còn 2 trên 6 khung, kết quả vẫn là `Success`):
  - **Xóa:** chặn khi `backup` là `Writing` hay `Failed` của chính dự án đó, vì lỗi có thể chưa được thấy. Mục "Delete" mờ đi (`deleteEnabled`); `onMenuDelete` và `onDeleteConfirm` cũng kiểm. Hộp thoại xóa của dự án đó đang mở lúc bắt đầu ghi thì `onBackupFileChosen` đóng nó.
  - **Mở để vẽ:** chặn khi `Writing`, vì sửa có thể xóa khung. `onProjectClick` (cả "Open" của menu) gửi `ShowMessage(BACKUP_RUNNING)`. Màn vẽ chưa có (T-018), nhưng chặn ở đây thì T-018 không phải nhớ.
  - **Đổi tên, nhân bản:** vẫn được. Đổi tên chỉ ghi `project.json`, mà bản sao lưu đã đọc nó lúc đầu (đo: đủ 6 khung, bản sao lưu giữ tên cũ); nhân bản chỉ đọc.
- `ProjectMenuSheet` và `ProjectMenuContent` thêm `backUpEnabled: Boolean = true`, `deleteEnabled: Boolean = true`. Chữ ".frameloop" bên phải mờ cùng mục (`MenuItem` đang để nó màu `onSurfaceVariant` cố định).
- Hằng sự kiện trong `companion object` của ViewModel: `EVENT_BACKUP_EXPORT = "backup_export"`, `EVENT_BACKUP_RESTORE = "backup_restore"`, `PARAM_SOURCE = "source"`, `PARAM_PROJECT_COUNT = "project_count"`; giá trị nguồn từ `RestoreSource`/hằng `SOURCE_PROJECTS = "projects"`, `SOURCE_SETTINGS = "settings"` (`scripts/ads-plan.py` đọc hằng `EVENT_`).

**Khôi phục (KB-9, KB-10).** `ProjectsUiState.kt` thêm:

```kotlin
enum class RestoreSource { PROJECTS, SETTINGS }
enum class RestoreErrorKind { NOT_A_BACKUP, NEWER_VERSION, NO_SPACE, WRITE_FAILED }
sealed interface RestoreUi {
    data object None : RestoreUi
    /** [projectName] null and [projectCount] above 1: a file of several projects. [summaryKnown] false until the manifest is read. */
    data class Restoring(val projectName: String?, val projectCount: Int, val doneFrames: Int, val totalFrames: Int, val summaryKnown: Boolean) : RestoreUi
    data class Error(val kind: RestoreErrorKind, val source: RestoreSource) : RestoreUi
}
```

`ProjectsViewModel.restoreState: StateFlow<RestoreUi>` (một `MutableStateFlow`, không phụ thuộc người theo dõi, nên việc chạy không dừng khi màn không thu thập). Hàm:

- `startRestore(source: String, origin: RestoreSource)`: đang `Restoring` thì bỏ qua; đặt `Restoring(summaryKnown = false, …)` ngay (hộp thoại hiện ngay, có "Cancel", trước khi đọc xong manifest, vì đọc file trên Drive có thể chậm; mục 8, câu 3), rồi `viewModelScope.launch { repository.restore(source) { p -> … } }`. `onProgress` chạy trên luồng IO, và core chỉ kiểm hủy sau lời gọi đó, nên một tiến độ có thể về sau "Cancel". Vì vậy mỗi lần khôi phục có số `run` (biến `@Volatile restoreRun`, tăng trước khi đặt `Restoring` và trong `onRestoreCancel()`), dùng cho cả tiến độ lẫn kết quả. `onProgress` thấy `run != restoreRun` thì ném `CancellationException`. Không so `Job`: trên `Main.immediate` coroutine có thể xong trước khi biến `Job` được gán, và kết quả đúng bị bỏ (đo ở mục 4.1). Tiến độ ghi bằng `_restoreState.update { if (run == restoreRun && it is Restoring) Restoring(p.summary.projectName, p.summary.projectCount, p.doneFrames, p.summary.totalFrames, true) else it }`.
- `Success(ids)` → `None`; `backup_restore` (`source` = `projects`/`settings`, `project_count = ids.size`); log `Restore done: <n> projects`; rồi chờ `withTimeoutOrNull(SCROLL_WAIT_MILLIS) { items.firstOrNull { it.firstOrNull()?.id in ids } }` và gửi `ScrollToTop` khi thấy. Dùng `firstOrNull`, không `first`: luồng kết thúc sớm (fake hay luồng hữu hạn) trả `null` thay vì ném `NoSuchElementException` (bài học của FB-20261127-01).
- `Failure(reason)` → `Error(kind, origin)`; log `Restore failed: <reason>`; không ghi sự kiện.
- `onRestoreCancel()`: tăng `restoreRun`, đặt `None`, log `Restore cancelled`. **Không hủy coroutine**: core ghi dự án vào kho trong đoạn không hủy được, và hủy lúc đó làm mất danh sách id, nên dự án ở lại. Thay vào đó, lần khôi phục cũ dừng ở lời gọi `onProgress` kế tiếp (core bỏ thư mục tạm); đã qua lời gọi cuối thì nó chạy hết, và `Success(ids)` có `run` cũ làm ViewModel gọi `repository.delete` cho từng id, log `Restored projects removed after cancel`, không sự kiện, không `ScrollToTop`. Đã thử hủy trước từng lời gọi tiến độ và sau lời gọi cuối: lần nào danh sách cũng như trước, không còn thư mục tạm (mục 4.1). Chỉ xóa id có trong `Success(ids)` của chính lần đó, không so danh sách trước và sau; `delete` trả `Failure` thì log cảnh báo `Restored project not removed: <reason>`. Thẻ mới có thể hiện thoáng qua trước khi bị xóa; hệ thống đóng app đúng giữa lúc đó thì dự án ở lại, đầy đủ. Khởi động lần khôi phục khác ngay sau "Cancel" là được, vì core cho hai lần chạy cùng lúc.
- `onRestoreErrorClose()` → `None`; `onRestoreChooseAnother()` → `None` rồi `ProjectsEffect.PickRestoreFile(source)`; nút nhập trên thanh trên gọi thẳng `pickers.openBackupFile()` với nguồn `PROJECTS`.

ViewModel không chờ cờ nào: các cờ vẫn chỉ đọc trong `combine` của `uiState` như hiện nay. Không thêm `first { … }` trên luồng cờ (FB-20261127-01); test ở mục 4 dựng ViewModel với luồng cờ đã kết thúc (`flowOf(true)`) để khóa điều này.

**Giao diện.** File mới `RestoreDialogs.kt` (không import `:core:ads`, như `ProjectDialogs.kt`):

- `RestoreProgressDialog(state: RestoreUi.Restoring, ad: @Composable (Modifier) -> Unit, onCancel)`: `Dialog` với `DialogProperties` ở mục 2. Nội dung cửa sổ là `BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter)`; thẻ cách đáy `((maxHeight - 312.dp - reservedAd) / 2).coerceAtLeast(0.dp)`. 312 dp là chiều cao thẻ của thiết kế không có quảng cáo (562 - 250); `reservedAd` là chiều cao lớn nhất mà khe quảng cáo từng có trong hộp thoại này (`remember`, đo bằng `onSizeChanged` trên `Box` bọc `ad`). Nhờ vậy thẻ nằm giữa màn cả khi có lẫn không có quảng cáo, và khi nội dung hay quảng cáo đổi chiều cao sau đó thì **mép trên** di chuyển, "Cancel" đứng yên (đo ở mục 4.1; căn giữa bình thường thì "Cancel" dời tới 125 dp và quảng cáo trượt vào chỗ ngón tay đang nhắm). Khi vị trí quảng cáo đang bật, "Cancel" chỉ dời một lần, ở khung hình thứ hai sau khi mở, trước khi có quảng cáo nào nạp được. Thẻ là `Modifier.padding(horizontal = 6.dp).widthIn(max = 348.dp).fillMaxWidth()` (348 dp ở 360 dp còn lề 6 dp, để vùng trong đủ 300 dp cho MREC, `ads-guide.md`: chỗ hẹp hơn 300 dp thì MREC không hiện), nền `surfaceContainerHigh`, bo 20 dp, lề 24/24/16/24; `Column` có phần cuộn (`weight(1f, fill = false)` + `verticalScroll`): biểu tượng `ic_restore` 28 dp màu `primary`, tiêu đề `titleLarge`, lời `bodyMedium` `onSurfaceVariant`, `ProgressBar` của `:core:designsystem` (8 dp), hàng "<xong> of <tổng> frames" bên trái và "<p>%" bên phải (`labelMedium`; số khung màu `onSurfaceVariant`, phần trăm màu `onSurface`), khoảng 16 dp, rồi `ad(Modifier)` là phần tử cuối của phần cuộn; dưới phần cuộn và **ngoài** nó là khoảng 16 dp rồi hàng nút ghim đáy có lề trên 8 dp, nút chữ "Cancel" (`TextButton` truyền `colors` rõ, chữ `primary`) căn phải. Khi `summaryKnown = false`: tiêu đề "Restoring…", thanh ở 0, không có hàng số. Nhờ khoảng 16 + 8 dp nằm ngoài phần cuộn, phần quảng cáo đang thấy luôn cách nút "Cancel" 24 dp, đã cuộn hay chưa (spec mục 5; đo ở mục 4.1: đặt 16 dp trong phần cuộn thì chỉ còn 18 dp).
- `RestoreErrorDialog(kind, onClose, onChooseAnother)`: `BasicAlertDialog` như `ProjectDialogs.kt`, thẻ 328 dp tối đa, biểu tượng `ic_error` 28 dp màu `error`, tiêu đề "Can't open this file", lời theo `kind`, hai nút "Close" (`TextButton`, `colors` rõ, chữ `primary`) và "Choose another file" (`Button` nền `primary`). Không có quảng cáo.
- `ProjectsScreen` thêm tham số `restoreState: RestoreUi = RestoreUi.None`, `onRestoreCancel`, `onRestoreErrorClose`, `onRestoreChooseAnother` (mặc định rỗng), vẽ hộp thoại sau `ProjectOverlay`; `ProjectsAdSlots` thêm `@Composable fun RestoreAd(modifier: Modifier)`, `DefaultProjectsAdSlots.RestoreAd` gọi `AdSlot(AdPlacement.RESTORE_MREC, modifier)`. `projectsInContentAds()` đã có `RESTORE_MREC` (T-010), không đổi.
- Ánh xạ chữ: `NOT_A_BACKUP` → `projects_restore_error_damaged`; `NEWER_VERSION` → `projects_restore_error_newer`; `NO_SPACE` → `projects_message_no_space` (có sẵn, cùng chữ của spec câu 12); `WRITE_FAILED` → `projects_restore_error_failed` (chữ chưa có trong spec, mục 8, câu 4).

**Biểu tượng.** Bộ icon lõi không có hai biểu tượng của thiết kế (`restore`, `error`). Thêm hai vector Material Symbols Rounded (Apache 2.0; `restore` là biểu tượng `history`), 24 dp, `viewportWidth`/`viewportHeight` 960, không có `android:tint`, một `path` `fillColor="@android:color/white"` (tọa độ dương, không cần `group` như `ic_upload_file.xml`), `pathData`:

- `ic_restore.xml`: `M480,840Q354,840 257,763.5Q160,687 131,568Q127,553 137,540.5Q147,528 164,526Q180,524 193,532Q206,540 211,556Q235,646 310,703Q385,760 480,760Q597,760 678.5,678.5Q760,597 760,480Q760,363 678.5,281.5Q597,200 480,200Q411,200 351,232Q291,264 250,320L320,320Q337,320 348.5,331.5Q360,343 360,360Q360,377 348.5,388.5Q337,400 320,400L160,400Q143,400 131.5,388.5Q120,377 120,360L120,200Q120,183 131.5,171.5Q143,160 160,160Q177,160 188.5,171.5Q200,183 200,200L200,254Q251,190 324.5,155Q398,120 480,120Q555,120 620.5,148.5Q686,177 734.5,225.5Q783,274 811.5,339.5Q840,405 840,480Q840,555 811.5,620.5Q783,686 734.5,734.5Q686,783 620.5,811.5Q555,840 480,840ZM520,464L620,564Q631,575 631,592Q631,609 620,620Q609,631 592,631Q575,631 564,620L452,508Q446,502 443,494.5Q440,487 440,479L440,320Q440,303 451.5,291.5Q463,280 480,280Q497,280 508.5,291.5Q520,303 520,320L520,464Z`
- `ic_error.xml`: `M480,680Q497,680 508.5,668.5Q520,657 520,640Q520,623 508.5,611.5Q497,600 480,600Q463,600 451.5,611.5Q440,623 440,640Q440,657 451.5,668.5Q463,680 480,680ZM480,520Q497,520 508.5,508.5Q520,497 520,480L520,320Q520,303 508.5,291.5Q497,280 480,280Q463,280 451.5,291.5Q440,303 440,320L440,480Q440,497 451.5,508.5Q463,520 480,520ZM480,880Q397,880 324,848.5Q251,817 197,763Q143,709 111.5,636Q80,563 80,480Q80,397 111.5,324Q143,251 197,197Q251,143 324,111.5Q397,80 480,80Q563,80 636,111.5Q709,143 763,197Q817,251 848.5,324Q880,397 880,480Q880,563 848.5,636Q817,709 763,763Q709,817 636,848.5Q563,880 480,880ZM480,800Q614,800 707,707Q800,614 800,480Q800,346 707,253Q614,160 480,160Q346,160 253,253Q160,346 160,480Q160,614 253,707Q346,800 480,800ZM480,480Q480,480 480,480Q480,480 480,480Q480,480 480,480Q480,480 480,480Q480,480 480,480Q480,480 480,480Q480,480 480,480Q480,480 480,480Z`

**Điều hướng.** `ProjectsRoute` và `projectsScreen()` bỏ tham số `onImport` và `onBackUpProject` (nút nhập và sao lưu giờ chạy trong feature); `AppNavHost.kt` bỏ dòng `onImport = null` và chữ "restore T-013" trong chú thích ngay trên `projectsScreen(...)`. `ProjectsNavigation.kt` thêm:

```kotlin
/**
 * Goes back to the project list and restores [uri] there with its restore dialog (T-017, source "settings"). False,
 * doing nothing, when the list is not on the back stack (its flag is off).
 */
fun NavController.restoreBackupInProjects(uri: String): Boolean
```

Hàm lấy `getBackStackEntry<ProjectsDestination>()` trước. `AppNavHost` bỏ màn danh sách khỏi back stack khi cờ `PROJECTS` tắt, và lời gọi đó ném `IllegalArgumentException` (mục 4.1): bắt lỗi, trả `false`, không điều hướng. Có mục thì `popBackStack<ProjectsDestination>(inclusive = false)`, đặt `entry.savedStateHandle[RESTORE_REQUEST_KEY] = uri`, trả `true`. T-017 quyết điều Cài đặt báo khi nhận `false`. Phần nhận yêu cầu:

- `ProjectsNavigation.kt` có `internal val NavBackStackEntry.restoreRequests: StateFlow<String?>` (`savedStateHandle.getStateFlow(RESTORE_REQUEST_KEY, null)`) và `internal fun NavBackStackEntry.clearRestoreRequest()` (đặt khóa về `null`).
- `ProjectsRoute` nhận hai tham số `restoreRequest: String? = null` và `onRestoreRequestConsumed: () -> Unit = {}`; `LaunchedEffect(restoreRequest)`: khác `null` thì gọi `onRestoreRequestConsumed()` trước rồi `viewModel.startRestore(restoreRequest, RestoreSource.SETTINGS)`. Khóa bị xóa trước khi khôi phục chạy, nên dựng lại activity không chạy lại.
- `projectsScreen()` chỉ truyền `entry.restoreRequests.collectAsStateWithLifecycle()` và `entry::clearRestoreRequest` vào hai tham số đó.

Hai phần đầu có test JVM: một `NavHost` thật với `rememberNavController()` cho hàm điều hướng và hai hàm của `NavBackStackEntry`, và test mức Route (mục 4). Chỉ việc truyền hai đối số trong `projectsScreen()` không có test, vì hàm đó dùng `hiltViewModel()`; T-017 kiểm luồng đủ khi nối Cài đặt.

Task này không gọi hàm từ `:app` (T-017 gọi).

**Chữ mới** (`res/values/strings.xml`, bản tiếng Việt ở `res/values-vi/strings.xml`): `projects_backup_saved` "Backup saved"; `projects_backup_failed` "Couldn't save the backup. Try again."; `projects_backup_retry` "Retry"; `projects_backup_too_large` "This project is too large to back up." (mục 8, câu 6); `projects_backup_running` "Wait for the backup to finish." (mục 8, câu 11); `projects_backing_up` "Backing up “%1$s”…"; `projects_restoring_title` "Restoring “%1$s”"; `projects_restoring_title_many` (plurals) "Restoring %1$d projects"; `projects_restoring_title_unknown` "Restoring…"; `projects_restoring_body` "Keep the app open. This takes a few seconds."; `projects_restoring_frames` "%1$d of %2$d frames"; `projects_restoring_percent` `%1$d%%` (`translatable="false"`); `projects_restoring_cancel` "Cancel"; `projects_restore_error_title` "Can't open this file"; `projects_restore_error_damaged` "This file is not a Frameloop backup, or it is damaged. Your other projects are safe."; `projects_restore_error_newer` "This backup was made with a newer version of Frameloop. Update the app and try again."; `projects_restore_error_failed` "Couldn't restore the backup. Try again."; `projects_picker_unavailable` "Couldn't open the file picker." (mục 8, câu 8); `projects_restore_error_close` "Close"; `projects_restore_error_choose` "Choose another file". Không chuỗi nào đi cùng con trượt; con số duy nhất là phần trăm và số khung (giá trị lớn nhất 100% = khôi phục xong).

Mẫu làm theo: menu và "Duplicating…" của T-012 (`ProjectsViewModel`, `ProjectsSnackbars`), quảng cáo qua tham số `ProjectsAdSlots` của T-010, bộ chọn ảnh `PickVisualMedia` của T-011 (`NewProjectScreen.kt`), sự kiện `project_create` của T-011.

### 3.2. Danh sách file

| Thao tác | Đường dẫn | Nội dung thay đổi |
| --- | --- | --- |
| Sửa | `feature/projects/src/main/kotlin/com/vgl/draw/animation/feature/projects/data/ProjectsRepository.kt` | Thêm `backUp`, `restore` |
| Sửa | `feature/projects/src/main/kotlin/com/vgl/draw/animation/feature/projects/data/DefaultProjectsRepository.kt` | Nhận `ProjectBackup`, cài hai hàm bằng `Uri.parse` |
| Sửa | `feature/projects/src/main/kotlin/com/vgl/draw/animation/feature/projects/ProjectsUiState.kt` | `RestoreSource`, `RestoreErrorKind`, `RestoreUi`; `BackupUi`, `BackupErrorKind`, `ProjectsMenuState.backup`; `ProjectsEffect.PickRestoreFile(source)`; `ProjectsMessage.BACKUP_SAVED`, `BACKUP_NOT_SAVED`, `BACKUP_RUNNING`, `PICKER_UNAVAILABLE`; KDoc của `BackUpProject` |
| Sửa | `feature/projects/src/main/kotlin/com/vgl/draw/animation/feature/projects/ProjectsViewModel.kt` | `onBackupFileChosen`, `onBackupRetry`, `onBackupErrorDismissed`, chặn xóa và mở dự án đang sao lưu, `onPickerUnavailable`, `restoreState`, `startRestore`, `onRestoreCancel`, `onRestoreErrorClose`, `onRestoreChooseAnother`, hai sự kiện, log; bỏ `@Suppress("unused")` của `analytics` |
| Sửa | `feature/projects/src/main/kotlin/com/vgl/draw/animation/feature/projects/ProjectMenuSheet.kt` | `backUpEnabled`, `deleteEnabled` (mặc định `true`); chữ bên phải mờ cùng mục |
| Sửa | `feature/projects/src/main/kotlin/com/vgl/draw/animation/feature/projects/ProjectsScreen.kt` | Route: bộ chọn, `rememberSaveable` dự án chờ, bỏ `onImport`, `onBackUpProject`, thêm `restoreRequest`, `onRestoreRequestConsumed`; Screen: tham số khôi phục, hộp thoại, host của trạng thái sao lưu |
| Tạo | `feature/projects/src/main/kotlin/com/vgl/draw/animation/feature/projects/RestoreDialogs.kt` | `RestoreProgressDialog`, `RestoreErrorDialog`, tag test |
| Tạo | `feature/projects/src/main/kotlin/com/vgl/draw/animation/feature/projects/FilePickers.kt` | `ProjectsFilePickers`, `rememberSystemFilePickers` (chặn quảng cáo tự hiện quanh bộ chọn) |
| Sửa | `feature/projects/src/main/kotlin/com/vgl/draw/animation/feature/projects/ProjectsAds.kt` | `ProjectsAdSlots.RestoreAd`, mặc định `AdSlot(AdPlacement.RESTORE_MREC)` |
| Sửa | `feature/projects/src/main/kotlin/com/vgl/draw/animation/feature/projects/navigation/ProjectsNavigation.kt` | Bỏ `onImport`, `onBackUpProject`; `NavController.restoreBackupInProjects`, `RESTORE_REQUEST_KEY`, `NavBackStackEntry.restoreRequests`, `clearRestoreRequest`; truyền yêu cầu vào `ProjectsRoute` |
| Tạo | `feature/projects/src/main/res/drawable/ic_restore.xml` | Biểu tượng hộp thoại đang khôi phục (mục 3.1) |
| Tạo | `feature/projects/src/main/res/drawable/ic_error.xml` | Biểu tượng hộp thoại lỗi (mục 3.1) |
| Sửa | `feature/projects/src/main/res/values/strings.xml` | Chữ mới ở mục 3.1 |
| Sửa | `feature/projects/src/main/res/values-vi/strings.xml` | Bản tiếng Việt của chữ mới |
| Sửa | `app/src/main/kotlin/com/vgl/draw/animation/navigation/AppNavHost.kt` | Bỏ `onImport = null` khỏi lời gọi `projectsScreen`, sửa chú thích ngay trên nó |
| Sửa | `feature/projects/src/test/kotlin/com/vgl/draw/animation/feature/projects/FakeProjectsRepository.kt` | `backUp`, `restore` giả (kết quả đặt trước, `CompletableDeferred` để giữ khôi phục đang chạy, ghi tiến độ, giữ `lastOnProgress` để test gọi muộn); dùng lại `NoAnalytics` có sẵn (đã ghi `events`); `FakeFeatureFlags` thêm cách dựng luồng hữu hạn `flowOf(value)` |
| Sửa | `feature/projects/src/test/kotlin/com/vgl/draw/animation/feature/projects/FakeProjectsAdSlots.kt` | `RestoreAd` vẽ khung giả 300 × 250 có tag `fake_restore_mrec` |
| Tạo | `feature/projects/src/test/kotlin/com/vgl/draw/animation/feature/projects/FakeFilePickers.kt` | `ProjectsFilePickers` giả ghi tên gợi ý, số lần mở, trả uri bằng tay, báo không mở được; `FakeResultRegistry` (`ActivityResultRegistry` giả: ghi `requestCode` của mỗi `launch`, trả kết quả ngay, trả sau bằng `dispatchResult`, hay ném `ActivityNotFoundException`) |
| Tạo | `feature/projects/src/test/kotlin/com/vgl/draw/animation/feature/projects/BackupRestoreViewModelTest.kt` | Unit test ViewModel (mục 4) |
| Tạo | `feature/projects/src/test/kotlin/com/vgl/draw/animation/feature/projects/RestoreDialogTest.kt` | Test giao diện Robolectric hộp thoại và Route |
| Tạo | `feature/projects/src/test/kotlin/com/vgl/draw/animation/feature/projects/RestoreScreenshotTest.kt` | Năm ảnh chuẩn dưới |
| Tạo | `feature/projects/src/test/kotlin/com/vgl/draw/animation/feature/projects/FilePickersTest.kt` | Bản thật mở `ACTION_CREATE_DOCUMENT`, `ACTION_OPEN_DOCUMENT` (`createAndroidComposeRule<ComponentActivity>`, `shadowOf(activity).nextStartedActivityForResult`); thứ tự chặn và nhả quảng cáo; không mở được |
| Tạo | `feature/projects/src/test/kotlin/com/vgl/draw/animation/feature/projects/navigation/ProjectsNavigationTest.kt` | `restoreBackupInProjects` trên `NavHost` thật |
| Sửa | `feature/projects/src/test/kotlin/com/vgl/draw/animation/feature/projects/data/DefaultProjectsRepositoryTest.kt` | `FakeProjectBackup` trong file; test `backUp`, `restore` truyền đúng `Uri` và id |
| Sửa | `feature/projects/src/test/kotlin/com/vgl/draw/animation/feature/projects/ProjectMenuTest.kt` | Viết lại hai test sao lưu (mục 3.5); bỏ `onImport`, `onBackUpProject` khỏi hàm `Route` của file; truyền `FakeFilePickers` |
| Sửa | `feature/projects/src/test/kotlin/com/vgl/draw/animation/feature/projects/ProjectsRouteTest.kt` | Viết lại `import_withoutDestination_showsComingSoon` (mục 3.5); bỏ `onImport = null` |
| Tạo | `feature/projects/src/test/screenshots/ProjectsScreen_restoring_light.png` | Ảnh chuẩn, cùng tên ảnh thiết kế |
| Tạo | `feature/projects/src/test/screenshots/ProjectsScreen_restoring_dark.png` | Ảnh chuẩn, cùng tên ảnh thiết kế |
| Tạo | `feature/projects/src/test/screenshots/ProjectsScreen_restore-error_light.png` | Ảnh chuẩn, cùng tên ảnh thiết kế |
| Tạo | `feature/projects/src/test/screenshots/ProjectsScreen_restore-error_dark.png` | Ảnh chuẩn, cùng tên ảnh thiết kế |
| Tạo | `feature/projects/src/test/screenshots/ProjectsScreen_restoring_small.png` | Khung 360 × 640, tên dài, có quảng cáo giả |
| Tạo | `docs/features/projects/design/review/ProjectsScreen_restoring_light_compare.png` | Do `scripts/design-compare.sh projects` sinh |
| Tạo | `docs/features/projects/design/review/ProjectsScreen_restoring_dark_compare.png` | Do `scripts/design-compare.sh projects` sinh |
| Tạo | `docs/features/projects/design/review/ProjectsScreen_restore-error_light_compare.png` | Do `scripts/design-compare.sh projects` sinh |
| Tạo | `docs/features/projects/design/review/ProjectsScreen_restore-error_dark_compare.png` | Do `scripts/design-compare.sh projects` sinh |
| Sửa | `docs/features/projects/design/review/summary.md` | Do `scripts/design-compare.sh projects` sinh lại |

`design/review/` là tệp sinh để người xem. Nơi nhắc tên `summary.md` không bị ảnh hưởng: `scripts/design-compare/DesignCompare.java` sinh tệp; `.github/workflows/device-session.yml` và `scripts/device-session.sh` nói tới `summary.md` của phiên thử; `scripts/tests/run.sh` dùng thư mục tạm riêng.

`ProjectsScreen.kt` và `ProjectsAds.kt` là file mà `ProjectsAdsTest`, `ProjectsScreenTest`, `ProjectMenuScreenshotTest`, `ProjectsScreenScreenshotTest` dựng màn qua tham số mặc định: tham số mới đều có mặc định, nên các file đó không đổi; `ProjectsAdsTest`, `ProjectsScreenTest`, các lớp screenshot gọi `ProjectsScreen(onImport = {})`, không gọi `ProjectsRoute`, nên không bị việc bỏ `onImport` của Route ảnh hưởng (đã `grep -rn "onImport\|onBackUpProject" feature/projects/src/test app/src`). Không ghi lại ảnh chuẩn nào đã có.

### 3.3. Cờ tính năng, quảng cáo, dữ liệu, quyền, thư viện

- Cờ tính năng: Không thêm. Sao lưu và khôi phục là một phần của màn danh sách, theo cờ `PROJECTS` có sẵn (cờ tắt thì cả màn được thay, KB-13). Không chờ cờ nào.
- Quảng cáo: `restore_mrec` (banner MREC, spec mục 5, đã có trong `AdPlacement.RESTORE_MREC` và trong `projectsInContentAds()`), chỉ trong hộp thoại đang khôi phục, không trong hộp thoại lỗi; qua `AdSlot` của `:core:ads`. Không vị trí nào khác. Hai bộ chọn file chặn quảng cáo tự hiện bằng `rememberAdSuppression()` (G-03).
- Sự kiện phân tích: `backup_export` (`source=projects`, `project_count`), `backup_restore` (`source=projects|settings`, `project_count`), chỉ khi thành công (spec mục 6). Không ghi tên dự án hay uri.
- File R2: Không chạm.
- **Quyền truy cập:** Không thêm. `CreateDocument`/`OpenDocument` (Storage Access Framework) và `ContentResolver.openInputStream/openOutputStream` trên uri của bộ chọn dùng quyền tạm theo uri, không cần quyền nào từ API 26 tới 36 (spec mục 6); không thêm: `READ_EXTERNAL_STORAGE`, `WRITE_EXTERNAL_STORAGE`, `MANAGE_EXTERNAL_STORAGE`; không gọi `takePersistableUriPermission`.
- **Thư viện và SDK:** Không thêm. `androidx.activity:activity-compose` (`ActivityResultContracts`, `rememberLauncherForActivityResult`) đã có trên classpath biên dịch của `:feature:projects` (dùng ở `NewProjectScreen.kt`); `ProjectBackup` của `:core:project` đã là phụ thuộc của module; `AdSlot` của `:core:ads` đã là phụ thuộc (T-010); `androidx.navigation` (`NavController`, `savedStateHandle`) đã có qua plugin `template.android.feature`.

### 3.4. Phương án dự phòng

Không cần trong phiên. Khung MREC trong cửa sổ `Dialog` ở 360 dp đã chạy thử: có đủ 300 dp và gửi một lượt nạp (mục 4.1). Điều còn lại là quảng cáo thật của SDK có hiện trong cửa sổ đó không, chỉ thấy được trên máy thật sau merge (dòng máy thật ở mục 4); không hiện thì ghi phản hồi và sửa ở phiên bản plan sau, phiên tự chạy không đổi cách vẽ hộp thoại.

### 3.5. Hành vi đã có bị đổi

Từ `python3 scripts/existing-tests.py docs/features/projects/plans/T-013-sao-luu-khoi-phuc.md` (kết quả ở dưới bảng).

| Hành vi cũ | Hành vi mới (câu của mục 3.1) | Test có sẵn khẳng định hành vi cũ | Giữ, hay câu khẳng định mới |
| --- | --- | --- | --- |
| "Back up to a file" không có đích (callback `null`) thì hiện "Coming soon" | Luôn mở bộ chọn file để lưu; không còn "Coming soon" cho sao lưu | `ProjectMenuTest.backUp_withoutDestination_showsComingSoon` | Viết lại tại chỗ thành `backUp_opensCreatePickerWithFileName`: sau khi bấm `MENU_BACKUP`, `FakeFilePickers.createdNames == listOf("Walk cycle.frameloop")`, không có node chữ "Coming soon", menu đã đóng |
| "Back up to a file" có đích thì gọi `onBackUpProject(id, name)` | Route mở bộ chọn; uri trả về thì gọi `repository.backUp(id, uri)` | `ProjectMenuTest.backUp_withDestination_callsWithIdAndName` | Viết lại tại chỗ thành `backUp_pickerResult_backsUpProject`: bấm `MENU_BACKUP`, `FakeFilePickers.completeCreate("content://t/1")`, `repository.backUps == listOf(WALK to "content://t/1")`, có node chữ "Backup saved" |
| Nút nhập không có đích thì hiện "Coming soon" | Nút nhập mở bộ chọn file để chọn | `ProjectsRouteTest.import_withoutDestination_showsComingSoon` | Viết lại tại chỗ thành `import_opensOpenPicker`: bấm `ProjectsTestTags.IMPORT`, `FakeFilePickers.openCount == 1`, không có node chữ "Coming soon" |
| `onMenuBackUp` đóng menu, gửi `BackUpProject(id, name)` | Giữ nguyên khi `backup` là `None` (như trong test này) | `ProjectMenuViewModelTest.menuBackUp_emitsBackUpProjectAndCloses` | Giữ |
| `ProjectsRoute`/`projectsScreen` nhận `onImport`, `onBackUpProject` | Bỏ hai tham số | Mọi lời gọi `ProjectsRoute(onImport = null, …)` trong `ProjectsRouteTest`, hàm `Route` của `ProjectMenuTest` | Chỉ sửa phần dựng (bỏ đối số, truyền `FakeFilePickers`), không đổi câu khẳng định |

Nhóm "Cần xem trước" (32 test, phần lớn trùng chỉ vì chữ `List`): các test của `:feature:projects` trong nhóm này (`ProjectMenuTest.menu_showsHeaderAndFiveItems`, `menuSheet_isAtBottom`, `menuContent_bottomInsetAddedOnce`, `renameText_survivesRestore`, `small_menuFits`, `ProjectsAdsTest.emptyAd_belowLessonButton_36dp`, `emptyAd_withoutLessonButton_belowNewButton`, `gridAd_heightKeepsMediaFloor`, `small_emptyAdReachable`, `snackbar_duplicatingAboveBottomBar`, `ProjectsScreenTest.privacyButton_fitsTopBar_small`, `privacyButton_largeFont_notClipped`, `settingsOff_showsPrivacyButtonInPlaceOfSettings`, `small_emptyButtonsReachable`) đo menu, thanh trên, quảng cáo của trạng thái trống, lưới và vị trí thông báo "Duplicating…"; plan không đổi bố cục nào trong số đó (hộp thoại khôi phục là cửa sổ riêng, host "Backing up…" đặt cùng chỗ với host "Duplicating…"; `backUpEnabled`, `deleteEnabled` mặc định `true` nên menu trong các test cũ không đổi). Giữ. Các test còn lại của nhóm (`AdGalleryScreenTest`, `InListAdsTest`, `NativeAd*Test`, `CollapsibleNativeAdTest`, `GifPngExporterTest`) ở module khác, chỉ trùng chữ `List`. `ProjectsAdsTest.noFirstStrokeRule` quét `ProjectsScreen.kt`, `ProjectsAds.kt`, `ProjectsViewModel.kt`: code mới không dùng `DeviceSettingsRepository` hay `firstStrokeDrawn`. Giữ.

Các test khác mà script liệt kê (nhóm "Nên xem": `ProjectsScreenTest`, `ProjectsAdsTest`, `ProjectsInContentAdsTest`, `ProjectsScreenScreenshotTest`, `ProjectMenuScreenshotTest`, `ProjectsViewModelTest`, `DefaultProjectsRepositoryTest`, `ProjectsRouteTest`, `ProjectMenuTest`, `ProjectMenuViewModelTest`, `DefaultNewProjectRepositoryTest`; `AppNavigationBarTest` của `:app` chỉ dùng `ProjectsDestination`, plan không đổi; test ở module khác chỉ trùng tên chung như `List`, `None`, `Empty`) kiểm hành vi mà plan không đổi: tham số mới của `ProjectsScreen` có mặc định, `uiState` và `menuState` cũ không đổi giá trị (trường mới `backup` mặc định `None`), `ProjectsInContentAdsTest` vẫn thấy ba vị trí. Giữ.

## 4. Kiểm thử

Mọi test dưới viết trước code (bước 3) trong các file của mục 3.2; khung mặc định `w411dp-h891dp-xxhdpi`. Phần hàm phụ trợ trong file test (`FakeProjectsRepository`, `FakeProjectsAdSlots`, `FakeFilePickers`) vào commit test của bước 3 cùng chữ ký mới; interface `ProjectsRepository`, `ProjectsAdSlots`, `ProjectsFilePickers` vào commit test dưới dạng khai báo không thân (hàm của bản thật `TODO()`), để test biên dịch được và thất bại vì hành vi chưa có.

| Tiêu chí chấp nhận | Loại test | Tên test hoặc cách kiểm tra |
| --- | --- | --- |
| KB-8, lưu xong | Unit test | `BackupRestoreViewModelTest.backupChosen_success_showsSavedAndLogsEvent`: repo trả `Success(1)`; hiệu ứng `ShowMessage(BACKUP_SAVED)`; `NoAnalytics.events == listOf(AnalyticsEvent("backup_export", mapOf("source" to "projects", "project_count" to "1")))`; `repository.backUps == listOf(WALK to "content://t/1")`; Route `RestoreDialogTest.backupSaved_noAction`: khi đang hiện "Backup saved" thì không có node chữ "Retry" |
| KB-8, đóng bộ chọn | Compose UI test | `RestoreDialogTest.backupPickerCancelled_noMessage`: Route, bấm `MENU_BACKUP`, `FakeFilePickers.completeCreate(null)`, `advanceTimeBy(500)`: `repository.backUps` rỗng, không sự kiện, không node chữ "Backup saved" hay "Couldn't save the backup. Try again."; rồi trong cùng test bấm lại và `completeCreate("content://t/1")`: `repository.backUps` có đúng 1 (đối chứng) |
| Chặn quảng cáo tự hiện quanh bộ chọn file (G-03), mọi đường mở bộ chọn | Compose UI test | `FilePickersTest.create_holdsBeforeLaunchReleasesFirstInCallback` và `open_holdsBeforeLaunchReleasesFirstInCallback`: `rememberSystemFilePickers` trên `FakeResultRegistry`, `onBeforePicker`, `onPickerResult`, registry và callback cùng ghi vào một danh sách: `[hold, launch, release, result:content://t/1]`, và `[hold, launch, release, result:null]` khi đóng bộ chọn. Sao lưu, nút nhập và "Choose another file" đều đi qua `ProjectsFilePickers` (các test Route đếm bằng `FakeFilePickers`) |
| Không mở được bộ chọn file | Compose UI test | `FilePickersTest.launchFails_releasesAndReportsUnavailable`: registry ném `ActivityNotFoundException`, cho cả hai bộ chọn: `[hold, launch, release, unavailable]`, không ngoại lệ; `RestoreDialogTest.pickerUnavailable_showsMessage`: `FakeFilePickers` báo không mở được, có chữ "Couldn't open the file picker.", `repository.backUps` rỗng |
| KB-8, lỗi ghi | Unit test | `backupChosen_failure_staysFailedNoEvent`, chạy cho cả bốn `BackupExportFailure`: `menuState.value.backup` là `Failed` với `kind` đúng ánh xạ ở mục 3.1, không sự kiện; `backupRetry_writesSameUriAgain`: lần hai repo trả `Success`, `repository.backUps` có hai lần cùng `(WALK, "content://t/1")`, rồi `backup == None`, `ShowMessage(BACKUP_SAVED)` và đúng một sự kiện; `backupErrorDismissed_returnsToNone` |
| KB-8, lỗi ghi: "Retry" | Compose UI test | `RestoreDialogTest.backupFailed_showsRetry_andRetryCallsAgain`: Route, repo trả `Failure(NO_SPACE)` rồi `Success`; có chữ "Couldn't save the backup. Try again." và nút "Retry"; bấm "Retry" thì `repository.backUps.size == 2` và có chữ "Backup saved" |
| KB-8, "Retry" lỗi lại ngay | Compose UI test | `RestoreDialogTest.backupFailed_retryFailsAtOnce_showsAgain`: Route, repo trả `Failure(WRITE_FAILED)` ngay ở mọi lần; bấm "Retry": `repository.backUps.size == 2`, chữ lỗi và nút "Retry" vẫn hiện; bấm lần nữa thì `size == 3` |
| KB-8, màu nút "Retry" trên thông báo | Compose UI test (`@GraphicsMode(NATIVE)`) | `RestoreDialogTest.backupFailed_retryColorIsInversePrimary`: vẽ `decorView` ra `Bitmap` như `windowBitmap()` của `ProjectMenuTest`, lấy các điểm nét chữ trong `boundsInWindow` của node chữ "Retry" bằng cách của `ProjectMenuTest.inkColorsIn` (nền là `inverseSurface`, nền của `Snackbar`), số điểm ≥ `MIN_INK`, và `shareCloser(ink, inversePrimary, primary) > CLOSER_SHARE` (0,7, như `ProjectMenuTest`; đo được 0,84 với nút chuẩn, 0,0 với `TextButton` màu mặc định, mục 4.1) với màu của `AppTheme(darkTheme = false)` (`inversePrimary` là màu nút của `Snackbar` chuẩn, `primary` là màu `TextButton` tự đặt khi bị đè); hai hàm phụ trợ chép vào file test mới |
| KB-8, lỗi không mất khi có thông báo khác hay bản sao lưu khác | Compose UI test | `RestoreDialogTest.backupFailed_staysUntilAnswered` (Route, hai dự án, `mainClock.autoAdvance = false`): sao lưu A lỗi; sau 60 giây chữ lỗi và "Retry" vẫn có; một thông báo ngắn khác che nó rồi nó hiện lại; menu của B có `MENU_BACKUP` không bật, nên không có "Backup saved" nào của B; bấm nút đóng (`contentDescription` có chữ "Dismiss", `substring = true`): lỗi mất, `MENU_BACKUP` của B bật lại |
| KB-8, lỗi thử lại không được | Compose UI test | `backupFailed_tooLarge_noRetry`: `Failure(TOO_LARGE)` → "This project is too large to back up.", không node "Retry"; `NOTHING_TO_EXPORT` → "Can't open this project.", không node "Retry" |
| KB-8, đang có bản sao lưu thì không mở bộ chọn | Unit test và Compose UI test | `menuBackUp_whileOneOpen_noEffect`: A đang ghi, rồi A lỗi: cả hai lần `onMenuBackUp()` của B đóng menu, không có `BackUpProject`; trạng thái về `None` thì có (đối chứng). `backupChosen_whileOneOpen_tellsUser`: A đang ghi, `onBackupFileChosen` cho B: `repository.backUps.size == 1`, `ShowMessage(BACKUP_NOT_SAVED)`. `RestoreDialogTest.backUp_whileOneRuns_pickerNotOpened` (Route, hai dự án): A đang ghi, `MENU_BACKUP` của B không bật, bấm vào nó: `FakeFilePickers.createdNames` vẫn có đúng 1 tên; A xong: bấm thì có 2 tên. `backUp_whilePickerOpen_secondIgnored`: bộ chọn của A chưa trả kết quả, gửi `BackUpProject` của B: vẫn 1 tên, rồi uri trả về ghi A |
| Không xóa hay sửa dự án đang sao lưu (bản sao lưu thiếu khung) | Unit test và Compose UI test | `delete_whileBackingUp_blocked`: A đang ghi, `onMenuDelete()` và `onDeleteConfirm()` của A không gọi `repository.delete`; A lỗi thì vẫn chặn; `None` thì xóa được (đối chứng); B xóa được trong lúc A đang ghi. `deleteDialogOpen_backupStarts_closes`: hộp thoại xóa của A đang mở, `onBackupFileChosen(A)`: `overlay == None`. `open_whileBackingUp_showsMessage`: `onProjectClick(A)` gửi `ShowMessage(BACKUP_RUNNING)`, không `OpenProject`; A xong thì có `OpenProject` (đối chứng). `rename_whileBackingUp_works`: `repository.renameCalls.size == 1`. `RestoreDialogTest.backingUp_deleteItemDisabled`: `MENU_DELETE` của A không bật, của B bật |
| KB-8, dấu hiệu đang ghi | Unit test và Compose UI test | `backupChosen_whileRunning_isWritingThenNone` (repo giữ bằng `CompletableDeferred`: `menuState.value.backup == Writing(WALK, "Walk cycle")`, xong thì `None`); `RestoreDialogTest.backingUp_showsMessageUntilDone` (`mainClock.autoAdvance = false`; có chữ "Backing up “Walk cycle”…" khi repo chưa trả, `advanceTimeBy(500)` sau khi trả thì không còn); danh sách vẫn hiện (node `ProjectsTestTags.card(WALK)` có) |
| KB-8, tên gợi ý, không hỏi quyền | Compose UI test | `ProjectMenuTest.backUp_opensCreatePickerWithFileName` (mục 3.5); `FilePickersTest.create_launchesCreateDocument`: intent `ACTION_CREATE_DOCUMENT`, `type == "application/octet-stream"`, `EXTRA_TITLE == "Walk cycle.frameloop"`; `FilePickersTest.open_launchesOpenDocument`: `ACTION_OPEN_DOCUMENT`, `EXTRA_MIME_TYPES` chứa `"*/*"` hay `type == "*/*"`; không quyền: manifest không đổi (không file manifest nào trong mục 3.2) |
| KB-8, giống hệt sau khôi phục | Unit test (có sẵn) | `DefaultProjectBackupTest` của `:core:project` (T-003); thêm `DefaultProjectsRepositoryTest.backUp_passesIdAndParsedUri` và `restore_passesParsedUriAndForwardsProgress` với `FakeProjectBackup` (Robolectric, `Uri.parse("content://t/1")` so bằng `equals`) |
| KB-9, nút nhập mở bộ chọn | Compose UI test | `ProjectsRouteTest.import_opensOpenPicker` (mục 3.5) |
| KB-9, hộp thoại đang khôi phục | Unit test | `startRestore_beforeManifest_showsUnknownSummary` (`Restoring(summaryKnown = false, doneFrames = 0)`); `startRestore_progress_updatesState` (fake gọi `onProgress` với `BackupSummary(1, "Walk cycle", 120)` và 72: `Restoring("Walk cycle", 1, 72, 120, true)`) |
| KB-9, chữ hộp thoại | Compose UI test | `RestoreDialogTest.restoring_showsTitleBodyFramesPercentCancel`: `Restoring("Walk cycle", 1, 72, 120, true)` → có đúng các node chữ "Restoring “Walk cycle”", "Keep the app open. This takes a few seconds.", "72 of 120 frames", "60%", "Cancel"; `restoring_unknownSummary_showsGenericTitleNoFrames` ("Restoring…", không node chữ chứa " frames") |
| KB-9, nhiều dự án | Compose UI test | `restoring_manyProjects_showsCount`: `Restoring(null, 3, 10, 40, true)` → "Restoring 3 projects", "10 of 40 frames", "25%" |
| KB-9, xong thì đóng, đứng đầu | Unit test | `restoreSuccess_closesLogsEventAndScrollsToTop`: repo trả `Success([NEW])` và đặt danh sách `[NEW, WALK]`; `restoreState.value == None`; sự kiện `backup_restore` với `source=projects`, `project_count=1`; hiệu ứng `ScrollToTop` |
| KB-9, kết quả về ngay | Unit test | `restoreSuccess_returnsAtOnce_closes`: repo trả `Success([NEW])` mà không tạm dừng lần nào (`UnconfinedTestDispatcher`): `restoreState == None`, đúng một sự kiện |
| KB-9, nhiều dự án đứng đầu | Unit test | `restoreSuccess_many_logsCount`: `Success([A, B, C])` → `project_count = "3"` |
| KB-9, "Cancel", tiến độ về muộn | Unit test | `restoreProgress_afterCancel_staysClosed`: khôi phục đang chạy, gọi `repository.lastOnProgress` với 72/120 thì trạng thái là `Restoring` (đối chứng); `onRestoreCancel()`, gọi lại với 73/120: ném `CancellationException`, `restoreState == None`. Bắt đầu lần khôi phục khác, gọi `lastOnProgress` của lần trước: cũng ném, trạng thái vẫn là của lần mới |
| KB-9, "Cancel", danh sách như trước | Unit test và Compose UI test | `restoreCancel_finishedAnyway_deletesNewProjects`: khôi phục đang chạy, `onRestoreCancel()`: `restoreState == None` ngay; repo sau đó thêm `NEW_1`, `NEW_2` vào danh sách và trả `Success([NEW_1, NEW_2])`: `repository.deleteCalls == [NEW_1, NEW_2]`, danh sách như trước, không sự kiện, không `ScrollToTop`. Không bấm "Cancel" thì `deleteCalls` rỗng (đối chứng). `restoreCancel_deletesOnlyItsOwnProjects`: hủy lần A; trước khi A trả kết quả, danh sách có thêm một bản nhân bản và dự án của lần khôi phục B đã xong; A trả `Success([A_1])`: `deleteCalls == [A_1]`. `RestoreDialogTest.restoring_cancelClick_callsCancel` |
| KB-9, đóng bộ chọn | Compose UI test | `RestoreDialogTest.restorePickerCancelled_noDialog`: `completeOpen(null)` → không node `RESTORE_DIALOG`, `repository.restores` rỗng |
| KB-9, từ trạng thái trống | Unit test | `restoreFromEmpty_endsInList`: `uiState` là `Empty` trước, repo đặt danh sách một dự án khi trả `Success`; `uiState` thành `List` |
| KB-9, không ghi đè | Unit test | `restoreSameProject_keepsBothCards`: danh sách `[WALK]`, repo trả `Success([NEW])` và đặt `[NEW, WALK]`; `uiState` có hai thẻ |
| KB-9, chạm ngoài, nút quay lại | Compose UI test | `RestoreDialogTest.restoring_tapOutside_staysOpen` (test chặn: nội dung phủ cả cửa sổ nên Compose coi mọi chỗ chạm là bên trong, và test xanh cả khi `dismissOnClickOutside = true`; nó giữ hành vi, không kiểm thuộc tính): gửi `ACTION_DOWN` rồi `ACTION_UP` vào `ShadowDialog.getLatestDialog().dispatchTouchEvent(...)`, tại giữa bề ngang thẻ và 30 px trên mép trên của node `RESTORE_DIALOG` (`boundsInWindow`); node vẫn có, `cancelCalls == 0`. Không chạm qua `onAllNodes(isRoot())`: cách đó không tới `Dialog.onTouchEvent` (mục 4.1). Đối chứng `tapOutside_control_plainDialogDismisses`: cùng hàm chạm trên một `Dialog(DialogProperties(dismissOnClickOutside = true, usePlatformDefaultWidth = false))` của test, nội dung không phủ cửa sổ, thì `onDismissRequest` chạy đúng 1 lần; `restoring_back_callsCancel` (`Espresso.pressBack()` → `cancelCalls == 1`) |
| KB-9, 360 × 640 | Compose UI test (`@Config(qualifiers = "w360dp-h640dp-xxhdpi")`, `@GraphicsMode(NATIVE)`) | `RestoreDialogTest.restoringSmall_cancelVisibleAndAdGap`: tên `"W".repeat(40)`, `Restoring(…, true)`, quảng cáo giả 300 × 250; nội dung cuộn thật (`VerticalScrollAxisRange.maxValue() > 0` ở phần cuộn; đo được 45 dp); đáy nút "Cancel" ≤ đáy cửa sổ dialog; từ đáy phần đang thấy của quảng cáo (`boundsInWindow`) tới đỉnh **nút** "Cancel" ≥ 24 dp (sai số 0,5), đo cả lúc chưa cuộn và sau `performScrollTo` tới quảng cáo; `restoreDialog_at360dp_adSlotGets300dp`: bề rộng node `fake_restore_mrec` = 300 dp ± 0,5, bề rộng thẻ 348 dp ± 0,5 |
| KB-9, "Cancel" không dời chỗ khi nội dung đổi (quảng cáo không trượt vào chỗ đang bấm) | Compose UI test (`@GraphicsMode(NATIVE)`, khung 411 × 891 và 360 × 640) | `RestoreDialogTest.cancel_staysInPlace`: đỉnh nút "Cancel" (`boundsInWindow`) bằng nhau, sai số 0,5 dp, bắt đầu với quảng cáo giả cao 250 dp, qua bốn trạng thái: `summaryKnown = false`; `summaryKnown = true` với tên `"W".repeat(40)`; quảng cáo giả cao 0; quảng cáo giả cao lại 250 dp. `restoring_noAd_centred`: quảng cáo giả cao 0, tên ngắn: khoảng trên và khoảng dưới thẻ lệch nhau không quá 1 dp, và "Cancel" đứng yên khi đổi sang tên dài |
| KB-9, rời app rồi quay lại | Compose UI test | `RestoreDialogTest.restoring_backgroundAndBack_keepsRunning`: `createAndroidComposeRule<ComponentActivity>`, ViewModel dựng ngoài composition, repo giữ bằng `CompletableDeferred`; `scenario.moveToState(CREATED)` rồi `RESUMED`: `repository.restoreCancelled == false`, hộp thoại còn, gửi tiếp tiến độ 120/120 thì chữ "120 of 120 frames" |
| KB-9, app bị đóng | Unit test (có sẵn) | `FileProjectStoreTest` và `DefaultProjectRepositoryTest` của `:core:project` (dọn `.restoring-*` lúc mở, T-002, T-003); ViewModel không lưu việc đang chạy: `restoreState` không dùng `SavedStateHandle` (đọc code ở rà soát) |
| KB-9, hết chỗ | Unit test và Compose UI test | `restoreFailure_mapsEveryReason`: bốn `RestoreFailure` → bốn `RestoreErrorKind` cùng tên, không sự kiện, danh sách không đổi; `RestoreDialogTest.restoreError_noSpace_showsSpaceMessage` |
| KB-10, hộp thoại lỗi | Compose UI test | `restoreError_damaged_showsTitleBodyButtons` ("Can't open this file", lời của spec, "Close", "Choose another file"); `restoreError_newer_showsNewerMessage`; `restoreError_writeFailed_showsFailedMessage`; không node `fake_restore_mrec` trong mọi hộp thoại lỗi |
| KB-10, "Close" | Unit test và Compose UI test | `restoreErrorClose_returnsToNone`; `RestoreDialogTest.restoreError_close_callsClose` |
| KB-10, "Choose another file" | Unit test và Compose UI test | `restoreChooseAnother_emitsPickWithSameSource` (`Error(NOT_A_BACKUP, SETTINGS)` → `PickRestoreFile(SETTINGS)`, `None`); Route `restoreError_chooseAnother_opensPickerAgain` (`FakeFilePickers.openCount` tăng 1) |
| KB-10, thất bại giữa chừng không dự án dở | Unit test | `restoreFailure_mapsEveryReason` (danh sách trước và sau bằng nhau) |
| KB-12, giữ việc khôi phục qua đổi cấu hình | Compose UI test | `RestoreDialogTest.restoring_recreate_keepsDialogAndJob`: `createAndroidComposeRule<ComponentActivity>`, ViewModel dựng ngoài composition (sống qua dựng lại như `ViewModelStore`), `activityRule.scenario.recreate()` rồi gọi lại `setContent` với cùng một lambda nội dung đã giữ trong biến của test (như `NewProjectRouteTest.recreate()`: khóa `rememberSaveable` theo vị trí lambda); chữ "72 of 120 frames" vẫn có, `repository.restoreCancelled == false` |
| Dự án chờ sao lưu qua dựng lại activity | Compose UI test | `RestoreDialogTest.backupPending_recreate_stillBacksUpRightProject`: bộ chọn ở test này là bản thật `rememberSystemFilePickers` trên một `ActivityResultRegistry` giả truyền qua `LocalActivityResultRegistryOwner` (như `FakeRegistry` của `NewProjectRouteTest`, kết quả trả theo khóa đăng ký, không qua closure của lần dựng trước); bấm `MENU_BACKUP`, `scenario.recreate()`, `setContent` lại cùng lambda, `FakeResultRegistry.dispatchResult` trả `Uri.parse("content://t/1")` cho `requestCode` đã ghi lúc `launch` → `repository.backUps == listOf(WALK to "content://t/1")`. Danh sách có hai dự án, nên bản quên dự án đang chờ hay lấy sai dự án làm test đỏ |
| "Backing up…" nằm trên thanh đáy, như "Duplicating…" | Compose UI test (`@GraphicsMode(NATIVE)`) | `RestoreDialogTest.backingUp_aboveBottomBar`: `ProjectsScreen` với `FakeProjectsAdSlots`, `ProjectsMenuState(backup = BackupUi.Writing(WALK, "A"))`, `mainClock.autoAdvance = false`, `advanceTimeBy(500)`; đáy node chữ "Backing up “A”…" ≤ đỉnh thanh đáy giả (cùng cách đo của `ProjectsAdsTest.snackbar_duplicatingAboveBottomBar`) |
| Quảng cáo chỉ lúc đang khôi phục, rời giao diện khi đóng | Compose UI test | `restoreAd_onlyWhileRestoring`: `None` → không node `fake_restore_mrec`; `Restoring` → có đúng 1; đổi sang `Error` → 0; đổi sang `None` → 0 (khóa `is_show_restore_mrec` và việc hủy quảng cáo khi rời giao diện do `AdSlot` của `:core:ads` lo, đã có test ở `:core:ads`) |
| Không chờ cờ, luồng cờ đã kết thúc (FB-20261127-01) | Unit test | `restore_withFinishedFlagFlows_completes`: `FakeFeatureFlags` dựng bằng `flowOf(true)` cho mọi cờ (luồng kết thúc ngay), thu thập `uiState`; `startRestore` rồi repo trả `Success([NEW])`: không ngoại lệ, `restoreState == None`, đúng một sự kiện. Đối chứng ghi sẵn, chỉ chạy **sau khi đã commit code của bước 4** (`git status --short` không còn file của task), vì `git checkout` bỏ mọi thay đổi chưa commit của tệp: `perl -pi -e 's/\Qrepository.restore(source)\E/run { featureFlags.enabled(FeatureFlag.PROJECTS).first { !it }; repository }.restore(source)/' feature/projects/src/main/kotlin/com/vgl/draw/animation/feature/projects/ProjectsViewModel.kt`, `git diff --stat -- feature/projects/src/main/kotlin/com/vgl/draw/animation/feature/projects/ProjectsViewModel.kt` thấy đổi, test đỏ vì `NoSuchElementException`, rồi `git checkout -- feature/projects/src/main/kotlin/com/vgl/draw/animation/feature/projects/ProjectsViewModel.kt`. `restoreSuccess_listWithoutNew_noScrollAfterWait`: repo trả `Success([NEW])` mà danh sách không có `NEW`; `advanceTimeBy(SCROLL_WAIT_MILLIS + 1)`: không `ScrollToTop`, `restoreState == None`, không ngoại lệ |
| T-017: yêu cầu khôi phục từ Cài đặt | Compose UI test | `RestoreDialogTest.settingsRequest_startsRestoreOnceWithSettingsSource`: Route với ViewModel và `FakeProjectsRepository` dựng ngoài composition, `restoreRequest` là một `mutableStateOf<String?>("content://t/9")` của test, `onRestoreRequestConsumed` đặt nó về `null` và đếm lần gọi; sau `waitForIdle`: `repository.restores == listOf("content://t/9")`, đếm tiêu thụ = 1, giá trị đã về `null`; `scenario.recreate()` rồi `setContent` lại cùng lambda: `repository.restores.size` vẫn 1; repo trả `Success([NEW])` thì `NoAnalytics.events` có `backup_restore` với `source=settings`. Đối chứng: `restoreRequest = null` thì `repository.restores` rỗng |
| T-017: hàm điều hướng | Compose UI test | `ProjectsNavigationTest.restoreBackupInProjects_deliversOnce`: `NavHost` thật (`rememberNavController()`) có `composable<ProjectsDestination>` của test đọc `entry.restoreRequests`, gọi `entry.clearRestoreRequest()` khi khác `null` và ghi uri vào danh sách, cùng một đích "settings". Từ "settings" (danh sách rỗng), `restoreBackupInProjects("content://t/9")`: về `ProjectsDestination`, danh sách là `["content://t/9"]`, khóa đã về `null`, hàm trả `true`. `restoreBackupInProjects_listGone_returnsFalse`: `NavHost` bắt đầu ở "settings", không có danh sách trong back stack: trả `false`, vẫn ở "settings", không ngoại lệ |
| Giao diện đang khôi phục, đúng thiết kế | Screenshot test cùng tên ảnh thiết kế, `scripts/design-compare.sh projects` | `RestoreScreenshotTest`: `ProjectsScreen_restoring_light.png`, `ProjectsScreen_restoring_dark.png` (danh sách bốn thẻ như thiết kế, `Restoring("Walk cycle", 1, 72, 120, true)`, `FakeProjectsAdSlots`). Chụp `ProjectsScreen` với hộp thoại thật bằng `captureRoboImage("src/test/screenshots/<Tên>.png") { … }`: Roborazzi 1.77.0 tự chụp mọi cửa sổ khi có hơn một (mục 4.1), không vẽ thẻ riêng. KDoc của `ProjectMenuScreenshotTest` (T-012) nói dạng lambda không thấy cửa sổ riêng; câu đó trái với kết quả chạy thử, không theo nó và không quay về cách vẽ thẻ trên nền tối |
| Giao diện lỗi khôi phục, đúng thiết kế | Screenshot test cùng tên ảnh thiết kế | `ProjectsScreen_restore-error_light.png`, `ProjectsScreen_restore-error_dark.png` (`Error(NOT_A_BACKUP, PROJECTS)`) |
| Màn hình thấp | Screenshot test khung `w360dp-h640dp-xxhdpi`, trạng thái nhiều nội dung nhất | `ProjectsScreen_restoring_small.png` (tên dài, có quảng cáo giả) |
| Ảnh thiết kế của ticket khác (T-009, T-011, T-012): `ProjectsScreen_empty_light`, `ProjectsScreen_empty_dark`, `ProjectsScreen_list_light`, `ProjectsScreen_list_dark`, `ProjectsScreen_list_light_unfolded`, `ProjectsScreen_list_dark_unfolded`, `ProjectsScreen_menu_light`, `ProjectsScreen_menu_dark`, `NewProjectScreen_default_light`, `NewProjectScreen_default_dark` | | Không đổi |
| Chữ đúng bảng chữ của thiết kế | Compose UI test | `restoring_showsTitleBodyFramesPercentCancel`, `restoreError_damaged_showsTitleBodyButtons` (chữ nguyên văn của bảng chữ trong `design/README.md`) |
| Bộ chọn file thật trên máy, chọn được Google Drive; `restore_mrec` thật trong hộp thoại | Kiểm tra thủ công (máy thật: khác, bộ chọn file của hệ thống với ứng dụng Drive đã đăng nhập, và quảng cáo thật) | Trên bản staging: sao lưu một dự án vào Drive, thấy "Backup saved"; khôi phục file đó từ Drive, thấy hộp thoại có tiến độ và MREC (log `adb logcat -v threadtime \| grep ' VGL\.'` có dòng `Restore done: 1 projects` của thẻ `Projects`, ghi ở `ProjectsViewModel` khi `RestoreResult.Success`, và dòng nạp banner của `restore_mrec` thẻ `VGL.Ads`); thẻ mới đứng đầu. `is_show_restore_mrec` không có trong `StagingFeatureFlagsModule` (khóa quảng cáo đi qua Remote Config, Firebase staging bật tắt được) |
| Khôi phục khi máy hết chỗ, file của bản mới hơn trên máy thật | Kiểm tra thủ công (người: dev xem ảnh chuẩn và test JVM; dựng máy đầy bộ nhớ hay file bản mới hơn không hợp với phiên tự chạy) | Đọc ảnh chuẩn `restore-error` và kết quả `restoreFailure_mapsEveryReason`, `restoreError_newer_showsNewerMessage` |

Mọi câu khẳng định dựa vào số đã ghi ở trên; không câu nào đọc giá trị mặc định mà không có đối chứng: `backupPickerCancelled_noMessage` có lần bấm lại với uri thật, `restore_withFinishedFlagFlows_completes` có lần đối chứng chèn tạm `first { !it }`.

**Ngoại lệ viết test trước:** Chữ tiếng Việt trong `res/values-vi/strings.xml` (chỉ tài nguyên, lint kiểm đủ khóa); dòng bỏ `onImport = null` và chú thích ở `AppNavHost.kt` (chỉ để biên dịch; vỏ app không gọi hàm `suspend` mới nào); việc truyền hai đối số của yêu cầu khôi phục trong `projectsScreen()` (mục 3.1: `hiltViewModel()`). Không có tệp kịch bản emulator: bộ chọn file của hệ thống (DocumentsUI) khác nhau theo bản Android và không có tệp mẫu `.frameloop` trên emulator của CI.

### 4.1. Chạy thử

- **Đã chạy thử:** bốn lần ngày 2026-12-03, cùng trên `cd4f561` (nhánh chính), mỗi lần một worktree tạm; test tạm (`TrialT013*`) ở `:feature:projects` và `:core:ads`, không commit, đã xóa cùng worktree. Chưa có code của T-013: test tạm dùng thẻ dựng thử theo số liệu thiết kế.
- **Lệnh:** `scripts/check.sh` (lần 1 và 2); lần 3 và 4 chỉ chạy test tạm của module liên quan, lần 3: `./gradlew :feature:projects:recordRoborazziDebug :feature:projects:testDebugUnitTest --tests '*TrialT013L*'`; lần 4: `testDebugUnitTest --tests '*TrialT013*'` của `:core:project`, `:core:ads`, `:feature:projects`
- **Kết quả:** lần 1 và 2 dòng cuối là `== Cổng chất lượng: QUA`. Lần 1: 3054 test JVM, 0 lỗi, 128 ảnh, trong đó 2 test tạm. Lần 2: 3065 test JVM, 0 lỗi, 131 ảnh, trong đó 13 test tạm và 3 ảnh tạm.
- **Lần 1, intent của hai bộ chọn file:**
  - `CreateDocument("application/octet-stream")` với `BackupFileNames.forProject("Walk cycle")`: `action` `android.intent.action.CREATE_DOCUMENT`, `type` `application/octet-stream`, `EXTRA_TITLE` `Walk cycle.frameloop`.
  - `OpenDocument` với `arrayOf("*/*")`: `action` `android.intent.action.OPEN_DOCUMENT`, `type` `*/*`.
- **Lần 2:**
  - **MREC trong `Dialog`, khung 360 × 640:** thẻ 348 dp, chỗ trống 300 dp, khung quảng cáo 300 × 250 dp, một lượt gửi. Dùng `BannerSlotHost` của `:core:ads` với quảng cáo giả và vòng đời mà dialog nhận từ màn chứa nó (Compose 1.9.1 gán `LifecycleOwner` của view chứa dialog, không có vòng đời riêng); chưa thấy quảng cáo thật của SDK (dòng máy thật ở mục 4). `AdSlot` không có `AdsController` thì có khung rỗng, nên test ở mục 4 đo `fake_restore_mrec`.
  - **Chụp hộp thoại:** `captureRoboImage` dạng lambda vẽ `ProjectsScreen` và một `Dialog` thật: ảnh có đủ danh sách, nền tối và thẻ. Nền `#F7F8FA` thành (98, 99, 100), tức tối khoảng 0,6; lớp `scrim` 0,55 tự vẽ cho (111, 111, 112).
  - **Chạm ngoài:** với `dismissOnClickOutside = true`, chạm qua `onAllNodes(isRoot())` (cả hai gốc) không đóng hộp thoại; gửi `MotionEvent` vào dialog phía trên thẻ thì `onDismissRequest` chạy 1 lần, trong thẻ thì 0 lần. Với `false`, mọi cách đều 0 lần.
  - **Quảng cáo tới nút "Cancel", 360 × 640, tên 40 chữ W:** khoảng 16 dp ngoài phần cuộn thì 24 dp, cả lúc chưa cuộn và sau khi cuộn tới quảng cáo; đặt trong phần cuộn thì 18 dp.
  - **Màu nút "Retry":** nút của `Snackbar` chuẩn có 0,84 số điểm gần `inversePrimary` hơn `primary` (1589 điểm); `TextButton` màu mặc định có 0,0 (1467 điểm).
  - **Kết quả bộ chọn sau khi dựng lại activity:** registry giả trả kết quả sau `recreate()`, callback mới nhận được và `rememberSaveable` còn giữ dự án đang chờ.
  - **Yêu cầu khôi phục từ Cài đặt:** `NavHost` thật với `rememberNavController()`: danh sách nhận uri đúng một lần, khóa đã về `null`.
  - **Biểu tượng:** hai vector ở mục 3.1 biên dịch được và vẽ đúng hình của thiết kế.
- **Lần 3 (11 test tạm, 0 lỗi):**
  - **Đỉnh nút "Cancel" trên màn (dp)**, qua bốn trạng thái: chưa đọc xong đầu file; đọc xong với tên 40 chữ W; quảng cáo nạp lỗi; quảng cáo nạp được sau đó.

    | Khung | Thẻ căn giữa | Thẻ neo theo đáy |
    | --- | --- | --- |
    | 411 × 891 | 646,5; 704,5; 579,5; 704,5 | 662,3 ở cả bốn |
    | 360 × 640 | 521; 576; 454; 576 | 537 ở cả bốn |

  - **Thẻ neo theo đáy, 360 × 640:** quảng cáo cách "Cancel" 24 dp trước và sau khi cuộn; tên 40 chữ W cuộn 45 dp, tên ngắn không cuộn. Nút quay lại gọi `onDismissRequest` 1 lần. Ảnh chụp bằng `captureRoboImage` dạng lambda vẫn có đủ hộp thoại.
  - **Kết quả khôi phục về ngay** (`UnconfinedTestDispatcher`): so `Job` thì trạng thái kẹt ở `Restoring`, so `run` thì đóng; kết quả về sau "Cancel" bị bỏ.
  - **Danh sách không có trong back stack:** `getBackStackEntry<ProjectsDestination>()` ném `IllegalArgumentException`.
- **Lần 4 (11 test tạm, 0 lỗi ở lần chạy cuối):**
  - **Việc khác trong lúc sao lưu**, dự án 6 khung, làm ở lần đọc tệp thứ 4, trên `DefaultProjectBackup` và `FileProjectStore` thật: xóa dự án thì kết quả vẫn là `Success` mà bản khôi phục chỉ còn 2 khung; bớt một khung thì còn 5; đổi tên thì đủ 6; không làm gì thì đủ 6.
  - **Hủy khôi phục**, file hai dự án, 6 lời gọi tiến độ: ném `CancellationException` ở từng lời gọi 1 tới 6 thì khôi phục dừng; hủy sau lời gọi cuối thì nó chạy xong và 2 dự án được xóa. Cả 7 trường hợp: danh sách như trước, không còn thư mục tạm.
  - **Vị trí thẻ khi `reservedAd` là chiều cao lớn nhất của khe quảng cáo**, 411 × 891, với `AdSlot(RESTORE_MREC)` và `AdsController` thật của test: khóa tắt thì thẻ ở giữa (289,3 dp trên, 289,7 dp dưới), "Cancel" ở 537,3 dp; khóa bật thì "Cancel" ở 537,3 dp trong khung hình đầu, 662,3 dp từ khung hình thứ hai, thẻ ở giữa (164,3 và 164,7 dp). Sau đó tên dài, quảng cáo lỗi, quảng cáo nạp lại: vẫn 662,3 dp. Quảng cáo xuất hiện muộn lần đầu (khóa bật giữa chừng) thì "Cancel" dời một lần, 125 dp.
  - **Thông báo lỗi không tự ẩn:** còn sau 60 giây, bị thông báo ngắn khác che rồi hiện lại, nút đóng trả `Dismissed`. Ở 360 dp chữ, "Retry" và nút đóng đủ chỗ trên hai dòng.

## 5. Chấm rủi ro

**Điểm chặn bị chạm:** 1 (quảng cáo: đặt vị trí `restore_mrec` vào màn hình lần đầu), 4 (thu thập dữ liệu: thêm sự kiện `backup_export`, `backup_restore`). Rủi ro Cao, cần duyệt chéo; người phụ trách sản phẩm biết trước khi duyệt (risk-scoring.md, mục 3). Bảng điểm dưới chỉ để tham khảo. Không chạm module core: `ProjectBackup` dùng nguyên như T-003 để lại.

| Tiêu chí | Điểm (0 đến 3) | Lý do |
| --- | --- | --- |
| A. Phạm vi thay đổi | 3 | Hai module (`:feature:projects`, một dòng ở `:app`), đổi giao diện công khai của `ProjectsRepository`, `ProjectsAdSlots`, `projectsScreen()`, thêm hàm điều hướng công khai cho T-017 |
| B. Độ rõ của yêu cầu | 2 | Spec đã xác nhận và có thiết kế cho hai hộp thoại, nhưng còn bảy chữ chưa có trong spec (đang ghi, nhiều dự án, chưa đọc xong manifest, lỗi ghi, không mở được bộ chọn file, dự án quá lớn, chờ sao lưu xong) và cách nối với T-017 (mục 8) |
| C. Khả năng kiểm chứng tự động | 2 | Phần lớn có test JVM; bộ chọn file thật, Google Drive và MREC thật chỉ kiểm được trên máy thật |
| D. Ảnh hưởng chéo | 2 | Sửa `ProjectsScreen.kt`, `ProjectsViewModel.kt` mà T-012 phiên bản 2 cũng sửa, và `AppNavHost.kt` mà các ticket màn khác (T-016, T-017, T-018) sửa; tạo lối vào mà T-017 dựa vào |
| E. Độ mới của kỹ thuật | 2 | `CreateDocument`/`OpenDocument` và MREC trong cửa sổ `Dialog` lần đầu trong dự án (phổ biến); đã chạy thử, trừ quảng cáo thật (mục 4.1) |
| **Tổng** | 11 | **Mức: Cao** (chạm điểm chặn 1 và 4) |

## 6. Ảnh hưởng chéo

- File hoặc thành phần dùng chung bị chạm: `ProjectsScreen.kt`, `ProjectsViewModel.kt`, `ProjectsUiState.kt`, `ProjectsAds.kt` (cùng module với T-009, T-010, T-012); `AppNavHost.kt` (một dòng); dùng `ProjectBackup` của `:core:project` không sửa.
- Task khác trong sprint có thể xung đột: T-012 phiên bản 2 (sửa thông báo "Duplicating…" trong `ProjectsScreen.kt`, `ProjectsViewModel.kt`; đã merge; plan này viết trên `9ada9d2` và đối chiếu lại với `cd4f561`, code khác nhau chỉ ở `NewProjectViewModel` và test của nó), T-014 (cùng sửa `ProjectsScreen.kt`, `AppNavHost.kt` và tệp sinh `design/review/summary.md`; chạy lại `scripts/design-compare.sh projects`, không gộp tay), T-012 phiên bản 3 cho FB-20261203-01 (chặn "Delete" lúc nhân bản: dùng lại `deleteEnabled` và các chỗ kiểm trong `ProjectsViewModel` của plan này), T-017 (dùng `restoreBackupInProjects`, `RestoreSource.SETTINGS`; plan T-017 phải đọc tên trong plan này, và tự chặn xóa khi "Back up all projects" đang ghi, vì phần chặn của plan này chỉ theo một dự án ở màn danh sách), T-016, T-018 (sửa `AppNavHost.kt`).
- Đề xuất thứ tự chạy: sau T-014 và mọi plan đang sửa `ProjectsScreen.kt`; trước T-017.

## 7. Điều kiện dừng riêng

- Cần sửa file của `:core:project` (ví dụ `ProjectBackup` thiếu một điều mà tiêu chí cần): dừng, vì plan dựa vào hợp đồng có sẵn của T-003 và điểm chặn 7 chưa được chấm.
- Cần thêm vị trí quảng cáo, sự kiện hay tham số sự kiện ngoài mục 3.3: dừng.

## 8. Câu hỏi cho người duyệt

1. **Chữ dấu hiệu đang ghi bản sao lưu** (KB-8 "có dấu hiệu đang ghi tới khi xong"): spec không có chữ. Đề xuất: thông báo không tự ẩn "Backing up “<tên>”…" (bản tiếng Việt "Đang sao lưu “<tên>”…") theo đúng mẫu "Duplicating…" của T-012; trong lúc ghi, và tới khi người dùng trả lời một lỗi, mục "Back up to a file" mờ đi và không bấm được.
2. **Tiêu đề khi file có nhiều dự án** (KB-9, spec câu 19 chỉ ghi "ghi số dự án thay cho tên"): đề xuất "Restoring 3 projects" (plurals; "Restoring 1 project" không xảy ra vì một dự án thì ghi tên).
3. **Hộp thoại trước khi đọc xong đầu file**: file trên Drive có thể mất vài giây mới đọc được tên dự án. Đề xuất: hộp thoại hiện ngay khi chọn file với tiêu đề "Restoring…", thanh ở 0, chưa có dòng số khung, nút "Cancel" bấm được; đọc xong đầu file thì đổi sang tiêu đề có tên. Quảng cáo `restore_mrec` hiện từ lúc hộp thoại mở và gửi một lượt nạp, trước khi app biết file có hợp lệ không. File không phải bản sao lưu thì hộp thoại này chuyển ngay sang hộp thoại lỗi.
4. **Lời lỗi khi ghi dự án khôi phục thất bại vì lý do khác hết chỗ** (`WRITE_FAILED`, spec không có lời): lời "not a Frameloop backup, or it is damaged" sai với trường hợp này. Đề xuất: cùng tiêu đề "Can't open this file", lời "Couldn't restore the backup. Try again.", cùng hai nút.
5. **Lối vào cho T-017**: đề xuất `NavController.restoreBackupInProjects(uri)` của `:feature:projects` (về danh sách, đặt uri vào `savedStateHandle` của mục danh sách, màn đọc một lần rồi xóa); `:app` gọi khi Cài đặt chọn được file. T-013 tạo và test hàm, không nối Cài đặt. Phương án (b): T-013 bỏ hẳn lối vào cho T-017 (bỏ hai tham số, hàm `restoreBackupInProjects`, `ProjectsNavigationTest` và hàng `settingsRequest_…` ở mục 4); T-017 làm cả phần nhận và phần nối.
6. **Thông báo lỗi sao lưu**: đề xuất thông báo ở lại tới khi người dùng bấm "Retry" (ghi lại vào đúng file đã chọn) hay nút đóng, không tự ẩn, vì menu có thể che nó và người dùng tưởng đã lưu. Dự án quá lớn hay không đọc được thì thử lại luôn lỗi, nên không có "Retry": đề xuất "This project is too large to back up." (bản tiếng Việt "Dự án này quá lớn để sao lưu.") và câu có sẵn "Can't open this project."
7. **Chạy thử trước khi duyệt**: đã xong ngày 2026-12-03, `scripts/check.sh` qua ở hai lần đầu, hai lần sau chỉ chạy test tạm (mục 4.1). Đã thấy intent của hai bộ chọn file và khung MREC trong `Dialog` với quảng cáo giả. Chưa thấy: quảng cáo MREC thật trong `Dialog`, và bộ chọn file thật với Google Drive; cả hai kiểm trên máy thật sau merge (mục 4). Đề xuất: duyệt với hai điều đó còn lại.
8. **Máy không có bộ chọn file** (spec không có lời): đề xuất thông báo ngắn "Couldn't open the file picker." (bản tiếng Việt "Không mở được bộ chọn file."), tự ẩn, không nút; dự án và danh sách không đổi.
9. **File rỗng hay dở ở nơi người dùng đã chọn**: bộ chọn tạo file trước khi app ghi, nên ghi lỗi để lại một file không khôi phục được. Điều này cũng xảy ra, và không có thông báo, khi hệ thống đóng app hay màn danh sách bị đóng hẳn giữa lúc ghi; nút quay lại ở màn danh sách trên Android 11 trở xuống có thể đóng màn như vậy (chưa thử). Đề xuất: để nguyên file, vì "Retry" ghi đè đúng file đó và khôi phục nó chỉ báo lỗi, không hỏng dữ liệu. Phương án khác: xóa file khi người dùng đóng thông báo lỗi.
10. **Độ tối của nền sau hai hộp thoại**: thiết kế là 0,55; cửa sổ `Dialog` dùng độ tối của hệ thống, khoảng 0,6 (đo trên Robolectric, mục 4.1; máy thật có thể khác theo theme của hãng), giống hộp thoại đổi tên và xóa của T-012. Đề xuất: giữ độ tối của hệ thống cho mọi hộp thoại của màn giống nhau.
11. **Bấm mở một dự án đang sao lưu** (spec không có lời): sửa dự án lúc đó có thể làm bản sao lưu thiếu khung. Đề xuất chặn, với thông báo ngắn "Wait for the backup to finish." (bản tiếng Việt "Chờ sao lưu xong đã."). Mục "Delete" của dự án đó mờ đi, không cần lời; sau một lỗi sao lưu nó vẫn mờ tới khi người dùng trả lời thông báo lỗi.

## 9. Quyết định duyệt

- **Quyết định:** Duyệt
- **Người duyệt:** Nhật, **duyệt chéo:** Nhật (nhóm chỉ có một dev, theo risk-scoring.md mục 3)
- **Ghi chú:** Duyệt cả đợt 20261203-01 ngày 2026-12-03, trong phiên, lời đồng ý nguyên văn: "Duyệt đợt 20261203-01: plan T-014, T-013 và danh sách RUN-20261203-01, bắt đầu phiên khi merge; đồng ý mọi đề xuất ở mục 8 của hai plan. Tôi vừa duyệt vừa duyệt chéo vì nhóm chỉ có một dev." Câu trả lời cho mục 8: đồng ý mọi đề xuất (câu 1 tới 11).

## 10. Nhật ký thực hiện
