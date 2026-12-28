---
ticket: T-047
title: Quyền lưu vào thư viện trên Android 9 trở xuống
status: done                 # draft | approved | stopped | done
version: 2                   # tăng khi plan được sửa lại sau phản hồi hoặc sau khi dừng
risk_score:                  # tổng điểm theo risk-scoring.md, để trống nếu chạm điểm chặn
risk_level: high             # low | medium | high
token_estimate: 5.6M         # trung vị cỡ S của scripts/token-usage.py estimate (14 task)
blocking_points: [permission] # các điểm chặn bị chạm, ví dụ [ads, sdk]
run_order:                   # AI điền khi lập danh sách chạy
reviewer: Nhật               # người duyệt
cross_reviewer: Nhật         # bắt buộc khi risk_level là high
approved_at: 2026-12-28
lane:                        # để trống: phiên tự chạy; quick: đường làm nhanh có người theo dõi (ADR-0048)
---

# PLAN T-047: QUYỀN LƯU VÀO THƯ VIỆN TRÊN ANDROID 9 TRỞ XUỐNG

## 1. Tóm tắt

Trên Android 8 và 9, bấm nút xuất thì hỏi quyền lưu trước, cho phép thì xuất ngay, từ chối thì báo vì sao kèm nút "Allow" hay "Open settings". Android 10 trở lên không hỏi gì và không khai quyền nào. Code đã viết thử và chạy trọn luồng trên máy ảo Android 9; phần sửa sau rà soát mới qua test JVM.

**Phiên bản 2** chỉ đi theo T-046 phiên bản 3: manifest của module đã có sẵn nên đổi từ Tạo sang Sửa, và mốc code thử mới. Hành vi không đổi.

## 2. Hiểu yêu cầu

Ticket xử lý các kịch bản sau trong `features/export/spec.md`:

| Kịch bản | Tiêu chí chấp nhận | Cách hiểu của AI |
| --- | --- | --- |
| KB-8 | Android 10 trở lên: không hỏi quyền nào | Quyền khai với `maxSdkVersion=28`; code không kiểm quyền từ Android 10 |
| KB-8 | Android 8, 9, chưa có quyền: hỏi khi bấm nút xuất, trước khi bắt đầu | "Try again" ở trạng thái lỗi cũng là một lần bắt đầu xuất, nên cũng hỏi khi quyền đã bị thu lại |
| KB-8 | Cho quyền: xuất ngay | Cả khi cho phép trong trang cài đặt rồi quay lại (câu hỏi 1) |
| KB-8 | Từ chối: không xuất, giữ trạng thái chọn, thông báo kèm "Allow"; từ chối hẳn thì "Open settings" | Từ chối hẳn: bị từ chối và `shouldShowRequestPermissionRationale` là `false` |

Thiết kế tham chiếu: Không có thiết kế riêng; thông báo dùng khung thông báo ngắn sẵn có của màn Xuất, chữ theo KB-8.

ADR liên quan: ADR-0001 (feature chỉ phụ thuộc core), ADR-0019 (log), ADR-0045 (quảng cáo).

## 3. Giải pháp

### 3.1. Cách làm

**Manifest của `:feature:export`** (T-046 tạo, giữ nguyên khối `<queries>`):

- `WRITE_EXTERNAL_STORAGE` với `maxSdkVersion="28"`.
- `READ_EXTERNAL_STORAGE` với `tools:node="remove"`: công cụ gộp manifest tự thêm quyền đọc khi thấy quyền ghi, và thêm **không có** `maxSdkVersion`, nên trang Play sẽ ghi app đọc bộ nhớ trên mọi máy. Đã đo trên manifest gộp: dòng xóa đặt ở `:feature:export` là đủ. Android 8, 9 xếp hai quyền cùng nhóm, có quyền ghi thì đọc được.

**`ExportStorageAccess`** (theo mẫu `EditorSoundLaunchers.kt`):

```kotlin
internal interface ExportStorageAccess {
    fun granted(): Boolean
    fun ask()
    fun openSettings()
}
```

- `granted()`: `true` từ Android 10; dưới đó xem `checkSelfPermission`.
- `ask()`: `ActivityResultContracts.RequestPermission`; câu trả lời gồm có được phép không và còn hỏi lại được không. Đang chờ trả lời thì lần gọi nữa bị bỏ qua: hệ thống trả lời ngay lần hỏi thứ hai là "từ chối", và app sẽ tưởng là từ chối hẳn. Dấu chờ giữ bằng `remember`, không lưu, để không kẹt. Không mở được hộp hỏi thì nhả quảng cáo và coi như từ chối hẳn.
- `openSettings()`: trang cài đặt của app. Dấu "đang mở cài đặt" giữ bằng `rememberSaveable`, nên activity dựng lại vẫn nhận ra lần quay về, và chỉ báo một lần.
- Giữ quảng cáo tự hiện quanh cả hai màn của hệ thống bằng `rememberAdSuppression()` (G-03, cách 1): giữ ngay trước khi mở, nhả ở dòng đầu khi quay lại; không mở được trang cài đặt thì nhả ngay.

**`ExportRoute`:** nút xuất và "Try again" cùng đi qua một hàm: có quyền thì chạy, chưa có thì `ask()`. Tham số composable mới `storageAccess` để test truyền bản giả.

**`ExportViewModel`:**

- `onStorageAnswer(granted, canAskAgain)`: được phép thì `onExport()`, không thì đặt `storageRefusal`. Đang ở trạng thái lỗi ("Try again") thì về trạng thái chọn với lựa chọn cũ: KB-8 ghi màn ở trạng thái chọn khi bị từ chối, và ở màn lỗi thông báo sẽ đè lên hai nút.
- `onStorageSettingsReturn(granted)`: được phép thì `onExport()`; không thì không làm gì.
- Hệ thống có thể tắt app khi hộp hỏi quyền hay cài đặt đang mở. Lúc đó lời cho phép tới khi dự án còn đang mở (`Loading`): ghi dấu `storage_allowed` vào `SavedStateHandle`, mở xong thì xuất một lần. Người dùng rời app trước đó thì bỏ dấu.
- `StorageRefusal` là lớp thường, không phải `data class`: từ chối hai lần liền là hai đối tượng khác nhau, nên thông báo thứ hai vẫn hiện.

**Thông báo:** `SnackbarDuration.Long` có nút. Hiện khi màn `RESUMED`; màn dựng lại hay bị che giữa chừng thì hiện lại, cho tới khi người dùng bấm nút hay thông báo tự tắt. Bắt đầu xuất thì thông báo mất, để không che quảng cáo của trạng thái sau. Ở màn thấp, thông báo đè lên phần dưới của MREC tối đa khoảng 10 giây; chấp nhận, như thông báo ngắn sẵn có của màn này (T-046, mục 3.1).

**Chữ mới** (tiếng Anh, tiếng Việt): "Allow storage access to save your animation to the Gallery." ("Hãy cho phép truy cập bộ nhớ để lưu hoạt hình vào Thư viện."), "Allow" ("Cho phép"), "Open settings" ("Mở cài đặt").

**Log** (thẻ `Export`): "Storage permission: granted=…, canAskAgain=…", "Back from the settings: storage granted=…".

### 3.2. Danh sách file

| Thao tác | Đường dẫn | Nội dung thay đổi |
| --- | --- | --- |
| Sửa | `feature/export/src/main/AndroidManifest.xml` | Quyền ghi tới Android 9, bỏ quyền đọc tự thêm |
| Tạo | `feature/export/src/main/kotlin/com/vgl/draw/animation/feature/export/ExportStorageAccess.kt` | Hỏi quyền, mở cài đặt, giữ quảng cáo |
| Sửa | `feature/export/src/main/kotlin/com/vgl/draw/animation/feature/export/ExportScreen.kt` | Hỏi trước khi xuất, thông báo khi bị từ chối |
| Sửa | `feature/export/src/main/kotlin/com/vgl/draw/animation/feature/export/ExportUiState.kt` | `StorageRefusal` |
| Sửa | `feature/export/src/main/kotlin/com/vgl/draw/animation/feature/export/ExportViewModel.kt` | Nhận câu trả lời, `storageRefusal` |
| Sửa | `feature/export/src/main/res/values/strings.xml` | Ba chuỗi mới |
| Sửa | `feature/export/src/main/res/values-vi/strings.xml` | Bản tiếng Việt |
| Tạo | `feature/export/src/test/kotlin/com/vgl/draw/animation/feature/export/ExportStorageAccessTest.kt` | Test quyền, cài đặt, giữ quảng cáo |
| Sửa | `feature/export/src/test/kotlin/com/vgl/draw/animation/feature/export/ExportRouteTest.kt` | Test hỏi, từ chối, "Try again" |
| Sửa | `feature/export/src/test/kotlin/com/vgl/draw/animation/feature/export/ExportViewModelTest.kt` | Test câu trả lời |
| Sửa | `feature/export/src/test/kotlin/com/vgl/draw/animation/feature/export/ExportScreenScreenshotTest.kt` | Ảnh thông báo |
| Sửa | `feature/export/src/test/kotlin/com/vgl/draw/animation/feature/export/Fakes.kt` | `FakeStorageAccess`, cổng `openGate` của kho dự án giả |
| Tạo | `feature/export/src/test/screenshots/ExportScreen_options_storage_small.png` | Ảnh chuẩn khung thấp |
| Sửa | `app/src/test/kotlin/com/vgl/draw/animation/MergedManifestTest.kt` | Danh sách quyền, `maxSdkVersion` |

### 3.3. Cờ tính năng, quảng cáo, dữ liệu, quyền, thư viện

- Cờ tính năng: Không có.
- Quảng cáo: Không thêm vị trí. Chỉ giữ quảng cáo quay lại app khi màn của hệ thống đang mở.
- Sự kiện phân tích: Không thêm. `export_start` ghi khi xuất thật bắt đầu, nên bị từ chối thì không ghi.
- File R2: Không chạm.
- **Quyền truy cập:** `WRITE_EXTERNAL_STORAGE`, `maxSdkVersion=28`, có trong spec mục 6 và bản đề xuất Q5. Không thêm `READ_EXTERNAL_STORAGE`: dòng `tools:node="remove"` chặn quyền mà công cụ gộp manifest tự thêm.
- **Thư viện và SDK:** Không thêm.

### 3.4. Phương án dự phòng

Không có.

### 3.5. Hành vi đã có bị đổi

| Hành vi cũ | Hành vi mới (câu của mục 3.1) | Test có sẵn khẳng định hành vi cũ | Giữ, hay câu khẳng định mới |
| --- | --- | --- | --- |
| Bấm nút xuất là xuất ngay | Có quyền thì xuất ngay, chưa có thì hỏi | Mọi test bấm nút xuất của `ExportRouteTest`, ví dụ `ExportRouteTest.back_whileExporting_cancels`, `ExportRouteTest.done_showsSaved` (tên sau T-046) | Giữ mọi câu; `FakeStorageAccess` mặc định đã có quyền |
| "Try again" là xuất lại ngay | Như trên | `ExportRouteTest.error_backToEditor_closes` và các test trạng thái lỗi | Giữ |
| Manifest gộp có danh sách quyền cố định | Thêm một quyền | `MergedManifestTest.mergedManifest_permissionsAreExactlyTheAllowedSet` | Câu so danh sách giữ nguyên; danh sách mong đợi thêm đúng một dòng `android.permission.WRITE_EXTERNAL_STORAGE`. `READ_EXTERNAL_STORAGE` không có trong danh sách |

Các test khác mà `scripts/existing-tests.py` liệt kê chỉ trùng tên `Loading`, không liên quan.

## 4. Kiểm thử

Test JVM chạy ở SDK 35, nên `rememberExportStorageAccess` nhận `sdkInt` từ ngoài; test truyền 28 và 29.

| Tiêu chí chấp nhận | Loại test | Tên test hoặc cách kiểm tra |
| --- | --- | --- |
| KB-8: Android 10 trở lên không hỏi | Unit test | `ExportStorageAccessTest.granted_withoutPermission_fromAndroid10`; `ExportRouteTest.storage_granted_neverAsked`; `MergedManifestTest.mergedManifest_storagePermissionEndsAtAndroid9`: đúng một dòng, `maxSdkVersion` là 28 |
| KB-8: Android 8, 9 theo quyền của máy | Unit test | `ExportStorageAccessTest.granted_followsThePhone_onAndroid9`: chưa có quyền thì `false`, có rồi thì `true` |
| KB-8: hỏi khi bấm xuất, cho phép thì xuất ngay | Compose UI test | `ExportRouteTest.storage_askedAtExport_grantedStarts`: mở màn thì chưa hỏi; bấm thì hỏi một lần, runner chưa chạy; cho phép thì runner chạy một lần |
| KB-8: từ chối | Compose UI test | `ExportRouteTest.storage_refused_messageAsksAgain`: thông báo, nút "Allow", không xuất, bấm thì hỏi lại; `storage_refusedAgainAtOnce_messageAgain`: từ chối hẳn ngay sau đó thì thông báo mới có "Open settings" |
| KB-8: từ chối hẳn | Compose UI test | `ExportRouteTest.storage_refusedForGood_opensSettings`; `ExportStorageAccessTest.ask_holdsAds_andTellsWhetherItCanAskAgain`: ba câu trả lời; `ask_twice_onlyOneQuestion`; `ask_noScreen_releasesTheAds` |
| Thông báo chỉ hiện một lần | Compose UI test | `ExportRouteTest.storage_refused_messageOnce`: tự tắt, hay bấm nút, rồi rời màn và quay lại thì không hiện nữa |
| App bị tắt khi hộp hỏi quyền hay cài đặt đang mở | Unit test | `ExportViewModelTest.storageAllowed_whileOpening_startsOnceOpen`: hai đường cho phép lúc dự án chưa mở xong: mở xong mới xuất, đúng một lần; rời app trước đó thì không xuất |
| KB-8: quay lại từ cài đặt | Unit test | `ExportViewModelTest.storageAnswer_startsOrSaysWhy`; `ExportStorageAccessTest.settings_openThePageOfTheApp_andTellTheReturnOnce`: đúng trang của app, màn dựng lại vẫn báo, chỉ báo một lần; `settings_missing_releasesTheAds` |
| Xoay máy lúc có thông báo | Compose UI test | `ExportRouteTest.storage_refusedWhileBuiltAgain_messageShows` |
| "Try again" cũng hỏi | Compose UI test, unit test | `ExportRouteTest.storage_tryAgain_asksToo`; `ExportViewModelTest.storageRefused_onError_backToOptions`: từ chối thì về trạng thái chọn, giữ lựa chọn, có thông báo |
| Màu chữ của nút trong thông báo | Compose UI test | `ExportRouteTest.storage_messageButton_color`: có điểm ảnh màu `inversePrimary` trong khung chữ "Allow" |
| KB-9: màn thấp | Screenshot test | `ExportScreen_options_storage_small.png` (khung `w360dp-h640dp-xxhdpi`): chữ đủ, nút xuất không bị che |
| KB-8, KB-5 trên máy Android 8 hay 9 | Kiểm tra thủ công (máy thật: khác, emulator CI chỉ có Android 14) | Từ chối, "Allow", từ chối hẳn, "Open settings", cho phép, quay lại thì xuất; file có trong thư viện; lần hai có " (2)". Đã làm một lượt trên máy ảo Android 9 (mục 4.1) |

**Ngoại lệ viết test trước:** Không có.

### 4.1. Chạy thử

**Code đủ:** đã viết và chạy ngày 2026-12-28 trên máy dev, nhánh `trial/T-047-quyen-luu` ở `6e5f39cc9a0dbd190d79037e50b88c74d79fa015`, đã gộp code thử của T-046 (`5b29458`). Phiên lấy code bằng `git fetch origin +refs/heads/trial/T-047-quyen-luu:refs/remotes/origin/trial/T-047-quyen-luu`, rồi `git checkout origin/trial/T-047-quyen-luu -- <tệp>` cho từng file của mục 3.2 (trừ ảnh, `_compare.png` và `summary.md`, tự sinh lại), theo thứ tự test trước, rồi tự kiểm lại. File mà task khác đã sửa sau mốc này thì áp phần thay đổi bằng tay. Không xóa nhánh thử trước khi phiên xong. Chỉ bắt đầu sau khi T-046 đã merge.

- Test của `:feature:export`: 282 test, 0 lỗi (gồm 262 của T-046). `:app` cũng qua.
- `scripts/check.sh`: chưa có lượt nào xanh trọn vẹn trên máy dev, nên các phần được chạy riêng:
  - test script: (chạy ở T-046, plan này không đổi script) đỏ một test, "the file deadline also leaves room for the evidence". Đây là phép đo giây, và cũng không đạt trên nhánh chính ở máy này (6 trên 6 lần), không do plan. Script dừng ở đó nên phần Gradle phải chạy bằng tay;
  - phần Gradle với cùng các task, chạy lại ở phiên bản 2: 5022 test, 0 lỗi. ktlint, luật module, lint, build staging và so ảnh của 11 module: qua.
- Trước khi thêm dòng xóa quyền đọc, `mergedManifest_permissionsAreExactlyTheAllowedSet` đỏ vì `READ_EXTERNAL_STORAGE`: test có sẵn bắt đúng lỗi này.
- Máy ảo Android 9, bản staging, quảng cáo thử của Google:
  - bấm "Export MP4": hộp hỏi quyền; từ chối: thông báo có "Allow"; bấm: hỏi lại, có ô "Don't ask again"; từ chối hẳn: nút thành "Open settings", mở đúng trang của app;
  - cho phép trong cài đặt rồi quay lại: không có quảng cáo quay lại app, xuất chạy ngay, tới màn xong; "Movies/Frameloop/My animation 1.mp4" có trong thư viện (MediaStore) với đúng cỡ và loại;
  - "Share" mở Bluetooth (ứng dụng duy nhất trên máy ảo nhận file), "Open in Gallery" mở trình phát của máy, quay lại vẫn ở màn xong;
  - bản lưu `LegacyGalleryStore` của T-046 bằng test tạm: GIF và chuỗi PNG lưu hai lần ra đúng tên " (2)", nội dung khớp từng byte.
- **Chưa chứng minh được:** hủy lúc đang chép trên Android 9 không để lại file và thư mục nào, nhưng lượt thử hủy trước khi có dòng nào trong thư viện, nên việc xóa dòng chỉ có test JVM (`legacy_delete_removesRowAndFile`). Android 8 và máy thật chưa thử. Ảnh chuẩn vẽ trên macOS: phiên ghi lại trên Linux.

## 5. Chấm rủi ro

**Điểm chặn bị chạm:** 3 (quyền mới trong manifest). Quyền đã có trong spec `confirmed`.

| Tiêu chí | Điểm (0 đến 3) | Lý do |
| --- | --- | --- |
| A. Phạm vi thay đổi | 1 | Một module, cộng một test của `:app` |
| B. Độ rõ của yêu cầu | 1 | Spec đủ chữ và luồng; hai câu hỏi ở mục 8 |
| C. Khả năng kiểm chứng tự động | 2 | CI không có emulator Android 8, 9 |
| D. Ảnh hưởng chéo | 2 | Sửa tiếp file của T-046 cùng đợt; manifest gộp của app, khai báo trên Play |
| E. Độ mới của kỹ thuật | 1 | Hỏi quyền đã có mẫu ở màn vẽ (ghi âm) |
| **Tổng** | 7 | **Mức: Cao** vì chạm điểm chặn |

## 6. Ảnh hưởng chéo

- File hoặc thành phần dùng chung bị chạm: manifest gộp của `:app`. Trang app trên Play có thêm một quyền, chỉ với máy Android 9 trở xuống.
- **T-046** phải merge trước: plan này sửa tiếp `ExportScreen.kt`, `ExportViewModel.kt` và test của nó. Nên chạy cùng một đợt.
- Đề xuất thứ tự chạy: ngay sau T-046.

## 7. Điều kiện dừng riêng

- Manifest gộp có thêm quyền nào khác ngoài `WRITE_EXTERNAL_STORAGE` thì dừng.
- T-046 chưa merge thì bỏ qua task.

## 8. Câu hỏi cho người duyệt

1. **Người dùng cho quyền trong trang cài đặt rồi quay lại app thì có xuất ngay không?** Spec nói "cho quyền thì xuất ngay, không cần bấm lại", nhưng viết cho hộp hỏi quyền.
   - Đề xuất của AI: có, xuất ngay với lựa chọn đang có. Người dùng vừa đi cho quyền để xuất. Câu thêm vào spec (KB-8) khi duyệt: "Khi người dùng cho quyền trong trang cài đặt mở từ thông báo rồi quay lại app thì việc xuất bắt đầu ngay."
   - Trả lời: Đồng ý đề xuất của AI (anh Nhật, 2026-12-28, trong phiên).
2. **"Try again" khi quyền đã bị thu lại thì hỏi lại quyền, có được không?** Spec chỉ nói về nút xuất. Trường hợp này hiếm.
   - Đề xuất của AI: có. Không hỏi thì lần thử lại chắc chắn lỗi. Từ chối thì về trạng thái chọn, có cùng thông báo. Câu thêm vào spec (KB-8) khi duyệt: "Khi bấm "Try again" mà chưa có quyền thì app cũng hỏi như khi bấm nút xuất."
   - Trả lời: Đồng ý đề xuất của AI (anh Nhật, 2026-12-28, trong phiên).

**Rà soát độc lập code thử (2026-12-28, agent mới, chỉ đọc):** 0 chặn, 2 nên sửa, 3 ghi chú. Đã sửa: cho phép xong mà không xuất khi app bị tắt giữa chừng; thiếu test cho thông báo hiện lại (thử đối chứng: bỏ dòng đánh dấu thì test mới đỏ); chạm đúp nút xuất; không mở được hộp hỏi. Không sửa: "Try again" ở lỗi 1080p sau khi quyền bị thu lại thì xuất lại thay vì về màn chọn, gần như không xảy ra vì thu quyền làm hệ thống tắt app; phần nối mặc định với `rememberAdSuppression` chỉ mới kiểm trên máy ảo, chưa có test.

Phần sửa sau rà soát chỉ mới qua test JVM; luồng quyền trên máy ảo Android 9 chạy trước phần sửa đó.

**Rà soát plan (2026-12-28, agent mới, chỉ đọc):** 0 chặn, 4 nên sửa cho plan này, đã sửa cả bốn: cách lấy code thử, câu spec viết sẵn, thông báo đè lên nút ở trạng thái lỗi (sửa cả code), điểm D. Phần sửa code cuối này chưa được rà soát lại.

## 9. Quyết định duyệt

<!-- Người duyệt điền, hoặc AI ghi theo lời đồng ý trong phiên của người duyệt, nguyên văn (ADR-0048, phần C). -->

- **Quyết định:** Duyệt (phiên bản 2)
- **Người duyệt:** Nhật, **duyệt chéo:** Nhật (nhóm chỉ có một dev)
- **Ghi chú:** Duyệt trong phiên ngày 2026-12-28, AI ghi theo lời đồng ý nguyên văn: "Đồng ý. Duyệt toàn bộ." Đó là trả lời câu hỏi: "Anh có đồng ý cả hai đề xuất, xác nhận lại spec xuất, duyệt và duyệt chéo plan T-046 bản 3 và T-047 bản 2, duyệt danh sách RUN-20261228-01, và cho tôi merge PR #182 vào nhánh chính để phiên bắt đầu ngay không?"

**Phiên bản 1** đã được Nhật duyệt và duyệt chéo ngày 2026-12-28, trong phiên. Phiên bản 2 thay nó sau khi thử trên điện thoại thật.

## 10. Nhật ký thực hiện

### RUN-20261228-01, phiên bản plan 2

- **Kết quả:** đã merge (PR #184, commit merge `9a0ba83`, 2026-12-28 16:17 UTC).
- **Nhánh, PR:** `claude/T-047-quyen-luu`, PR #184. Script merge không xóa được nhánh: người xóa tay.
- **Đã làm:** phiên chính làm bước 3 tới 5 trong worktree riêng. Áp phần chênh giữa hai nhánh thử (`5b29458..6e5f39c`) thay vì chép cả file, để giữ câu kiểm mà T-046 thêm sau rà soát. Test và khung rỗng `0219f75`, code `54f90bb` (trùng nhánh thử ở mọi file chính). Một ảnh chuẩn mới vẽ trên Linux, không ảnh cũ nào đổi.
- **Test viết trước:** 19 trong 282 test của `:feature:export` và 2 test của `:app` đỏ đúng lý do. Hai test trong số đó (`storage_granted_neverAsked`, `granted_withoutPermission_fromAndroid10`) ban đầu qua ngay, được thêm đối chứng rồi đỏ. Test ảnh không đỏ vì ảnh chuẩn chưa có.
- **Rà soát độc lập:** 0 chặn, 2 nên sửa, 5 ghi chú; rà soát lại: 0 chặn, 0 nên sửa. Đã sửa: thêm câu kiểm "Open settings" vào `storage_refusedAgainAtOnce_messageAgain` (đột biến cố định nhãn "Allow" làm đỏ test này, `storage_refusedForGood_opensSettings` và `storage_refused_messageOnce`); cách áp code thử, như trên.
- **File test đổi sau commit test:** không có, chỉ thêm ảnh chuẩn.
- **Kết quả CI:**
  - `scripts/check.sh`: "Test JVM: 5022 test, 0 lỗi. Ảnh screenshot: 278", "Cổng chất lượng: QUA". Manifest gộp chỉ có `WRITE_EXTERNAL_STORAGE`, `maxSdkVersion` 28.
  - `pr-check` 52331977226 xanh, một vòng.
  - `main-guard`: 52334971701 xanh (guard, ui-test).
- **Lệch so với plan:** Không có. Không tệp nào ngoài mục 3.2.
- **Việc còn lại:** không có trong ticket này.
- **Cần người xem:** luồng quyền trên máy Android 8 hay 9 và ghi chú của rà soát, ở báo cáo phiên.
