---
ticket: T-066
title: TalkBack vào được chế độ chọn nhiều khung
status: done
version: 1
risk_score: 6
risk_level: medium
token_estimate: 6.0M         # trung vị cỡ S của scripts/token-usage.py estimate (16 task)
blocking_points: []
run_order:
reviewer: Nhật
cross_reviewer: Nhật
approved_at: 2027-01-01
lane:                        # để trống: phiên tự chạy; quick: đường làm nhanh có người theo dõi (ADR-0048)
---

# PLAN T-066: TALKBACK VÀO ĐƯỢC CHẾ ĐỘ CHỌN NHIỀU KHUNG

## 1. Tóm tắt

Mỗi khung nhỏ có thêm hành động ngữ nghĩa nhấn giữ, nhãn "Select frames", để TalkBack vào được chế độ chọn nhiều. Đo trên code hiện tại còn thấy hai lỗi cùng chỗ: khung đã chọn không nhận lệnh bấm của TalkBack nên không bỏ chọn được, và chữ "Selected" bị đọc hai lần. Plan sửa cả hai. Chỉ đổi ngữ nghĩa, không đổi cử chỉ chạm và hình vẽ. Kiểm bằng test đọc `AccessibilityNodeInfo`, tức dữ liệu mà TalkBack nhận.

## 2. Hiểu yêu cầu

Ticket xử lý các kịch bản sau trong `features/editor/spec.md`:

| Kịch bản | Tiêu chí chấp nhận | Cách hiểu của AI |
| --- | --- | --- |
| KB-9, tiêu chí 3 | Khi nhấn giữ một khung thì vào chế độ chọn nhiều: thanh "4 frames selected" với đóng, chép, nhân bản, giữ khung, xóa; khung được chọn có dấu chọn | Làm được cả bằng TalkBack: hành động "Select frames" trên khung nhỏ vào chế độ này với khung đó được chọn. Đang chọn thì bấm đúp thêm hay bỏ khung. Dấu chọn được đọc ra đúng một lần |

Spec không có tiêu chí riêng về trợ năng. Yêu cầu trợ năng lấy từ ticket và phản hồi FB-20261220-01.

Thiết kế tham chiếu: `features/editor/design/README.md`, trạng thái `timeline-multiselect`. Không đổi hình nào.

ADR liên quan: ADR-0001 (chỉ sửa trong module feature), ADR-0031 (mục 3.5).

## 3. Giải pháp

### 3.1. Cách làm

Cả ba phần nằm ở khung nhỏ trong `TimelineFrames` (`EditorTimeline.kt`) và `FrameCheck` (`EditorTimelineSelection.kt`).

**1. Hành động nhấn giữ.** Khối `semantics` của khung nhỏ thêm `onLongClick` khi chưa vào chế độ chọn (`selection == null`):

```kotlin
.semantics {
    contentDescription = description
    // For screen readers only: the finger's long press is frameRangeGesture's.
    if (selection == null) {
        onLongClick(label = selectFrames) {
            actions.onFrameLongPress(index)
            true
        }
    }
}
```

- `selectFrames` là `stringResource(R.string.editor_select_frames)`, đọc một lần trong `TimelineFrames`, ngoài `items`.
- Gọi lại callback `onFrameLongPress` đã có. `EditorViewModel` không đổi: hàm này dừng phát, kết thúc vùng chọn trên canvas, ghi log rồi chọn khung.
- Không dùng `combinedClickable`: nó thêm bộ nhận chạm riêng, tranh với `frameRangeGesture`. `onLongClick` trong `semantics` không nhận chạm nào. `frameRangeGesture` giữ nguyên từng dòng.
- Đang chọn thì không có hành động này: bấm đúp đã thêm hay bỏ khung.

**2. Bỏ chọn được khung đã chọn.** Khung nhỏ dùng `selectable(role = Role.Tab)`. Compose coi tab đang chọn là không cần bấm nữa, nên bỏ `ACTION_CLICK` khỏi dữ liệu gửi TalkBack. Vì vậy khung đã chọn không bỏ chọn được. Đổi vai trò theo chế độ:

```kotlin
// A selected tab takes no click from a screen reader, so it could not be unchecked.
role = if (selection != null) Role.Checkbox else Role.Tab,
```

Vẫn dùng `selectable`, nên `SemanticsProperties.Selected` có như cũ. Ngoài chế độ chọn, khung nhỏ vẫn là `Role.Tab`.

**3. Đọc trạng thái một lần.** Trạng thái chọn chỉ đến từ `Selected` của khung. Biểu tượng trong `FrameCheck` thành hình trang trí: `contentDescription = null`. Không ghép "selected" vào nhãn "Frame 3", vì TalkBack tự đọc trạng thái và sẽ thành hai lần. Chữ "Selected", "Not selected" là chữ có sẵn của Compose, đã có bản tiếng Việt.

**Chữ:** thêm `editor_select_frames`: "Select frames" ở `values/`, "Chọn nhiều khung" ở `values-vi/`. Xóa `editor_frame_selected` ở cả hai tệp, vì không còn nơi nào dùng (đã tìm trong toàn repo).

### 3.2. Danh sách file

| Thao tác | Đường dẫn | Nội dung thay đổi |
| --- | --- | --- |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorTimeline.kt` | `onLongClick`, vai trò theo chế độ, KDoc của `TimelineFrames` |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorTimelineSelection.kt` | `FrameCheck`: biểu tượng không có mô tả, KDoc |
| Sửa | `feature/editor/src/main/res/values/strings.xml` | Thêm `editor_select_frames`, xóa `editor_frame_selected` |
| Sửa | `feature/editor/src/main/res/values-vi/strings.xml` | Như trên |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorTimelineSelectionTest.kt` | Test mới ở mục 4 |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorRouteTest.kt` | Test mới ở mục 4 |

Không ảnh chuẩn nào đổi.

### 3.3. Cờ tính năng, quảng cáo, dữ liệu, quyền, thư viện

- Cờ tính năng: Không có
- Quảng cáo: Không chạm
- Sự kiện phân tích: Không chạm
- File R2: Không chạm
- **Quyền truy cập:** Không thêm
- **Thư viện và SDK:** Không thêm

### 3.4. Phương án dự phòng

Không có.

### 3.5. Hành vi đã có bị đổi

| Hành vi cũ | Hành vi mới (câu của mục 3.1) | Test có sẵn khẳng định hành vi cũ | Giữ, hay câu khẳng định mới |
| --- | --- | --- | --- |
| Dấu chọn có mô tả "Selected" | "`contentDescription = null`" | Không test nào kiểm mô tả này. `EditorTimelineSelectionTest.selectedFrame_hasCheck_inSecondary` tìm dấu bằng thẻ và đo màu | Giữ |
| Khung nhỏ luôn là `Role.Tab` | "Đổi vai trò theo chế độ" | Không test nào kiểm vai trò của khung nhỏ. `EditorRouteTest.recreate_keepsFrameAndTool` kiểm `Selected` | Giữ |
| Nhấn giữ và kéo bằng ngón tay | Không đổi: "`frameRangeGesture` giữ nguyên từng dòng" | `EditorTimelineSelectionTest`: `longPress_callsOnFrameLongPress`, `longPress_nearLeftEdgeOfFrame3_selectsFrame3`, `longPressDrag_selectsTenFrames_withAutoScroll`, `swipe_scrollsStrip_withoutSelecting`, `tap_isFrameClick_notSelection`, `tapInSelection_togglesCheck_notCurrent` | Giữ nguyên mọi câu. `assertEquals(listOf(2), longPresses)` còn chứng minh một lần nhấn giữ không gọi callback hai lần |
| Nhấn giữ và kéo bằng ngón tay, với ViewModel thật | Không đổi, như dòng trên | `EditorRouteTest`: `back_closesFrameSelectionFirst`, `back_closesHoldSheet_thenSelection_thenLeaves`, `longPressDrag_duplicate_doublesFrames` | Giữ. Với ViewModel thật, vai trò của khung đổi từ `Tab` sang `Checkbox` ngay giữa cử chỉ, khi ngón còn giữ; ba test này chứng minh cử chỉ vẫn chạy hết |

## 4. Kiểm thử

Số đo trên code hiện tại, đọc `AccessibilityNodeInfo` ở khung `en-w411dp-h891dp-xxhdpi`, dự án 20 khung:

| Khung nhỏ | Mô tả sau khi gộp | `ACTION_CLICK` | `ACTION_LONG_CLICK` |
| --- | --- | --- | --- |
| Chưa vào chế độ chọn, khung khác khung hiện tại | "Frame 4" | có | không |
| Đang chọn, khung đã chọn | "Frame 3", "Selected", cộng `isSelected = true` | **không** | không |
| Đang chọn, khung chưa chọn | "Frame 6" | có | không |

Test của `EditorTimelineSelectionTest` dùng `show`, `state` và các danh sách ghi callback có sẵn của lớp. Thêm hàm phụ trợ, thuộc commit test. Hàm tìm view có `accessibilityNodeProvider` trong cây view của activity rồi hỏi node của khung:

```kotlin
private fun composeView(view: View): View? {
    if (view.accessibilityNodeProvider != null) return view
    if (view !is ViewGroup) return null
    return (0 until view.childCount).firstNotNullOfOrNull { composeView(view.getChildAt(it)) }
}

/** What a screen reader gets for thumbnail [index]. */
private fun info(index: Int): AccessibilityNodeInfo {
    val root = (composeRule as AndroidComposeTestRule<*, *>).activity.window.decorView
    val id = composeRule.onNodeWithTag(EditorTestTags.frame(index)).fetchSemanticsNode().id
    return checkNotNull(composeView(root)?.accessibilityNodeProvider?.createAccessibilityNodeInfo(id))
}
```

| Tiêu chí chấp nhận | Loại test | Tên test hoặc cách kiểm tra |
| --- | --- | --- |
| KB-9, tiêu chí 3: hành động nhấn giữ có nhãn | Compose UI test | `EditorTimelineSelectionTest.longClickAction_callsOnFrameLongPress`: chưa chọn, khung 2: `SemanticsActions.OnLongClick` có nhãn "Select frames"; `info(2).actionList` và `info(0).actionList` (khung 0 là khung hiện tại) đều có `ACTION_LONG_CLICK` với nhãn "Select frames"; `performSemanticsAction(OnLongClick)` trên khung 2 thì `longPresses == [2]`, `clicks` rỗng. Trên code hiện tại nhãn là `null` |
| Như trên: đang chọn thì thêm và bỏ được | Compose UI test | `EditorTimelineSelectionTest.screenReader_togglesEveryFrameWhileSelecting`: `state(selected = 2..3)`. Khung 2 (đã chọn) và 5 (chưa chọn) đều có `ACTION_CLICK` trong `info(i).actionList`; `performSemanticsAction(OnClick)` trên cả hai thì `toggles == [2, 5]`, `clicks` rỗng. Trên code hiện tại đỏ ở khung 2. Phải kiểm `actionList`: `performSemanticsAction` bỏ qua bộ lọc của Compose nên một mình nó vẫn qua trên code lỗi |
| Như trên: trạng thái đọc đúng một lần | Compose UI test | `EditorTimelineSelectionTest.screenReader_readsSelectedOnce`: `state(selected = 2..3)`. Khung 2 `assertIsSelected`, `assertContentDescriptionEquals("Frame 3")` trên cây đã gộp (không đọc `info(2).contentDescription`: Compose chuyển mô tả của khung đã chọn sang một node con, nên nó là `null`), `info(2)` có `isCheckable`, `isChecked` là true và `isSelected` là false. Khung 5 `assertIsNotSelected`, mô tả "Frame 6", `isCheckable` true, `isChecked` false. Không so `stateDescription` ở test này (lý do ở mục 4.1). Khung 0 (hiện tại, không chọn) `assertIsNotSelected`. Khung 2 không có `OnLongClick`. Trên code hiện tại đỏ vì mô tả là "Frame 3", "Selected" |
| Như trên, tiếng Việt | Compose UI test | `EditorTimelineSelectionTest.screenReader_vietnamese`, khung `vi-w411dp-h891dp-xxhdpi`: `state(selected = 2..3)` thì `info(2).stateDescription` là "Đã chọn", `info(5).stateDescription` là "Chưa chọn", đọc từ `AccessibilityNodeInfo`, không phải `SemanticsProperties.StateDescription` (khung nhỏ không đặt thuộc tính này, Compose tự điền khi tạo node); mô tả khung 2 là "Khung 3", kiểm bằng `assertContentDescriptionEquals`; bỏ chế độ chọn thì nhãn `OnLongClick` là "Chọn nhiều khung" |
| Như trên, cả luồng qua ViewModel thật | Compose UI test | `EditorRouteTest.screenReader_selectsAndUnselectsFrames`, dự án 10 khung, chỉ dùng `performSemanticsAction`: `OnLongClick` khung 1 thì thanh chọn hiện, khung 1 được chọn, khung 0 không; `OnClick` khung 3 thì khung 3 được chọn; `OnClick` khung 1 thì khung 1 thôi chọn; `OnClick` khung 3 thì thanh chọn mất và khung 0 (hiện tại) lại là khung được chọn |
| Cử chỉ chạm không đổi | Compose UI test có sẵn | Các test ở hai dòng cuối của mục 3.5 vẫn qua, không sửa |
| Hình không đổi | Screenshot test có sẵn | `verifyRoborazziDebug` qua, không ghi lại ảnh nào |
| Nghe và thao tác bằng TalkBack | Kiểm tra thủ công (máy thật: TalkBack) | Mở dự án có từ 5 khung. Đưa tiêu điểm vào khung 2: nghe gợi ý kiểu "nhấn đúp và giữ để Select frames" (lời dẫn theo bản TalkBack và ngôn ngữ của máy). Nhấn đúp rồi giữ, giữ yên ngón tay: thanh chọn hiện, chỉ khung 2 được chọn (ra một dải thì thử lại, vì TalkBack có thể chuyển thành chạm thật). Nghe vai trò ô đánh dấu ở cả khung đã chọn và chưa chọn. Không đòi có mục "Select frames" trong menu hành động, vì menu đó thường chỉ liệt kê hành động tùy chỉnh. Nhấn đúp khung 4 rồi nhấn đúp lại: chọn rồi bỏ chọn, trạng thái đọc một lần. Tắt TalkBack: nhấn giữ rồi kéo vẫn chọn dải |

**Ngoại lệ viết test trước:** Không có.

### 4.1. Chạy thử

Không cần (E dưới 2), nhưng đã chạy thử ngày 2026-12-31 bằng test tạm không commit, trên commit `be67856`.

- **Lệnh:** `./gradlew :feature:editor:testDebugUnitTest --tests '*EditorTimelineAccessibilityTest' --max-workers=2 -i`
- **Code hiện tại:** ba test đỏ đúng lý do. Nhãn: "expected:<Select frames> but was:<null>". Bấm: "frame 2" không có `ACTION_CLICK`. Mô tả: khung 2 không khớp `[Frame 3]`. Số đo ở đầu mục 4.
- **Code thử (mục 3.1):** `./gradlew :feature:editor:ktlintCheck :feature:editor:verifyRoborazziDebug :feature:editor:testDebugUnitTest --max-workers=2 --continue -i` với `--tests` cho lớp tạm, `EditorTimelineSelectionTest`, `EditorRouteTest` (có thêm `screenReader_selectsAndUnselectsFrames`), `EditorPlaybackScreenTest`, `EditorTourScreenTest`, `EditorScreenTest`, `EditorScreenScreenshotTest`: qua, 211 test, 0 lỗi. Không ảnh chuẩn nào đổi, không câu khẳng định cũ nào phải sửa.
- **Số đo sau khi sửa:** khung chưa chọn có `ACTION_LONG_CLICK` nhãn "Select frames" ("Chọn nhiều khung" ở bản tiếng Việt), kể cả khung hiện tại. Đang chọn thì mọi khung có `ACTION_CLICK`. Khung đã chọn có mô tả "Khung 3", `stateDescription` "Đã chọn", `isChecked = true`, `isSelected = false`; khung chưa chọn có "Chưa chọn".
- **Lỗi gặp khi thử:** ở ngôn ngữ `en`, Robolectric lấy chữ giả lập `en-XC` của Compose, nên `stateDescription` là "Selected" kèm ký tự ẩn và so bằng thì đỏ. Test tiếng Anh vì vậy kiểm `isChecked`; chữ của trạng thái kiểm ở test tiếng Việt.
- **Code thử đầy đủ (2027-01-01):** nhánh `trial/T-066-talkback-chon-khung`, SHA `b230aedff90e78b8e860235faa2fa71b1fbaa4e9`, từ nhánh chính `b90eb80`. Commit `5d46a7c` chỉ có test: năm test mới của mục 4 đỏ đúng lý do. Phiên lấy test trước, thấy đỏ, commit, rồi mới lấy code.
- **`scripts/check.sh` trên SHA đó, máy dev macOS:** phần test của script xanh; phần Gradle đỏ ở `LessonsViewModelTest.thumbnail_loadsOnce` và `thumbnail_failureTriedAgain`, vì mockk không gắn được vào JVM (T-072, không liên quan plan này). Chạy lại phần Gradle với cùng các việc: xanh, "Test JVM: 5123 test, 0 lỗi. Ảnh screenshot: 286", không ảnh nào đổi. Không có lượt `check.sh` nào xanh trọn trong một lần.
- **Chưa chạy:** TalkBack trên máy thật.

## 5. Chấm rủi ro

**Điểm chặn bị chạm:** Không có

| Tiêu chí | Điểm (0 đến 3) | Lý do |
| --- | --- | --- |
| A. Phạm vi thay đổi | 1 | Hai file code và hai file chữ trong `:feature:editor`, không đổi giao diện công khai |
| B. Độ rõ của yêu cầu | 1 | Ticket rõ, nhưng spec không có tiêu chí trợ năng; vai trò của khung khi đang chọn do AI đề xuất (câu hỏi 1) |
| C. Khả năng kiểm chứng tự động | 1 | Dữ liệu gửi TalkBack có test; lời đọc thật cần nghe trên máy |
| D. Ảnh hưởng chéo | 2 | T-059 cũng sửa khung nhỏ trong `EditorTimeline.kt` |
| E. Độ mới của kỹ thuật | 1 | `onLongClick` trong `semantics` và test đọc `AccessibilityNodeInfo` là biến thể nhỏ của cách dùng `semantics` đã có |
| **Tổng** | 6 | **Mức: Trung bình** |

Ticket ghi sơ bộ là thấp. Điểm cao hơn vì T-059 sửa cùng chỗ.

## 6. Ảnh hưởng chéo

- File hoặc thành phần dùng chung bị chạm: không có ngoài `:feature:editor`.
- Task khác trong sprint có thể xung đột: T-059 (hình trong khung nhỏ, plan đang soạn song song) sửa cùng `Box` của khung nhỏ trong `TimelineFrames`. T-066 sửa `selectable` và `semantics` của `Box`; T-059 (theo plan nháp của nó) thêm một `drawBehind` vẽ hình, và cũng sửa `EditorTimelineSelection.kt`. `drawBehind` không tạo node ngữ nghĩa, nên hình không làm TalkBack đọc thêm chữ và không cần mô tả rỗng.
- Đề xuất thứ tự chạy: T-066 trước T-059, vì nhỏ hơn và không đổi ảnh chuẩn; test của T-066 khi đó giữ luôn phần trợ năng cho T-059. Không chạy song song. Thứ tự ngược lại vẫn được, chỉ phải gộp tay ở `Box` đó.

## 7. Điều kiện dừng riêng

Phải sửa `frameRangeGesture` hay một câu khẳng định về cử chỉ chạm (hai dòng cuối của mục 3.5) để test qua, hoặc một ảnh chuẩn đổi, thì dừng.

## 8. Câu hỏi cho người duyệt

1. **Khung nhỏ được đọc là gì khi đang chọn nhiều?** Giữ "tab" như hiện nay thì TalkBack không bỏ chọn được khung đã chọn. Đề xuất của AI: đọc là ô đánh dấu (`Role.Checkbox`) khi đang chọn nhiều, vẫn là tab lúc bình thường. Cách khác là không có vai trò; vẫn bấm được nhưng người dùng không nghe ra đây là chỗ bật tắt.
   - Trả lời: Đồng ý đề xuất của AI (anh Nhật, 2027-01-01, trong phiên).
2. **Nhãn "Select frames" dịch là gì?** Đề xuất của AI: "Chọn nhiều khung", cùng cách nói với lời hướng dẫn "Nhấn giữ một khung để chọn nhiều khung."
   - Trả lời: Đồng ý đề xuất của AI (anh Nhật, 2027-01-01, trong phiên).

**Rà soát độc lập plan (2026-12-31, agent mới, chỉ đọc):** 0 chặn, 3 nên sửa, 2 ghi chú. Nên sửa, đã sửa: bước TalkBack thủ công không đòi mục trong menu hành động; test tiếng Việt ghi rõ đọc `stateDescription` từ `AccessibilityNodeInfo`; mục 3.5 thêm ba test cử chỉ của `EditorRouteTest`. Ghi chú, đã xử lý: test nhấn giữ kiểm thêm `ACTION_LONG_CLICK` có nhãn trong `actionList`; mục 6 bỏ lưu ý về mô tả của hình thu nhỏ, vì T-059 vẽ bằng `drawBehind`.

**Rà soát lại (2027-01-01, agent mới, chỉ đọc):** 0 chặn, 1 nên sửa, 4 ghi chú. Đã sửa: cách kiểm mô tả của khung đã chọn, bước TalkBack thủ công, điều kiện dừng khi ảnh chuẩn đổi, thứ tự import ở code thử.

## 9. Quyết định duyệt

<!-- Người duyệt điền, hoặc AI ghi theo lời đồng ý trong phiên của người duyệt, nguyên văn (ADR-0048, phần C). Plan `lane: quick`: ghi "Duyệt trong phiên làm nhanh" kèm lời đồng ý. -->

- **Quyết định:** Duyệt
- **Người duyệt:** Nhật, **duyệt chéo:** Nhật (nhóm chỉ có một dev)
- **Ghi chú:** Duyệt trong phiên ngày 2027-01-01, AI ghi theo lời đồng ý nguyên văn: "Duyệt toàn bộ." Đó là trả lời câu hỏi: "Anh có duyệt plan T-066 và plan T-059, nhận luôn phần duyệt chéo cho cả hai, cho tôi merge PR #196, #193 và #194 vào nhánh chính khi CI xanh, và viết plan cho T-072 không?"

## 10. Nhật ký thực hiện

### RUN-20270101-01, phiên bản plan 1

- **Kết quả:** đã merge (PR #200, commit merge `730b48b`, 2027-01-01 13:18 UTC).
- **Nhánh, PR:** `claude/T-066-talkback-chon-khung`, PR #200. Script merge không xóa được nhánh: người xóa tay.
- **Đã làm:** lấy code từ nhánh thử `b230aed`: hai tệp test (`b372ca9`), rồi bốn tệp code và chữ (`a62cbea`). Kết quả trùng nhánh thử.
- **Test viết trước:** test JVM mọi module trên code cũ: 5 đỏ, đúng năm test mới của mục 4, đúng lý do (thiếu `OnLongClick`, nhãn `null`, khung 2 không có `ACTION_CLICK`, mô tả có thêm "Selected", `stateDescription` là `null`).
- **Rà soát độc lập:** 0 chặn, 0 nên sửa, 3 ghi chú (báo cáo phiên, mục Cần người kiểm tra).
- **Kết quả CI:** `scripts/check.sh` trên `a62cbea`: QUA, 5123 test, 0 lỗi, 286 ảnh, không ảnh nào đổi. `pr-check` 53141523606 xanh, một vòng. `main-guard`: xem báo cáo phiên.
- **Lệch so với plan:** Không có.
- **Cần người xem:** TalkBack trên máy thật (dòng cuối bảng mục 4).
