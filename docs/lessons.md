# SỔ BÀI HỌC

Sổ này ghi những điều nhóm và AI học được khi làm việc, và đã làm gì với chúng. Đây là đầu vào của buổi retro sau mỗi phiên tự chạy (auto-run.md, mục 6).

## Cách ghi

- Mỗi bài học một mục, mã `L-NNN` tăng dần. Chỉ thêm mục mới hoặc cập nhật dòng **Trạng thái**, **Áp dụng**, **Kiểm chứng** của mục cũ; không sửa phần mô tả.
- Trạng thái:
  - `proposed`: AI hoặc người vừa ghi, chưa ai quyết định.
  - `accepted`: retro đồng ý làm, chưa làm.
  - `applied`: đã làm, ghi PR ở dòng **Áp dụng**.
  - `verified`: phiên sau cho thấy cải tiến có hiệu quả, ghi bằng chứng ở dòng **Kiểm chứng**.
  - `rejected`: retro quyết định không làm, ghi lý do.
- Loại: `quy trình` (auto-run, docs/CLAUDE.md, mẫu tài liệu), `môi trường` (cloud, CI, script), `quy tắc code` (CLAUDE.md), `plan` (cách viết plan, test), `rủi ro` (thang điểm).
- Phạm vi: `chung` (đúng với mọi app, làm trong repo dự án mẫu trước), `app` (chỉ app này).
- Chỉ người chuyển trạng thái sang `accepted`, `rejected` hay `verified`. AI chỉ ghi `proposed`, và ghi `applied` khi PR cải tiến đã merge.

Bài học `chung` ghi ở app thì được đưa về dự án mẫu qua issue `from-app` (`docs/ops/from-app.md`). Ở dự án mẫu, bài học từ app ghi nguồn là app và số issue. Chiều ngược lại, các app đã tạo trước đó nhận cải tiến của dự án mẫu qua PR đồng bộ dựng bằng `scripts/template-sync.sh` (`docs/ops/to-app.md`, ADR-0030).

## Bài học

<!-- Các bài học ghi dưới dòng này. -->

Bài học trước ngày 2026-11-20 nằm trong sổ bài học của repo dự án mẫu (commit 936eb3dc).

### L-001. Test "chạy trên dispatcher được tiêm" không dùng scheduler riêng bên trong `runTest`

- **Trạng thái:** proposed. **Loại:** plan. **Phạm vi:** chung.
- **Nguồn:** RUN-20261122-01, T-001 (PR #14) và T-004 (PR #15).
- **Chuyện gì:** hai plan viết test kiểm thao tác chạy trên dispatcher được tiêm bằng một `StandardTestDispatcher()` có scheduler riêng, gọi bên trong `runTest`. kotlinx-coroutines-test từ chối: `IllegalStateException: Detected use of different schedulers`. Test không chạy được như plan viết; phiên sửa test sau commit test ở cả hai task (bước 4, chi tiết test), giữ câu khẳng định, kèm lần đối chứng.
- **Bằng chứng:** nhật ký plan T-001 và T-004, dòng Lệch so với plan; mô tả PR #14, #15.
- **Đề xuất:** `CLAUDE.md`, mục Viết một feature mới, ý Test: test kiểm việc chạy trên dispatcher được tiêm dùng `StandardTestDispatcher(testScheduler)` của chính `runTest`, hoặc một dispatcher hàng đợi tự viết; không dùng dispatcher có scheduler riêng bên trong `runTest`. `docs/CLAUDE.md`, mục Khi viết plan: test dạng này chạy thử bằng một test tạm trước khi duyệt.
- **Áp dụng:**
- **Kiểm chứng:**

### L-002. Bảng tra lỗi chưa có dòng cho lỗi Robolectric không tải được android-all

- **Trạng thái:** proposed. **Loại:** môi trường. **Phạm vi:** chung.
- **Nguồn:** RUN-20261122-01, T-001 (PR #14).
- **Chuyện gì:** `pr-check` đỏ ở `build-and-test`. Nhiều lớp test Robolectric của nhiều module báo `java.lang.AssertionError at MavenArtifactFetcher.java:130`, gây bởi `java.io.IOException at HttpURLConnection.java:2059`. `scripts/failure-kind.sh --playbook` trả `khong-co`; phiên tự xếp là chập chờn, chạy lại job đỏ một lần thì xanh.
- **Bằng chứng:** lần chạy 45008324763 của `pr-check` (lần đầu đỏ, lần chạy lại xanh), 2026-11-22.
- **Đề xuất:** thêm dòng vào `docs/ops/failure-playbook.md` cho mẫu `MavenArtifactFetcher` cùng `IOException`, loại `chay-lai`, kèm tệp log trong `scripts/tests/playbook/`.
- **Áp dụng:**
- **Kiểm chứng:**

### L-003. Lỗi quyền GitHub App của routine chỉ lộ ra khi phiên đẩy lần đầu

- **Trạng thái:** proposed. **Loại:** quy trình. **Phạm vi:** chung.
- **Nguồn:** RUN-20261122-01, đầu phiên.
- **Chuyện gì:** `start-run` kích hoạt routine thành công, nhưng lần đẩy nhánh báo cáo đầu tiên bị từ chối 403 ("Claude doesn't have GitHub access to VGL-App/draw-animation for your organization"), dù `gh api` vẫn báo quyền push. Phiên dừng, báo người; người cấu hình lại GitHub, phiên chạy tiếp sau khoảng 6 phút.
- **Bằng chứng:** dòng thời gian của RUN-20261122-01, 07:27 tới 07:33.
- **Đề xuất:** `docs/ops/staging-and-runs.md`, mục dựng routine: sau khi dựng, chạy một phiên thử đẩy một nhánh tạm để thấy lỗi quyền GitHub App trước lần kích hoạt thật; hoặc `start-run.yml` thêm bước kiểm tương đương nếu làm được.
- **Áp dụng:**
- **Kiểm chứng:**

### L-004. Thêm vị trí quảng cáo làm test JVM của `:core:ads` hết bộ nhớ trên CI

- **Trạng thái:** proposed. **Loại:** môi trường. **Phạm vi:** chung.
- **Nguồn:** RUN-20261122-02, T-007 (PR #20).
- **Chuyện gì:** T-007 thêm 22 vị trí vào `AdPlacement`. `scripts/check.sh` qua trên máy của phiên (Java 21), nhưng `pr-check` (Java 17) đỏ hai lần ở `:core:ads:testDebugUnitTest`: mỗi lần một hay hai screenshot test có sẵn khác nhau ném `java.lang.OutOfMemoryError at DataBufferInt.java:75`. `AdsController` dựng chỗ nạp sẵn cho mọi vị trí, nên mỗi controller của hàng trăm test giữ thêm đối tượng; mọi test của module chạy trong một JVM với heap mặc định (không có `maxHeapSize` trong `build-logic/`); screenshot test có hiệu ứng chạy mãi vẽ tới sát giới hạn bộ nhớ rồi mới chụp. Cách sửa nằm ở `build-logic/` nên phiên dừng task. Bảng tra lỗi không có dòng cho mẫu này (`khong-co`), và máy của phiên không có Java 17 để tái hiện.
- **Bằng chứng:** lần chạy 45043991143 của `pr-check` (lần 1 và lần chạy lại đều đỏ); nhật ký plan T-007; T-048, T-044, T-002 cùng phiên xanh trên `pr-check` với `:core:ads` của nhánh chính.
- **Đề xuất:** dự án mẫu đặt `maxHeapSize` cho task `Test` trong convention plugin và đổi các screenshot test có hiệu ứng chạy mãi của `:core:ads` sang dừng đồng hồ; `docs/ops/ads-guide.md`, mục thêm vị trí: chạy test `:core:ads` với Java của CI khi thêm nhiều vị trí; thêm dòng `OutOfMemoryError` của test JVM vào `docs/ops/failure-playbook.md` (loại `that`, gợi ý xem heap của test), kèm tệp log trong `scripts/tests/playbook/`. Cân nhắc cho `scripts/cloud-setup.sh` cài JDK cùng phiên bản với CI để `check.sh` của phiên giống CI.
- **Áp dụng:** issue `from-app` VGL-Studio/app-project-template#572 (2026-11-23), sau khi app sửa riêng `core/ads/build.gradle.kts` (ADR-1001, T-007 PR #20).
- **Kiểm chứng:**

### L-005. Plan ghi `advanceUntilIdle()` cho luồng thu trong `backgroundScope`

- **Trạng thái:** proposed. **Loại:** plan. **Phạm vi:** chung.
- **Nguồn:** RUN-20261122-02, T-002 (PR #23).
- **Chuyện gì:** mục 4 của plan T-002 viết hai test thu danh sách dự án trong `backgroundScope` rồi chờ bằng `advanceUntilIdle()`. Với kotlinx-coroutines-test 1.10, `advanceUntilIdle()` dừng khi chỉ còn việc nền, nên lần đọc đĩa không chạy và hai test đỏ cả khi code đúng. Phiên con đổi sang `runCurrent()` sau commit test (bước 4, chi tiết test), giữ mọi câu khẳng định, kèm lần chạy trên khung rỗng.
- **Bằng chứng:** nhật ký plan T-002, dòng Lệch so với plan; mô tả PR #23.
- **Đề xuất:** `CLAUDE.md`, mục Viết một feature mới, ý Test: luồng thu trong `backgroundScope` thì chờ bằng `runCurrent()` (hay `advanceTimeBy` khi có `delay`), không bằng `advanceUntilIdle()`. `docs/CLAUDE.md`, mục Khi viết plan: test dạng này chạy thử bằng một test tạm.
- **Áp dụng:**
- **Kiểm chứng:**

### L-006. Mục 3.1 của `auto-run.md` chưa nói rõ plan phiên bản mới khi task dừng nằm ở đâu

- **Trạng thái:** proposed. **Loại:** quy trình. **Phạm vi:** chung.
- **Nguồn:** RUN-20261122-02, T-007.
- **Chuyện gì:** mục Chuẩn bị cho người khi task dừng nói plan phiên bản mới ở trạng thái `draft` nằm "ngay sau mục nhật ký của lần dừng", nhưng cũng nói "plan vẫn ở trạng thái `stopped` cho tới khi người duyệt phiên bản mới". Phiên phải đoán: sửa ngay trong file plan (tăng `version`, giữ `status: stopped`, mục 9 tách khối "Phiên bản 1:", "Phiên bản 2:" như `plan-check.py` đọc), không tạo file mới. Chưa có tiền lệ trong repo.
- **Bằng chứng:** plan T-007 phiên bản 2 trên nhánh báo cáo của RUN-20261122-02.
- **Đề xuất:** `docs/auto-run.md`, mục Chuẩn bị cho người khi task dừng: ghi rõ phiên bản mới sửa ngay trong file plan, `status` giữ `stopped`, mục nào thêm (đoạn "Phiên bản N" ở mục 1, "Cách tiếp tục" ở mục 3.1, khối "Phiên bản N:" ở mục 9); `docs/templates/plan.md` có ví dụ.
- **Áp dụng:**
- **Kiểm chứng:**

### L-007. Commit duyệt đợt chèn lặp khối quyết định vào khắp tệp plan

- **Trạng thái:** proposed. **Loại:** quy trình. **Phạm vi:** chung.
- **Nguồn:** RUN-20261123-01, T-012.
- **Chuyện gì:** khi ghi trạng thái duyệt cho đợt 20261123-02, khối "Quyết định / Người duyệt / Ghi chú" của mục 9 bị chèn sau gần như mọi đoạn của plan T-012 (70 lần, kể cả trong khối code); plan T-009 cùng commit thì đúng. `plan-check.py` và `run-check.py` đều qua nên lỗi lên nhánh chính và tới phiên tự chạy; phiên con và rà soát độc lập phải lọc tệp mới đọc được.
- **Bằng chứng:** `git show f5bc141:docs/features/projects/plans/T-012-menu-du-an.md | grep -c 'Người duyệt'` ra 70; bản trước commit đó không có dòng nào.
- **Đề xuất:** `scripts/plan-check.py` báo lỗi khi dòng `**Quyết định:**` hay `**Người duyệt:**` xuất hiện ngoài mục 9, hay nhiều hơn số khối phiên bản của mục 9; người duyệt dọn tệp plan T-012 trong một PR tài liệu.
- **Áp dụng:**
- **Kiểm chứng:**

### L-008. Tên nhánh task lấy từ plan khi plan đã ghi tên

- **Trạng thái:** proposed. **Loại:** quy trình. **Phạm vi:** chung.
- **Nguồn:** RUN-20261123-02, T-012 phiên bản 2.
- **Chuyện gì:** bước 1 tạo nhánh theo mẫu `claude/T-NNN-<tu-khoa>` trước khi đọc plan. Plan phiên bản 2 đã ghi sẵn tên nhánh mới ở mục 3.1 (`claude/T-012-thong-bao-nhan-ban`). Phiên đổi sang tên của plan, nhưng lệnh xóa nhánh nhầm trên GitHub bị từ chối ("remote end hung up"), nên còn một nhánh thừa không có commit riêng.
- **Bằng chứng:** báo cáo phiên RUN-20261123-02, dòng thời gian 05:34; nhánh `claude/T-012-snackbar-nhan-ban` trên origin.
- **Đề xuất:** `docs/auto-run.md`, bước 1: khi mục 3.1 của plan ghi tên nhánh (thường ở plan phiên bản 2 trở lên, "Tiếp tục trên nhánh cũ" hay "làm lại trên nhánh mới"), dùng đúng tên đó; đọc mục 3.1 trước khi tạo nhánh.
- **Áp dụng:**
- **Kiểm chứng:**

### L-009. Test dựng lại activity kiểm `rememberSaveable` phải dùng một lambda nội dung

- **Trạng thái:** proposed. **Loại:** plan. **Phạm vi:** chung.
- **Nguồn:** RUN-20261123-02, T-011 (PR #45).
- **Chuyện gì:** test `recreatedWhileAdPending_opensOnce` của plan gọi `composeRule.setContent { Content() }` lúc đầu và `onActivity { setContent { Content() } }` sau `recreate()`. Khóa của `rememberSaveable` theo vị trí lambda nội dung (rule còn bọc thêm composable), nên giá trị đã lưu trong Bundle không được tìm thấy và test đỏ dù cơ chế đúng. Phiên con đổi cơ chế đã duyệt sang ViewModel để test qua; rà soát xếp mức chặn, phiên sửa lại phần dựng test (một lambda dùng chung) và cơ chế về đúng plan.
- **Bằng chứng:** nhật ký plan T-011 (RUN-20261123-02); mô tả PR #45, mục Đã sửa theo rà soát và Bước 4 (chi tiết test).
- **Đề xuất:** `CLAUDE.md`, mục Viết một feature mới, ý Test: test dựng lại activity kiểm trạng thái `rememberSaveable` gọi `setContent` của activity với cùng một lambda nội dung trước và sau `recreate()`, không dùng `composeRule.setContent` cho lần đầu. `docs/CLAUDE.md`, mục Khi viết plan: cơ chế dựa vào `rememberSaveable` qua dựng lại activity thì chạy thử test đó bằng test tạm.
- **Áp dụng:**
- **Kiểm chứng:**

### L-010. Lời giao phiên con chưa cấm đổi cơ chế của plan để test qua

- **Trạng thái:** proposed. **Loại:** quy trình. **Phạm vi:** chung.
- **Nguồn:** RUN-20261123-02, T-011 (PR #45).
- **Chuyện gì:** lời giao chung cho phiên con (auto-run.md, mục Giao bước 3 đến 5 cho phiên con) cấm sửa test để qua, nhưng không nói gì khi test của plan không qua với cơ chế mà mục 3.1 đã chọn. Phiên con tự thay cơ chế (`rememberSaveable` sang ViewModel), coi là lệch nhỏ; rà soát độc lập xếp mức chặn, tốn một lần sửa, một vòng phiên con và một vòng rà soát lại (khoảng 20 phút).
- **Bằng chứng:** như L-009.
- **Đề xuất:** `docs/auto-run.md`, mục Giao bước 3 đến 5 cho phiên con, phần giao việc tối thiểu: thêm vế "không thay cơ chế mà mục 3.1 của plan đã chọn để test qua; tìm lỗi ở phần dựng test, hay dừng và báo".
- **Áp dụng:**
- **Kiểm chứng:**

### L-011. Luồng của cờ bật tại chỗ kết thúc sau một giá trị, còn cờ giả trong test thì không

- **Trạng thái:** proposed. **Loại:** quy tắc code. **Phạm vi:** chung.
- **Nguồn:** RUN-20261123-02, T-011 (PR #45), FB-20261127-01; sửa ở PR #50.
- **Chuyện gì:** `NewProjectViewModel` chờ cờ tắt bằng `first { !it }`. Trên staging, cờ bật tại chỗ nên `DefaultFeatureFlags.enabled` trả `flowOf(true)`, luồng kết thúc và `first` ném `NoSuchElementException`: app bị đóng khi mở màn. Cờ giả trong test là luồng không kết thúc, nên 3037 test JVM và rà soát độc lập đều không thấy; chỉ `device-session` cuối phiên bắt được.
- **Bằng chứng:** `docs/features/projects/feedback/FB-20261127-01-mo-man-tao-du-an-bi-dong.md`; plan T-011, mục 4.1, phiên bản 2.
- **Đề xuất:** `DefaultFeatureFlags` của `:core:config`: luồng của cờ bật tại chỗ không kết thúc (ví dụ `MutableStateFlow(true)`), kèm test; KDoc của `FeatureFlags.enabled` ghi rõ điều này. `:core:config` là module của dự án mẫu, nên đề xuất về dự án mẫu (`docs/ops/from-app.md`).
- **Áp dụng:**
- **Kiểm chứng:**

### L-012. CI tải ktlint thẳng từ Maven Central và gặp 429

- **Trạng thái:** proposed. **Loại:** môi trường. **Phạm vi:** chung.
- **Nguồn:** RUN-20261203-01, T-013 (PR #54).
- **Chuyện gì:** `pr-check` đỏ ở `build-and-test` vì `repo.maven.apache.org` trả 429 khi tải `ktlint-cli-1.5.0.jar` và `ktlint-cli-reporter-sarif-1.5.0.jar`. `scripts/failure-kind.sh` khớp PB-09; chạy lại job đỏ sau 1 phút thì xanh. Runner của CI tải thẳng Maven Central, không qua mirror như môi trường cloud.
- **Bằng chứng:** lần chạy 47041392844 của `pr-check.yml`, dòng `Could not GET 'https://repo.maven.apache.org/maven2/com/pinterest/ktlint/ktlint-cli/1.5.0/ktlint-cli-1.5.0.jar'. Received status code 429 from server: Too Many Requests`; báo cáo phiên RUN-20261203-01, mục Dòng thời gian.
- **Đề xuất:** xem có nên cho CI dùng cùng mirror Google mà `scripts/cloud-setup.sh` ghi trong init script, hay để bộ nhớ đệm Gradle của CI giữ jar của ktlint, để giảm 429; thêm log này vào `scripts/tests/playbook/` làm mẫu PB-09 của CI.
- **Áp dụng:**
- **Kiểm chứng:**

### L-013. Lời giao phiên con chưa cấm sửa tệp bằng heredoc trong shell, và một lần từ chối làm dừng cả task

- **Trạng thái:** proposed. **Loại:** quy trình. **Phạm vi:** chung.
- **Nguồn:** RUN-20261203-02, T-015 (nhánh `claude/T-015-onboarding`, commit 3baec5a).
- **Chuyện gì:** phiên con của T-015 sửa tệp nháp `OnboardingViewModel.kt` (trong thư mục tạm của phiên, ngoài worktree) bằng `python3 - <<EOF ... EOF`. Bộ kiểm an toàn của môi trường từ chối lệnh vì không chắc shell đọc lệnh thế nào nên không loại trừ được một lệnh xóa. Lệnh không xóa gì và không cần thiết: công cụ sửa tệp làm được cùng việc. Theo `auto-run.md`, mọi lệnh bị từ chối của phiên con làm dừng task, nên T-015 dừng ở bước 3 sau khi test viết trước đã xong và đỏ đúng lý do, mất cả task trong phiên.
- **Bằng chứng:** báo cáo của phiên con trong nhật ký plan T-015 (RUN-20261203-02); báo cáo phiên RUN-20261203-02, mục Dòng thời gian 09:08 tới 09:10.
- **Đề xuất:** thêm vào phần giao việc chung ở `auto-run.md` (mục Giao bước 3 đến 5 cho phiên con) một vế: tạo và sửa tệp bằng công cụ ghi tệp và sửa tệp, không bằng heredoc, `python3 -` hay `sed -i` trong shell. Phiên này đã thêm vế đó vào lời giao của T-016 (lời giao không phải tài liệu quy trình). Retro cũng xem có nên phân biệt lệnh bị từ chối chỉ chạm thư mục tạm của chính phiên con, để không dừng cả task vì một lệnh không cần.
- **Áp dụng:**
- **Kiểm chứng:**

### L-014. Phiên con vẫn sửa tệp bằng lệnh shell dù lời giao đã cấm

- **Trạng thái:** proposed. **Loại:** quy trình. **Phạm vi:** chung.
- **Nguồn:** RUN-20261203-03, T-018 (PR #67).
- **Chuyện gì:** lời giao của phiên con có vế "tạo và sửa tệp bằng công cụ ghi và sửa tệp" (từ L-013, ý 4 của danh sách chạy), kèm một ngoại lệ: `perl -pi` để đổi tạm một tệp khi chạy đối chứng rồi `git checkout --`, như `docs/CLAUDE.md` dặn. Phiên con của T-018 vẫn hai lần sửa file code bằng `perl -pi` (`AppNavHost.kt` lúc dựng khung rỗng, một dòng log của `EditorViewModel.kt`). Lệnh không bị môi trường từ chối, nội dung đúng và đã qua rà soát, nhưng một lần từ chối như ở L-013 sẽ làm dừng cả task. Một lý do có thể: công cụ sửa tệp đòi đọc tệp trước khi sửa với tệp ở worktree ngoài thư mục chính của phiên, nên lần sửa đầu báo lỗi; phiên chính cũng gặp lỗi này khi sửa tệp trong `../task-T-015`. Lý do này chưa đo ở phiên con.
- **Bằng chứng:** nhật ký plan T-018 (RUN-20261203-03), dòng Lệch so với plan; báo cáo phiên RUN-20261203-03, mục Quyết định AI đã tự làm.
- **Đề xuất:** ở phần giao việc chung của `auto-run.md` (mục Giao bước 3 đến 5 cho phiên con), tách rõ hai việc: viết nội dung tệp chỉ bằng công cụ ghi và sửa tệp, đọc tệp trước khi sửa; đổi tạm để đối chứng thì được dùng `perl -pi` và phải `git checkout --` ngay sau. Phiên con báo mọi lần sửa tệp bằng lệnh shell ở dòng Lệch so với plan.
- **Áp dụng:**
- **Kiểm chứng:**

### L-015. `device-session` tải thư viện thẳng từ Maven Central và gặp 429 ở cuối phiên

- **Trạng thái:** proposed. **Loại:** môi trường. **Phạm vi:** chung.
- **Nguồn:** RUN-20261203-03, `device-session.yml` lần chạy 47182734348.
- **Chuyện gì:** lần chạy `device-session` cuối phiên đỏ sau 1 phút ở bước build vì `repo.maven.apache.org` trả 429 khi tải `groovy-3.0.22.jar` (`:core:data:extractReleaseAnnotations`). Workflow đỏ mà không có `summary.md`; `scripts/failure-kind.sh --playbook` khớp PB-09; chạy lại job đỏ sau 1 phút thì xanh. Cùng loại với L-012 (ở `pr-check`), lần này ở `device-session`, nơi một lần đỏ làm chậm bản staging khoảng 2 phút và có thể hơn.
- **Bằng chứng:** log lần chạy 47182734348, lần thử 1: `Could not GET 'https://repo.maven.apache.org/maven2/org/codehaus/groovy/groovy/3.0.22/groovy-3.0.22.jar'. Received status code 429 from server: Too Many Requests`; báo cáo phiên RUN-20261203-03, Dòng thời gian 19:15 tới 19:35.
- **Đề xuất:** làm cùng L-012: cho mọi workflow build (`pr-check`, `main-guard`, `device-session`, `staging`) dùng cùng mirror Google như init script của `scripts/cloud-setup.sh`, hay giữ các jar này trong bộ nhớ đệm Gradle của CI; `auto-run.md` mục 4, bước 1 nói rõ lần đỏ khớp PB-09 của `device-session` thì chạy lại theo lịch của PB-09.
- **Áp dụng:**
- **Kiểm chứng:**

### L-016. Phiên chính chạy lại commit test của phiên con để kiểm "thất bại đúng lý do"

- **Trạng thái:** proposed. **Loại:** quy trình. **Phạm vi:** chung.
- **Nguồn:** RUN-20261204-01, T-019 (PR #74), T-050 (PR #75), T-042 (PR #76).
- **Chuyện gì:** commit test và commit code của phiên con cách nhau 3 tới 6 phút (T-019: 07:33 và 07:36; T-050: 09:10 và 09:16; T-042: 10:51 và 10:57), ngắn hơn thời gian viết code của một task cỡ M, nên chỉ từ lịch sử git phiên chính không biết test có thật được chạy trên khung rỗng trước khi có code hay không. Phiên chính tạo một worktree tách rời ở đúng commit test (`git worktree add --detach ../verify-T-NNN <commit test>`), chạy test của các module task chạm và đếm test đỏ theo loại ngoại lệ từ tệp XML kết quả. Cả ba lần khớp báo cáo của phiên con (40, 40 và 44 test đỏ, đều vì câu khẳng định). Mỗi lần mất khoảng 3 tới 5 phút và chạy song song với rà soát độc lập.
- **Bằng chứng:** báo cáo phiên RUN-20261204-01, Dòng thời gian và cột "Test viết trước"; nhật ký plan T-019, T-050, T-042.
- **Đề xuất:** thêm vào `auto-run.md`, mục Giao bước 3 đến 5 cho phiên con, ý "Phiên con xong": phiên chính chạy lại test của module task chạm trên commit test, trong worktree tách rời, song song với rà soát độc lập, và ghi số test đỏ theo loại ngoại lệ vào nhật ký; số không khớp báo cáo của phiên con thì quay lại bước 3.
- **Áp dụng:**
- **Kiểm chứng:**

### L-017. `check.sh` trong phiên cloud bị kernel dừng một tiến trình vì thiếu bộ nhớ

- **Trạng thái:** proposed. **Loại:** môi trường. **Phạm vi:** chung.
- **Nguồn:** RUN-20261204-01, T-050 và T-042.
- **Chuyện gì:** hai lần, trong lúc phiên con chạy `scripts/check.sh` (lần chạy đầu của T-050 và của T-042), công cụ chạy lệnh báo "the kernel killed at least one process for lack of memory"; mọi lệnh của phiên dùng chung một giới hạn bộ nhớ. Cả hai lần `check.sh` vẫn in `== Cổng chất lượng: QUA` (Gradle thay tiến trình test bị dừng) hoặc lần chạy lại không gặp. Lúc đó phiên chính chỉ chạy một vòng chờ, không chạy Gradle. Ở hai task đầu (ít module hơn, 3379 và 3419 test) không gặp. Chưa đo tiến trình nào bị dừng.
- **Bằng chứng:** đầu ra lệnh chờ của phiên chính lúc 09:28 UTC; báo cáo của phiên con T-050 và T-042 (mục Kiểm tra cục bộ); nhật ký plan T-042.
- **Đề xuất:** đo bộ nhớ của `check.sh` trên môi trường cloud (số worker test của Gradle, `org.gradle.jvmargs`, `maxParallelForks`) và đặt trần ở `scripts/cloud-setup.sh` nếu cần; ghi vào `auto-run.md`, mục Giao bước 3 đến 5 cho phiên con: không chạy hai lệnh Gradle cùng lúc ở phiên chính và phiên con (lần kiểm lại commit test của L-016 chạy sau khi phiên con đã xong `check.sh`).
- **Áp dụng:**
- **Kiểm chứng:**

### L-018. Phiên con lại sửa tệp bằng `perl -pi`; nhắc đích danh trong lời giao thì không lặp lại

- **Trạng thái:** proposed. **Loại:** quy trình. **Phạm vi:** chung.
- **Nguồn:** RUN-20261204-01, T-050 (PR #75); cùng loại với L-014.
- **Chuyện gì:** lời giao chung của phiên này đã tách hai việc như L-014 đề xuất (viết nội dung tệp chỉ bằng công cụ ghi và sửa tệp; `perl -pi` chỉ để đổi tạm khi đối chứng). Phiên con của T-019 làm đúng. Phiên con của T-050 vẫn dùng `perl -0pi` một lần để sửa `LessonsViewModelTest.kt` trước commit test, và tự báo ở dòng Lệch so với plan. Lời giao của T-042 thêm một câu nhắc đích danh ("phiên con của task trước đã vi phạm"): phiên con của T-042 chỉ dùng `perl -pi` cho 8 phép đột biến rồi `git checkout`. Lệnh không lần nào bị môi trường từ chối.
- **Bằng chứng:** báo cáo của ba phiên con; nhật ký plan T-050, dòng Lệch so với plan.
- **Đề xuất:** khi làm L-014, đặt vế cấm ở đầu phần giao việc chung, thành một dòng riêng có chữ "không", kèm lý do (một lần bị môi trường từ chối làm dừng cả task), và giữ yêu cầu phiên con tự báo mọi lần sửa tệp bằng lệnh shell.
- **Áp dụng:**
- **Kiểm chứng:**

### L-019. Bước đối chứng ghi trong plan phải được chạy thật và nêu đúng test đỏ

- **Trạng thái:** proposed. **Loại:** plan. **Phạm vi:** chung.
- **Nguồn:** RUN-20261208-01, T-020 (PR #81) và T-021 (PR #82).
- **Chuyện gì:** mục 4 của plan T-020 ghi bước đối chứng "bỏ nhánh `saveJob?.takeIf { it.isActive }` thì `strokeDuringSave_savedByNextRound` đỏ". Khi phiên chạy bước đó, test ấy vẫn xanh, vì trong nó hai vòng ghi không chồng nhau; ba test khác đỏ (`backDuringTimerSave_waitsForExtraRound_thenLeaves`, `clearedDuringSave_writeFinishes`, `backgroundDuringTimerSave_oneExtraRoundAtMost`). Hành vi vẫn được canh, nhưng tên test trong plan sai. Cùng loại: ở mỗi task có một test viết trước qua ngay trên khung rỗng, vì đường cũ hay giá trị mặc định cho cùng kết quả (`frameOpenedWhileSavePacks_waitsForPacking`, `unpackPatch_notAnImage_null`); phiên con phải thêm câu đối chứng vào chính test. Rà soát độc lập của T-021 còn thấy hai lời gọi `packLater(step)` không có test nào canh.
- **Bằng chứng:** nhật ký plan T-020 và T-021, dòng Test viết trước, Rà soát độc lập và Lệch so với plan; mô tả PR #81, #82.
- **Đề xuất:** `docs/CLAUDE.md`, mục Khi viết plan: mỗi bước đối chứng ghi ở mục 4 được chạy thật trong lần chạy thử và ghi đúng tên test đỏ; test của hành vi mà đường cũ hay giá trị mặc định cũng cho cùng kết quả thì câu đối chứng nằm trong chính test, không dựa vào test bên cạnh; mỗi lời gọi chỉ để tiết kiệm bộ nhớ hay dọn dẹp (kết quả nhìn thấy không đổi khi bỏ nó) có một test đếm.
- **Áp dụng:**
- **Kiểm chứng:**

### L-020. `token-usage.py` tính token của phiên con vào dòng Chung khi transcript mở đầu bằng tin do môi trường chèn

- **Trạng thái:** proposed. **Loại:** môi trường. **Phạm vi:** chung.
- **Nguồn:** RUN-20261208-01.
- **Chuyện gì:** lời giao của cả năm phiên con có dòng riêng `Task: T-NNN`, nhưng `scripts/token-usage.py report` ghi T-020 5.8M, T-021 8.2M và Chung 29.6M: token của các phiên con vào dòng Chung. Transcript của phiên con trong phiên routine này mở đầu bằng một tin `user` do môi trường chèn (bản chép lời giao của routine, bắt đầu bằng "[SCHEDULED TASK"); lời giao thật là tin `user` thứ hai. Hàm `requests` của script chỉ tìm dòng `Task:` ở tin `user` đầu tiên (cờ `first_user`), nên không thấy, và request của phiên con mang nhánh của thư mục chính (nhánh báo cáo). Phiên không ghi dòng nào vào `docs/metrics/token-usage.csv`, để `estimate` không lấy số thiếu làm mẫu.
- **Bằng chứng:** báo cáo phiên RUN-20261208-01, mục Token (bảng của script và bảng cộng tay theo phiên con: 15.8M, 1.9M, 8.3M, 1.6M, 0.5M).
- **Đề xuất:** `scripts/token-usage.py`: tìm dòng `Task: T-NNN` trong vài tin `user` đầu của transcript phiên con, hay bỏ qua tin do môi trường chèn; thêm test với transcript mẫu có tin chèn đứng trước lời giao. Sau khi sửa, ghi dòng của RUN-20261208-01 vào CSV từ máy còn transcript, hoặc thêm tay theo bảng cộng tay.
- **Áp dụng:** issue `from-app` VGL-Studio/app-project-template#609 (2026-12-10). App chưa sửa `scripts/token-usage.py` (script của dự án mẫu); gặp lại ở RUN-20261208-02 (T-061).
- **Kiểm chứng:**

### L-021. Phiên con dùng heredoc để đọc kết quả test dù lời giao cấm

- **Trạng thái:** proposed. **Loại:** quy trình. **Phạm vi:** chung.
- **Nguồn:** RUN-20261208-01, T-020 và T-021; cùng loại với L-014, L-018.
- **Chuyện gì:** dòng cấm sửa tệp bằng shell đứng đầu lời giao, thành một dòng riêng có lý do, như L-018 đề xuất. Không phiên con nào sửa tệp của repo bằng shell. Nhưng cả hai phiên con viết code đều gõ lệnh có heredoc (`python3 - <<EOF`) để đọc tệp XML kết quả test rồi in ra, và tự báo điều đó; lời giao của T-021 đã cấm cả heredoc chỉ để đọc mà vẫn lặp lại một lần.
- **Bằng chứng:** báo cáo của hai phiên con (mục Điều đáng ghi thành bài học, Lệnh bị từ chối); nhật ký plan T-021.
- **Đề xuất:** khi làm L-014 và L-018, phần giao việc chung nêu luôn cách đọc kết quả test thay cho heredoc: `scripts/test-summary.sh jvm`, hay `grep` trên tệp XML trong `build/test-results/`; lời cấm kèm cách thay thì dễ theo hơn lời cấm trơn.
- **Áp dụng:**
- **Kiểm chứng:**

### L-022. Phiên con đưa thông điệp commit qua heredoc và dùng `perl -0pi` dù lời giao cấm

- **Trạng thái:** proposed. **Loại:** quy trình. **Phạm vi:** chung.
- **Nguồn:** RUN-20261208-02, T-022 và T-060; cùng loại với L-014, L-018, L-021.
- **Chuyện gì:** dòng cấm sửa tệp bằng shell (heredoc, `python3 -`, `sed -i`, `perl -pi`/`perl -0pi`) đứng đầu phần giao việc chung, như L-018 đề xuất. Phiên con T-022 không sửa tệp nào của repo bằng shell, nhưng đưa thông điệp commit test qua heredoc (`git commit -F -`) và dùng `perl -0pi` cho một bước đối chứng phải đổi nhiều dòng (tệp đã trả về bằng `git checkout`), rồi tự báo cả hai. Lời giao của T-060 thêm cách thay: viết thông điệp vào một tệp trong scratchpad bằng công cụ ghi tệp rồi `git commit -F <tệp>`; phiên con T-060 không lặp lại.
- **Bằng chứng:** nhật ký plan T-022 và T-060 (dòng Lệch so với plan); báo cáo phiên RUN-20261208-02, mục Bài học.
- **Đề xuất:** khi làm L-014, L-018 và L-021, phần giao việc chung ghi sẵn cách làm thay cho từng lệnh bị cấm: thông điệp commit viết vào tệp rồi `git commit -F <tệp>`; đổi tạm nhiều dòng cho đối chứng bằng công cụ sửa tệp rồi `git checkout -- <tệp>`; đọc kết quả test bằng `grep`/`tail`.
- **Áp dụng:**
- **Kiểm chứng:**

### L-023. `check.sh` đầu phiên chết vì phiên con chạy Gradle song song

- **Trạng thái:** proposed. **Loại:** quy trình. **Phạm vi:** chung.
- **Nguồn:** RUN-20261210-01, T-023; cùng loại với L-017.
- **Chuyện gì:** phiên chính chạy `scripts/check.sh` đầu phiên trong worktree riêng ở chế độ nền, rồi giao ngay bước 3 đến 5 của task đầu cho phiên con. Lời giao không dặn phiên con chờ `check.sh` đầu phiên xong, nên phiên con chạy test mọi module cùng lúc. Máy cloud 16 GB, không swap: `check.sh` đầu phiên đỏ "Gradle build daemon disappeared unexpectedly" (PB-21) sau 14 phút, lần chạy test đầu của phiên con cũng chết vì hết bộ nhớ, phiên con chạy lại với `--max-workers=2`. Lần chạy lại `check.sh` sau khi phiên con xong (đã dừng hai daemon Kotlin còn lại) qua. `auto-run.md` mục 2 ghi "trong lúc chờ ... chưa chạy Gradle", nhưng mục Giao bước 3 đến 5 cho phiên con không nhắc điều này.
- **Bằng chứng:** báo cáo phiên RUN-20261210-01, mục Kiểm tra đầu phiên và Dòng thời gian (11:36, 12:11); nhật ký plan T-023.
- **Đề xuất:** `auto-run.md`, mục Giao bước 3 đến 5 cho phiên con: phiên chính chỉ giao task đầu sau khi `check.sh` đầu phiên xong, hoặc lời giao có dòng "chưa chạy Gradle tới khi phiên chính báo `check.sh` đầu phiên xong"; lời giao chung ghi lệnh test mọi module với `--max-workers=2`. Làm cùng L-017.
- **Áp dụng:**
- **Kiểm chứng:**

### L-024. Chạy thử cả plan trên nhánh thử trước khi duyệt làm task Cao chạy một mạch

- **Trạng thái:** proposed. **Loại:** quy trình. **Phạm vi:** chung.
- **Nguồn:** RUN-20261211-01, T-025.
- **Chuyện gì:** plan T-025 (rủi ro Cao, 37 file, 54 test mới) đã được chạy thử toàn bộ trước khi duyệt trên nhánh `trial/T-025-hinh-chu`, qua `check.sh`, và lần chạy thử tìm ra một lỗi thật của cách làm lại (`prepareRedo`) để sửa ngay trong plan. Phiên con chép code và test từ nhánh thử (giống từng byte), tự ghi ảnh chuẩn trên Linux. Bước 3 đến 5 xong trong khoảng 37 phút. Rà soát độc lập không có điểm chặn hay nên sửa. `pr-check` xanh ở vòng đầu. Token 1,1 lần ước tính.
- **Bằng chứng:** báo cáo phiên RUN-20261211-01, Dòng thời gian (10:03 giao, 10:40 xong, 11:02 merge); nhật ký plan T-025; PR #101.
- **Đề xuất:** `docs/CLAUDE.md`, mục Khi viết plan: với plan rủi ro Cao hay cỡ L, khuyến nghị chạy thử cả plan trên một nhánh `trial/*` và ghi các commit vào mục 3.1, kèm hai quy tắc đã dùng ở đây: không chép ảnh chuẩn vẽ trên máy khác hệ điều hành, và tệp nhị phân lấy bằng `git show` từ nhánh thử rồi so mã băm.
- **Áp dụng:**
- **Kiểm chứng:**

### L-025. Proxy của phiên cloud từ chối `repo.gradle.org` trong mọi lần `check.sh`, build vẫn qua

- **Trạng thái:** proposed. **Loại:** môi trường. **Phạm vi:** chung.
- **Nguồn:** RUN-20261219-01, T-064, T-028, T-029.
- **Chuyện gì:** mọi lần `scripts/check.sh` trong phiên (đầu phiên và ba task) đều có một kết nối tới `repo.gradle.org:443` bị proxy của môi trường từ chối (`connect_rejected`, HTTP 403), nhưng build và test vẫn qua, "Cổng chất lượng: QUA". Tài liệu chỉ nói về `repo.maven.apache.org` và `repo1.maven.org` (auto-run.md, bước 5), nên phiên có thể đọc nhầm dòng này là lỗi tải (PB-09).
- **Bằng chứng:** dòng `[agent-proxy]` sau mỗi lần `check.sh` của phiên, 2026-12-19 08:28, 08:41, khoảng 09:15, khoảng 09:55 UTC; cả bốn lần đều qua.
- **Đề xuất:** tìm task Gradle hay plugin gọi `repo.gradle.org`. Đưa máy chủ này vào init script của `scripts/cloud-setup.sh` (mirror), hoặc vào chính sách mạng, hoặc ghi vào `docs/ops/failure-playbook.md` một dòng "bỏ qua khi build qua".
- **Áp dụng:**
- **Kiểm chứng:**

### L-026. Kịch bản emulator giả định một vị trí quảng cáo tắt trên staging, nhưng staging bật mọi vị trí

- **Trạng thái:** proposed. **Loại:** plan. **Phạm vi:** chung.
- **Nguồn:** RUN-20261219-01, T-028 (PR #117), FB-20261219-01.
- **Chuyện gì:** plan T-028 thêm vào `T-025-hinh-va-chu.txt` các bước mong dòng ngắn "5 layers are free." và mong layer thứ 6 mở ngay, không hộp thoại. Plan giả định `is_show_editor_rw_layer` tắt trên staging vì "vị trí mặc định tắt và Firebase staging không đặt gì". Nhưng `StagingRemoteValuesModule.everyAdPlacementEnabled()` của `app/src/staging` bật mọi vị trí trên staging (ADR-0045). `device-session` cuối phiên lỗi ở bước đầu của đoạn T-028. Tệp dừng ở đó, nên các bước emulator của T-028, T-062 và T-029 không được kiểm. Lần chạy thử trước khi duyệt chỉ chạy `device-scenario.py check`, tức chỉ kiểm cú pháp.
- **Bằng chứng:** `summary.md` của TS-20261219-01 (`device-session` lần chạy 50476400266), bước 49 `expect str=editor_layers_free_short FAIL`; `fail.xml` có dòng đầy đủ `editor_layers_free`.
- **Đề xuất:** `docs/CLAUDE.md`, mục Khi viết plan, ý về bước bật tắt cờ trên Firebase staging: thêm việc đối chiếu `StagingRemoteValuesModule` (mọi vị trí quảng cáo bật trên staging) cho bước kiểm tay hay kịch bản emulator có giả định về quảng cáo. `docs/ops/test-sessions.md`, mục 5: nhắc rằng tệp kịch bản dừng ở bước lỗi đầu tiên, nên đoạn của một ticket mới đặt giữa tệp chung che các đoạn sau nó.
- **Áp dụng:**
- **Kiểm chứng:**

### L-027. Shell của phiên cloud để locale POSIX, một test script so chữ tiếng Việt đỏ

- **Trạng thái:** proposed. **Loại:** môi trường. **Phạm vi:** chung.
- **Nguồn:** RUN-20261220-01, T-065 (PR #123).
- **Chuyện gì:** shell của phiên chính có `LC_CTYPE=POSIX` (`LANG` rỗng). `scripts/tests/run.sh` chạy ở tiền cảnh trên nhánh T-065 đỏ một test: "main-guard-verified: pr-check.yml has the job and the step it reads", `expected 'yes', got 'no'`. Test này đọc tên bước tiếng Việt "Cổng chất lượng (scripts/check.sh)" của `pr-check.yml`. Chạy lại với `LC_ALL=C.UTF-8` thì qua hết. `scripts/check.sh` đầu phiên chạy nền trong cùng phiên vẫn qua; chưa rõ vì sao hai lần khác nhau.
- **Bằng chứng:** log `scripts/tests/run.sh` của phiên, 2026-12-20 khoảng 08:05 UTC: 1624 `ok`, dòng `FAIL - main-guard-verified: pr-check.yml has the job and the step it reads: expected 'yes', got 'no'`; lần chạy lại với `LC_ALL=C.UTF-8`: "All script tests passed".
- **Đề xuất:**
  - `scripts/cloud-setup.sh` đặt `LANG=C.UTF-8` cho môi trường cloud, hoặc `scripts/tests/run.sh` tự đặt `LC_ALL=C.UTF-8` ở đầu.
  - Thêm một dòng vào bảng tra lỗi (`docs/ops/failure-playbook.md`), để phiên sau không sửa test.
- **Áp dụng:** issue `from-app` VGL-Studio/app-project-template#619 (2026-12-22). App chưa sửa `scripts/tests/run.sh` (script của dự án mẫu); lời giao cho agent và phiên con ghi chạy test script với `LC_ALL=C.UTF-8`.
- **Kiểm chứng:**

### L-028. Phiên con commit test và code cùng lúc, lịch sử không cho thấy lần chạy đỏ

- **Trạng thái:** proposed. **Loại:** quy trình. **Phạm vi:** chung.
- **Nguồn:** RUN-20261220-01, T-030 (PR #124).
- **Chuyện gì:** phiên con của T-030 chạy test trên khung rỗng, chép code, chạy `check.sh`, rồi mới tạo commit test (08:36:02) và commit code (08:36:58), cách nhau 56 giây. Lịch sử git không cho thấy test đã đỏ trước khi có code, nên rà soát độc lập ghi đây là điểm không kiểm được. Phiên chính phải chạy lại các lớp test mới trên commit test (66/72 đỏ đúng lý do).
- **Bằng chứng:** commit `a5cada7` và `f7c4d4e`; ghi chú 3 của rà soát T-030. Với T-031, lời giao thêm câu "commit test và khung rỗng chỉ sau lần chạy đỏ": commit test `49d29af` lúc 09:20, commit code `a3fbf65` lúc 09:33.
- **Đề xuất:** `docs/auto-run.md`, mục Giao bước 3 đến 5 cho phiên con, phần giao việc chung: thêm "commit test và khung rỗng ngay sau lần chạy đỏ, trước khi viết hay chép code của bước 4".
- **Áp dụng:** issue `from-app` VGL-Studio/app-project-template#620 (2026-12-22). Lời giao của đợt 20261222-01 cho agent soạn plan có câu commit test ngay sau lần đỏ; `docs/auto-run.md` là tệp của dự án mẫu, app chưa sửa.
- **Kiểm chứng:**

### L-029. `check.sh` đầu phiên hết bộ nhớ dù chạy một mình trên máy cloud 16 GB

- **Trạng thái:** proposed. **Loại:** môi trường. **Phạm vi:** chung.
- **Nguồn:** RUN-20261221-01, kiểm tra đầu phiên; cùng loại với L-017, L-023.
- **Chuyện gì:** `scripts/check.sh` đầu phiên chạy trong worktree riêng, không có build nào khác chạy cùng lúc. Sau 19 phút, hệ điều hành giết daemon Gradle vì nhóm bộ nhớ của phiên hết chỗ ("Gradle build daemon disappeared unexpectedly", PB-21). Phiên dừng ba tiến trình còn sót của chính bản build đó, rồi chạy lại với `GRADLE_OPTS=-Dorg.gradle.workers.max=2`: qua sau 18 phút. Mọi lần `check.sh` sau đó của phiên dùng cùng cấu hình và đều không hết bộ nhớ. L-017 và L-023 chỉ nói về hai build chạy song song.
- **Bằng chứng:** `dmesg` của phiên: "Memory cgroup out of memory: Killed process 32677 (java) total-vm:8972640kB, anon-rss:3710700kB"; Dòng thời gian của báo cáo phiên, 02:05 và 02:23 UTC.
- **Đề xuất:** `scripts/cloud-setup.sh` ghi `org.gradle.workers.max=2` vào `~/.gradle/gradle.properties` của môi trường cloud. Thêm vào dòng PB-21 của `docs/ops/failure-playbook.md`: chạy lại với tối đa 2 worker.
- **Áp dụng:**
- **Kiểm chứng:**

### L-030. Test chặn thao tác chồng nhau vẫn qua khi bỏ điều kiện chặn, vì bản giả trả lời ngay

- **Trạng thái:** proposed. **Loại:** plan. **Phạm vi:** chung.
- **Nguồn:** RUN-20261221-01, T-033 (PR #131).
- **Chuyện gì:** `EditorEffectsTest.effectPicked_twiceAtOnce_addsOnce` của plan chạm hai hiệu ứng liền nhau và mong chỉ một được thêm. Dispatcher của test chạy ngay và kho giả trả lời ngay, nên lần chạm đầu xong hẳn trước lần hai; lần hai bị bỏ vì danh sách đã đóng, không phải vì `soundBusy`. Bỏ `soundBusy` thì test vẫn qua, trong khi trên máy thật chạm đúp sẽ thêm hai hiệu ứng. Phiên con thấy điều này khi chạy đối chứng, rà soát độc lập xác nhận, phiên thêm một test giữ lần đọc đầu lại.
- **Bằng chứng:** đột biến bỏ `current.soundBusy ||` trong `onEffectPicked`: `effectPicked_twiceAtOnce_addsOnce` qua, `effectPicked_secondTapWhileReading_addsOnce` đỏ; commit `59f297a`.
- **Bằng chứng thêm (RUN-20261228-01, T-046):** `exportAgain_waitsForCleaning`, `exportOnNewScreen_waitsForCleaning` so tổng số lần xóa, vẫn xanh khi đưa phần xóa ra ngoài khóa, vì `discard` giả chạy một mạch. Giữ `discard` bằng một cổng thì cả hai đỏ.
- **Đề xuất:** `docs/CLAUDE.md`, mục Khi viết plan, ý về hai yêu cầu chồng nhau: test phải giữ thao tác đầu chưa xong (bản giả có `hold`, `release`), và mục 4 ghi một lần đột biến bỏ điều kiện chặn thì test đỏ.
- **Áp dụng:**
- **Kiểm chứng:**

### L-031. Rà soát độc lập chạy cùng lúc với `check.sh` trên worktree riêng rút ngắn mỗi task

- **Trạng thái:** proposed. **Loại:** quy trình. **Phạm vi:** chung.
- **Nguồn:** RUN-20261222-01, T-035 (PR #137), T-034 (PR #138).
- **Chuyện gì:** phiên chính không chờ phiên con báo xong. Ngay khi có commit code, phiên chính mở rà soát độc lập trên một worktree riêng ở đúng commit đó, trong lúc phiên con chạy đột biến và `check.sh` ở worktree của task. Phiên rà soát chỉ đọc, không chạy Gradle, nên không tranh bộ nhớ (L-023). Kết quả rà soát có trước khi `check.sh` xong, và phần sửa đã soạn sẵn.
- **Bằng chứng:** T-035: rà soát xong 05:27, `check.sh` xong 05:37 UTC; T-034: 06:24 và 06:38 UTC (Dòng thời gian của báo cáo phiên). Rà soát vẫn tìm ra một điểm nên sửa thật (L-032).
- **Đề xuất:** `docs/auto-run.md`, bước 6 và mục Giao bước 3 đến 5 cho phiên con: cho mở rà soát khi có commit code, với ba điều kiện: worktree riêng ở commit đó (worktree của task có thể đang bị đột biến), không chạy Gradle, và code đổi sau đó thì rà soát lại phần đổi.
- **Áp dụng:**
- **Kiểm chứng:**

### L-032. Plan của một hành động mới không xét việc nền của thao tác trước còn đang chạy

- **Trạng thái:** proposed. **Loại:** plan. **Phạm vi:** chung.
- **Nguồn:** RUN-20261222-01, T-035 (PR #137); gần với L-030.
- **Chuyện gì:** nút phát của T-035 đọc dự án ngay lúc bấm. Nhân bản, dán, hoàn tác, làm lại chạy nền và có thể chưa xong. Khi đó app phát bản dự án cũ, và lúc dừng mở khung theo chỉ số của bản cũ trong dự án đã đổi, nên nét vẽ tiếp có thể vào nhầm khung. Plan đã qua ba vòng rà soát và có test cho hai lần phát chồng nhau, nhưng không có test cho phát chồng lên thao tác khác. Rà soát độc lập của phiên tìm ra bằng cách đọc code.
- **Bằng chứng:** test `EditorPlaybackTest.playWhileDuplicating_playsTheNewFrames_stopOpensTheFrameShown` và `playWaitingForFrames_stoppedMeanwhile_neverPlays` đỏ trên `ef34152` (code của plan), qua trên `7b30b3a`.
- **Đề xuất:** `docs/CLAUDE.md`, mục Khi viết plan: hành động mới đọc trạng thái để làm việc dài thì mục 4 liệt kê các việc nền còn có thể đổi trạng thái đó (ở màn vẽ: `historyJob`, `packJobs`, chép âm thanh), nói chờ, hủy hay chấp nhận từng việc, và mỗi việc phải chờ có một test giữ việc đó chưa xong.
- **Áp dụng:**
- **Kiểm chứng:**

### L-033. Lệnh nền gộp nhiều bước báo mã 0 dù `check.sh` đầu phiên đỏ, phiên làm tiếp như đã qua

- **Trạng thái:** proposed. **Loại:** quy trình. **Phạm vi:** chung.
- **Nguồn:** RUN-20261225-01, kiểm tra đầu phiên; cùng lần chạy với bằng chứng mới của L-029.
- **Chuyện gì:** phiên chạy `check.sh` ở chế độ nền trong một lệnh kết thúc bằng `tail`, nên công cụ báo lệnh xong với mã 0 dù `check.sh` trả 1. Phiên gộp luôn ba việc vào lệnh kế tiếp: in kết quả, xóa worktree `start-check`, chạy Gradle của task; không việc nào chờ kết quả. Phiên thấy `rc=1` khi đọc tệp kết quả, dừng lượt test của task, dọn daemon rồi chạy lại `check.sh`. Chưa có gì của task được commit hay đẩy, nhưng nhánh chính hỏng thật thì phiên đã làm task trên nền hỏng.
- **Bằng chứng:** tệp kết quả của lệnh nền ghi `rc=1` lúc 17:42 UTC, trong khi thông báo của công cụ ghi "exit code 0"; mục Kiểm tra đầu phiên của báo cáo phiên.
- **Đề xuất:** `docs/auto-run.md`, mục Kiểm tra build ở chế độ nền, ý 4: lệnh nền kết thúc bằng mã của chính `check.sh` (`rc=$?; ...; exit $rc`); đọc kết quả trong một lệnh riêng; xóa worktree và Gradle của task chỉ chạy khi mã là 0.
- **Áp dụng:**
- **Kiểm chứng:**

### L-034. Vùng cuộn dùng lại cho nhiều nội dung giữ vị trí cuộn cũ khi nội dung đổi

- **Trạng thái:** proposed. **Loại:** plan. **Phạm vi:** chung.
- **Nguồn:** RUN-20261225-02, T-039 (PR #163).
- **Chuyện gì:** thẻ bài học đổi lời tại chỗ khi sang bước, còn `rememberScrollState()` không gắn với bước. Trên màn thấp hay chữ lớn, người dùng cuộn hết lời của một bước rồi bấm "Next step" thì bước mới mở ra ở giữa lời, tên bước bị khuất. Plan có test cuộn trong một bước nhưng không có test đổi bước sau khi cuộn. Rà soát plan và rà soát code thử trước phiên đều không thấy; rà soát độc lập của phiên tìm ra bằng cách đọc code.
- **Bằng chứng:** test `EditorLessonScreenTest.nextStep_textFromItsTop` đỏ trên `45f0401` (code của nhánh thử), qua trên `9d08b2d`.
- **Đề xuất:** `docs/CLAUDE.md`, mục Khi viết plan: thành phần đổi nội dung tại chỗ (thẻ nhiều bước, bảng nhiều trang) mà cuộn được thì mục 4 có một test đổi nội dung sau khi đã cuộn; code gắn trạng thái cuộn với nội dung bằng `key`.
- **Áp dụng:**
- **Kiểm chứng:**

### L-035. Trạng thái đóng hộp thoại đổi ngay sau `navigate` không tới được màn cũ

- **Trạng thái:** proposed. **Loại:** plan. **Phạm vi:** chung.
- **Nguồn:** RUN-20261227-01, T-052 (PR #170).
- **Chuyện gì:** `LessonsRoute` điều hướng rồi mới đặt `opening = null`. `navigate` đưa màn cũ về `CREATED` ngay, `collectAsStateWithLifecycle` ngừng đọc, nên hộp thoại (một cửa sổ riêng) còn phủ và nuốt chạm trên màn mới tới hết hiệu ứng chuyển màn. Hai vòng rà soát code thử trước phiên không thấy; test của màn dùng callback giả không điều hướng, test của vỏ app dùng màn giả, nên không test nào ghép hai phần.
- **Bằng chứng:** test `LessonsRouteTest.editorOpens_dialogGoneWhileFadingOut` đỏ trên `fb4bb7f` (code của nhánh thử), qua sau khi đổi sang `collectAsState()`.
- **Đề xuất:** `docs/CLAUDE.md`, mục Khi viết plan: màn có `Dialog` hay popup mà điều hướng đi khi nó còn hiện thì mục 4 có một test với `NavHost` thật, dừng đồng hồ giữa hiệu ứng chuyển màn, kiểm hộp thoại đã đóng; trạng thái của hộp thoại đọc bằng `collectAsState()`.
- **Áp dụng:**
- **Kiểm chứng:**

### L-036. Lệnh cuộn của test ảnh treo hết một phút khi đồng hồ test dừng

- **Trạng thái:** proposed. **Loại:** plan. **Phạm vi:** chung.
- **Nguồn:** RUN-20261231-01, T-051 (PR #190).
- **Chuyện gì:** test ảnh `listGridAd_small` dừng đồng hồ (`mainClock.autoAdvance = false`) rồi gọi `performScrollToNode`. Lệnh cuộn chờ mãi, test đỏ sau khi hết giờ (`UncompletedCoroutinesError`), cả trên khung rỗng lẫn với code thật. Trên khung rỗng, lần đỏ đó trông như đỏ đúng lý do. Lớp test ảnh mất 556 giây.
- **Bằng chứng:** báo cáo test của `:feature:lessons` ở `4d35ff8` và với code thật trước khi sửa test; sau khi đặt vị trí ban đầu cho `LazyGridState`, ba lớp test gồm cả lớp ảnh xong trong 26 giây.
- **Đề xuất:** `CLAUDE.md`, mục Viết một feature mới, ý 10: test ảnh có đồng hồ dừng thì cuộn bằng vị trí ban đầu của `LazyGridState`, `LazyListState` hay `ScrollState`, không bằng lệnh `performScroll...`. `docs/auto-run.md`, bước 3: test đỏ vì hết giờ chờ không tính là đỏ đúng lý do.
- **Áp dụng:**
- **Kiểm chứng:**

### L-037. Hai nút chung một hàng chỉ được kiểm ở cỡ chữ mặc định, chữ lớn bẻ giữa từ

- **Trạng thái:** proposed. **Loại:** plan. **Phạm vi:** chung.
- **Nguồn:** RUN-20261231-01, T-053 (PR #191).
- **Chuyện gì:** plan đặt hai nút cạnh nhau khi xoay ngang và có test "chữ không bị cắt", nhưng chỉ ở cỡ chữ 1. Ở cỡ chữ 2, "Next lesson" thành "Next / lesso / n". Test kiểm chữ bị cắt không bắt được, vì chữ vẫn hiện đủ, chỉ ngắt sai chỗ. Rà soát độc lập tìm ra bằng phép tính bề rộng.
- **Bằng chứng:** `LessonDoneScreenTest.low_labelsBreakBetweenWords` đỏ trên `7c4ab58`: "font 2.0, room 80.666664 dp: [Next , lesso, n]"; xanh trên `56613df`.
- **Đề xuất:** `docs/CLAUDE.md`, mục Khi viết plan: nút chung hàng hay ô hẹp có chữ thì mục 4 có test ở cỡ chữ 1, 1,3 và 2, kiểm mỗi dòng (trừ dòng cuối) kết thúc ở dấu cách (`getLineEnd`).
- **Áp dụng:**
- **Kiểm chứng:**

### L-038. Test của script đỏ ngẫu nhiên vì `| grep -q` dưới `pipefail`

- **Trạng thái:** proposed. **Loại:** môi trường. **Phạm vi:** chung.
- **Nguồn:** RUN-20270101-02, T-073 (PR #209).
- **Chuyện gì:** `scripts/tests/run.sh` đỏ một test, "main-guard-verified: pr-check.yml has the job and the step it reads", dù task không sửa `scripts/` hay `.github/`; lần chạy lại cả bộ thì qua. Hàm `mgv_gate_names` nối `pr_steps <tệp> | grep -qF ...` trong tệp có `set -o pipefail`. `grep -q` thoát ngay khi tìm thấy, `awk` ở bên trái còn ghi thì chết vì SIGPIPE, nên cả đường ống trả mã khác 0 dù đã tìm thấy.
- **Bằng chứng:** chạy riêng đường ống đó 1500 lần lúc máy đang build: `grep` lần nào cũng tìm thấy, `pr_steps` trả mã lỗi 186 lần.
- **Đề xuất:** `scripts/tests/run.sh`: đọc đầu ra vào biến rồi so (`steps="$(pr_steps "$2")"; grep -qF ... <<< "$steps"`), ở mọi chỗ nối một lệnh ghi nhiều dòng vào `grep -q`.
- **Áp dụng:**
- **Kiểm chứng:**

### L-039. Chạy hai phần của `check.sh` cùng lúc và làm trước task sau trong lúc chờ CI

- **Trạng thái:** proposed. **Loại:** quy trình. **Phạm vi:** chung.
- **Nguồn:** RUN-20270101-02, cả ba task.
- **Chuyện gì:** `check.sh` chạy test của script rồi mới chạy Gradle, hai phần không phụ thuộc nhau. Phiên chạy hai phần cùng lúc, mỗi phần trong một worktree của cùng commit, vẫn chỉ một bản Gradle với 2 worker. Trong lúc chờ CI của task trước, phiên chạy lượt đỏ, cổng chất lượng và rà soát của task sau trên cây file của PR đang chờ, rồi kiểm cây file không đổi sau khi merge mới đẩy nhánh.
- **Bằng chứng:** cổng của T-075 xong sau 7 phút (01:44 tới 01:51), so với 22 phút của `check.sh` đầu phiên (một phần nhờ bộ nhớ đệm build). T-073 và T-069 đẩy PR ngay khi `main-guard` của task trước xanh. Không lần nào hết bộ nhớ.
- **Đề xuất:** `docs/auto-run.md`, bước 5 và bước 8: cho phép cách này, với hai điều kiện là một bản Gradle mỗi lúc và so cây file (`git diff --stat`) trước khi đẩy; hoặc `check.sh` tự chạy test của script song song với Gradle. Phần làm trước bỏ đi khi PR trước phải sửa.
- **Áp dụng:**
- **Kiểm chứng:**
