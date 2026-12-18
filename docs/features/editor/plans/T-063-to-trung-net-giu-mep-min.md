---
ticket: T-063
title: Tô trúng nét giữ mép mịn của nét
status: done                   # draft | approved | stopped | done
version: 1                   # tăng khi plan được sửa lại sau phản hồi hoặc sau khi dừng
risk_score: 5                # tổng điểm theo risk-scoring.md, để trống nếu chạm điểm chặn
risk_level: medium           # low | medium | high
token_estimate: 6.6M         # trung vị cỡ S của scripts/token-usage.py estimate (7 task); chạy thử 4 file, 8 test mới, 3 câu viết lại
blocking_points: []          # các điểm chặn bị chạm, ví dụ [ads, sdk]
run_order:                   # AI điền khi lập danh sách chạy
reviewer: Nhật # người duyệt
cross_reviewer:              # bắt buộc khi risk_level là high
approved_at: 2026-12-18
lane:                        # để trống: phiên tự chạy; quick: đường làm nhanh có người theo dõi (ADR-0048)
---

# PLAN T-063: TÔ TRÚNG NÉT GIỮ MÉP MỊN CỦA NÉT

## 1. Tóm tắt

Sửa lỗi của công cụ tô (T-024): chạm trúng nét khi "Fill under lines" bật làm mọi điểm nửa trong suốt ở mép mịn của nét thành điểm đặc, nét dày thêm 1 px mỗi bên. Đã tái hiện trên code của nhánh chính (mục 4): vòng "Pencil" 4 px trong khung 200 × 400, chạm vào nét: 1 276 điểm mép mịn còn 0, 1 276 điểm đổi alpha, nét cắt ngang ở hàng 200 có 3 điểm đặc thành 5 (alpha `[128, 255, 255, 255, 128]` thành `[255, 255, 255, 255, 255]`). Cách sửa: `GapFill` đánh dấu điểm của nét được chạm bằng loại mới `FillArea.ON_LINE`, các điểm quanh nét (trong 2 px, khi bật "Fill under lines") bằng `FillArea.LINE_EDGE`, và giữ màu điểm chạm cùng dung sai trong vùng; `FillStep` tô `ON_LINE` bằng màu mới mà giữ alpha của từng điểm trong layer đang vẽ, và tô `LINE_EDGE` như vậy khi điểm đó trong layer đang vẽ cùng màu nét (so có sai số làm tròn của ảnh nhân alpha), còn lại lấn dưới như `UNDER`. Kiểm bằng 8 test mới và 3 câu khẳng định có sẵn viết lại, đã chạy thử trên nhánh `trial/T-063-to-trung-net` (mục 4.1): sau khi sửa 0 điểm đổi alpha ở dung sai 20% và 0%, với ba màu mực, cả khi màu tô nằm ở layer khác dưới nét; tô vào giấy và tô lại vùng đã tô giữ nguyên như T-024.

## 2. Hiểu yêu cầu

Ticket xử lý các kịch bản sau trong `features/editor/spec.md`:

| Kịch bản | Tiêu chí chấp nhận | Cách hiểu của AI |
| --- | --- | --- |
| KB-4, tiêu chí 3 | Khi bật "Fill under lines" thì màu lấn dưới nét, không còn viền trắng giữa nét và màu | Tô vào vùng giấy giữ nguyên như T-024 (màu lấn 2 px dưới nét, điểm mép mịn thành "nét trên màu", đặc). Chạm trúng nét (điểm chạm có alpha lớn hơn ngưỡng dung sai, câu hỏi 8 của plan T-024) không có "vùng" để lấn dưới: công tắc bật thì mép mịn cùng màu nét đổi sang màu mới cùng thân nét, giữ alpha của từng điểm; nét không dày thêm, ở mọi dung sai (0 tới 100%) và cả khi layer khác có màu dưới nét |
| KB-4, tiêu chí 4 (phần hoàn tác) | Khi tô ... có thể hoàn tác bằng một lần bấm hoàn tác | Chạm trúng nét rồi hoàn tác một lần trả mọi điểm ảnh của layer như trước (so `Bitmap.sameAs`); làm lại cho đúng kết quả của lần tô |

Thiết kế tham chiếu: Không có thiết kế riêng (lỗi của thuật toán tô, không đổi giao diện; docs/ops/design-workflow.md).

ADR liên quan: ADR-0029 (phần ngoài mục 3.2), ADR-0031 (viết lại câu khẳng định có sẵn, mục 3.5).

## 3. Giải pháp

### 3.1. Cách làm

Lỗi nằm ở hai chỗ, đều trong `drawing/` của `:feature:editor`:

1. `GapFill.area`: chạm trúng nét thì các điểm của nét nối với điểm chạm là `INSIDE`, và khi bật "Fill under lines" mọi điểm không mở cách nét không quá 2 px là `UNDER`, kể cả mép mịn của chính nét (cùng màu nét, alpha thấp).
2. `FillStep.filled`: `INSIDE` thành màu đặc; `UNDER` có alpha 1..254 thành "điểm cũ trên màu", alpha 255. Nên mép mịn của nét (alpha 128 ở vòng "Pencil" 4 px) thành điểm đặc.

Sửa (đã chạy thử, mục 4.1; phiên chép code từ nhánh thử, lệnh ở mục 4.1):

- `FillArea` (trong `GapFill.kt`):
  - hàm tạo thêm hai tham số có mặc định `val tapped: Int = 0, val limit: Int = 0`: màu điểm chạm và dung sai (mức của một kênh, 20% là 51) của một lần chạm trúng nét, 0 với lần tô vào giấy. Mọi chỗ gọi cũ giữ nguyên.
  - thêm `const val ON_LINE = 3` ("A pixel of the line tapped: it takes the color and keeps its own alpha.") và `const val LINE_EDGE = 4` ("A pixel around the line tapped, with "Fill under lines": where the layer filled holds the smoothed edge of the line (see-through, of the color [tapped] within [limit]) it takes the color at its own alpha, as [ON_LINE]; anything else gets the color under it, as [UNDER]."). KDoc của lớp ghi bốn loại và hai tham số mới. Các đoạn vẫn ba số mỗi đoạn.
- `GapFill.area`: `val onLine = tapped ushr 24 > limit` (đúng điều kiện cũ của nhánh tô loang không đóng khe). `runsOf(width, height, tapped, limit, kindOf)` nhận thêm màu và dung sai để trả vào `FillArea` (lần chạm trúng nét: `tapped`, `limit`; lần khác: 0, 0). Hàm chọn loại:
  - `inside[index]` → `ON_LINE` khi `onLine`, không thì `INSIDE` như cũ;
  - không gần (`!(spec.underLines && !open[index] && distance[index] <= reach)`) → 0 như cũ;
  - gần và `onLine` → `LINE_EDGE` (mọi điểm, kể cả giấy alpha 0 mà `FillStep` không đổi);
  - còn lại → `UNDER` như cũ.
  - `GapFill` không tự quyết điểm nào là mép của nét, vì vùng tìm trên ảnh gộp các layer đang hiện: khi layer khác có màu dưới mép nét, điểm mép trên ảnh gộp là đặc dù trong layer của nét nó nửa trong suốt (rà soát plan, nên sửa 2; đo ở mục 4). `FillStep` quyết theo điểm của layer đang vẽ.
  - `internal fun sameColor(a: Int, b: Int, limit: Int): Boolean`: ba kênh đỏ, xanh lá, xanh dương **không nhân alpha** cách nhau không quá `limit + rounding(alpha của a) + rounding(alpha của b)`, với `private fun rounding(alpha) = if (alpha == 0) 0 else (READ_BACK_OFF + alpha - 1) / alpha + 1` và `private const val READ_BACK_OFF = 638` (2,5 mức của kênh đã nhân alpha, nhân 255). Lý do sai số: ảnh giữ điểm đã nhân alpha và làm tròn lại mỗi lần có nét vẽ chồng; đọc lại, kênh lệch tới 2 mức đã nhân alpha (đo: `0x4A18181F` ở chỗ hai nét mực `0x1E1E24` gặp nhau, alpha 74, lệch 6 mỗi kênh). Không có sai số thì ở dung sai 0% mép mịn rơi về `UNDER` và thành đặc như lỗi cũ (rà soát plan, nên sửa 1; đo ở mục 4). Với sai số này, mực `0x1E1E24` vẫn khác màu tô `0x30A46C` ở dung sai 20% với mọi alpha từ 16 (lệch tới ±2 mức), nên tô lại vùng đã tô vẫn lấn dưới mép mực (`refill_underLines_stillGoesUnderTheLine`).
  - Lý do so màu: chạm vào vùng đã tô (màu đặc) cũng là "chạm trúng nét"; mép mịn của nét mực quanh vùng đó có màu mực, khác màu vùng, nên vẫn lấn dưới như T-024. Bản thử đầu không so màu làm hỏng ca đó: điểm mép `0x801E1E24` thành `0x803E64DD` (nét mực mỏng đi); test `refill_underLines_stillGoesUnderTheLine` chặn lại.
  - KDoc của `GapFill` (bước 1 và bước 5) ghi thêm `ON_LINE`, `LINE_EDGE`.
- `FillStep.kt`:
  - giữ `tapped`, `limit` của vùng (`private val`), và `redo` dựng lại `FillArea` từ đoạn đã nén với hai giá trị đó.
  - `filled(pixel, kind, argb, area)`: `ownEdge = kind == LINE_EDGE && alpha > 0 && GapFill.sameColor(pixel, area.tapped, area.limit)`; `ON_LINE` hay `ownEdge` → `if (alpha == 0) pixel else argb and RGB or (alpha shl 24)` (`private const val RGB = 0x00FFFFFF`); còn lại như `UNDER` cũ. `ownEdge` nhận cả điểm alpha 255 cùng màu nét: chỗ hai nét gặp nhau có điểm đặc lệch vài mức màu, ở dung sai 0% không nối vào nét được chạm (đo: 5 điểm còn màu mực nếu chỉ nhận alpha 1..254). Alpha luôn là alpha của điểm trong layer đang vẽ: nét nằm ở layer khác (layer đang vẽ trong suốt ở đó) không đổi, chạm vào nó `commitFill` trả `null` (câu hỏi 1).
  - `fillBox`: điểm "đã đổi" so theo giá trị đã nhân alpha: `premultiplied(next) != premultiplied(pixel)`, với `private fun premultiplied(argb)` làm tròn như Skia (`p = c × a + 128; (p + (p shr 8)) shr 8`). Lý do: đọc lại một điểm alpha thấp cho màu lệch vài đơn vị so với màu đã ghi; so thẳng thì chạm lại cùng màu vào nét đã đổi màu vẫn đẩy một bước hoàn tác rỗng. Với điểm alpha 255 hai cách so như nhau.
  - KDoc của `commitFill` ghi thêm: "A line tapped takes the color at the alpha of each of its pixels in the cell, smoothed edge included (the see-through pixels around it of the color tapped, in the cell): it is not made thicker, and a line of another layer is not recolored." (ngắt dòng dưới 120 ký tự).
- Không đổi `EditorViewModel.kt` (vẫn gọi `commitFill` như cũ), `FrameContent.kt`, `CellPatch.kt`, `UndoHistory.kt`.

Đổi hành vi kèm theo (câu hỏi 1 tới 4): nét hay vùng màu của layer khác không còn bị phủ màu đặc khi chạm vào; nét vẽ nửa trong suốt đổi màu mà vẫn nửa trong suốt; tắt "Fill under lines" thì mép mịn nhạt (khác màu nét quá dung sai) giữ màu cũ.

### 3.2. Danh sách file

| Thao tác | Đường dẫn | Nội dung thay đổi |
| --- | --- | --- |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/drawing/GapFill.kt` | `FillArea`: `tapped`, `limit`, `ON_LINE`, `LINE_EDGE`; `onLine`, chọn loại trong `area`, `runsOf` nhận màu và dung sai; `sameColor`, `rounding`, `READ_BACK_OFF`; KDoc (mục 3.1) |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/drawing/FillStep.kt` | `tapped`, `limit` trong bước và `redo`; `filled` cho `ON_LINE`, `LINE_EDGE`, `RGB`; `fillBox` so theo `premultiplied`; KDoc `commitFill` (mục 3.1) |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/drawing/FillStepTest.kt` | 6 test mới; `ring` nhận màu mực; hàm phụ trợ `smoothed`, `alphaChanged`, `solidAcross`, `notRecolored`; hằng `RED`; import `kotlin.math.abs` (mục 4) |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/drawing/GapFillTest.kt` | 2 test mới, hàm `smoothedRing`, `readBack`, hằng `EDGE`, `OTHER_EDGE`; 3 câu khẳng định viết lại (mục 3.5) |

Không có ảnh chuẩn nào đổi: không screenshot test nào vẽ một lần tô trúng nét (`grep -rn "commitFill\|onFill" feature/editor/src/test`: `FillStepTest`, `EditorFillTest`, `EditorCanvasGestureTest`; hai lớp sau chạm vào giấy hay vùng đã tô). Không thêm, không sửa kịch bản emulator (mục 4).

### 3.3. Cờ tính năng, quảng cáo, dữ liệu, quyền, thư viện

- Cờ tính năng: Không có
- Quảng cáo: Không chạm
- Sự kiện phân tích: Không chạm
- File R2: Không chạm
- **Quyền truy cập:** Không thêm
- **Thư viện và SDK:** Không thêm (chỉ `android.graphics.Bitmap` và Kotlin chuẩn, đã dùng trong `FillStep.kt`)

### 3.4. Phương án dự phòng

Không có. Toàn bộ cách sửa và test đã chạy trên nhánh thử, qua `scripts/check.sh` (mục 4.1).

### 3.5. Hành vi đã có bị đổi

`python3 scripts/existing-tests.py docs/features/editor/plans/T-063-to-trung-net-giu-mep-min.md` (kết quả cuối mục). Các hành vi đổi:

| Hành vi cũ | Hành vi mới (câu của mục 3.1) | Test có sẵn khẳng định hành vi cũ | Giữ, hay câu khẳng định mới |
| --- | --- | --- | --- |
| Chạm trúng nét: điểm của nét nối với điểm chạm là `FillArea.INSIDE` | Là `FillArea.ON_LINE` (tô màu, giữ alpha) | `GapFillTest.tapOnLine_takesTheConnectedLineOnly`: `assertEquals("every pixel of the ring", outer * outer - INNER * INNER, area.count(FillArea.INSIDE))` | Câu mới: `assertEquals("every pixel of the ring", outer * outer - INNER * INNER, area.count(FillArea.ON_LINE))`. Ý định giữ: vùng là đúng mọi điểm của nét nối với điểm chạm (câu "nothing but the line" giữ nguyên) |
| Chạm vào vùng đặc (cả khung xám đặc) là chạm trúng thứ đã vẽ: điểm của vùng là `INSIDE` | Là `ON_LINE` (alpha 255 giữ 255: kết quả trên ảnh như cũ) | `GapFillTest.tolerance_takesNearColorsOnly`: `assertEquals(SIZE * SIZE, wide.count(FillArea.INSIDE))` và `assertEquals(SIZE * SIZE / 2, narrow.count(FillArea.INSIDE))` | Hai câu mới: `assertEquals(SIZE * SIZE, wide.count(FillArea.ON_LINE))`, `assertEquals(SIZE * SIZE / 2, narrow.count(FillArea.ON_LINE))`; chú thích thêm "Both solid: a tap on something drawn, its pixels recolored (T-063)." Ý định giữ: 20% gộp hai nửa, 10% tách |
| Chạm trúng nét, bật "Fill under lines": điểm quanh nét là `UNDER` | Là `LINE_EDGE`; `FillStep` đổi màu giữ alpha nếu điểm trong layer đang vẽ cùng màu nét, không thì lấn dưới như `UNDER` | Không có test `GapFill` nào chạm trúng nét với "Fill under lines" bật (`GapFillTest.medium` tắt công tắc) | Test mới `GapFillTest.tapOnLine_underLines_edgeAroundTheLine` |
| Chạm trúng nét: điểm của nét thành màu đặc, mép mịn thành "nét trên màu" đặc | Màu mới, alpha của từng điểm giữ nguyên | `FillStepTest.tapOnLine_recolorsTheLine_notTheInside` (điểm giữa nét và nét xa điểm chạm là `GREEN` đặc, bên trong trống) | Giữ: điểm giữa nét có alpha 255 nên vẫn đúng `GREEN`; đã chạy qua trên nhánh thử |
| Chạm trúng nét hay vùng màu của layer khác: layer đang vẽ được phủ màu đặc trên đó | Không đổi gì, `commitFill` trả `null` (câu hỏi 1) | Không có (`underLines_neverCoverALineOfAnotherLayer` chạm vào giấy) | Test mới `FillStepTest.tapOnLineOfAnotherLayer_changesNothing` |
| `fillBox` coi điểm là đổi khi giá trị ARGB khác | Khi giá trị đã nhân alpha khác (điểm alpha 255: như cũ) | `FillStepTest.sameColorAgain_null` (tô lại cùng màu vào vùng giấy: `null`) | Giữ: điểm của vùng đều alpha 255; đã chạy qua trên nhánh thử. Ca nét nửa trong suốt: test mới `tapOnLine_sameColorAgain_null` |
| `FillArea(width, runs, left, top, right, bottom)` | Thêm `tapped`, `limit` có mặc định 0 | Mọi test dựng vùng qua `GapFill.area` | Giữ |
| Tô vào giấy, "Fill under lines" bật và tắt; tô lại vùng đã tô | Không đổi | `FillStepTest.underLines_noWhiteEdge`, `underLines_neverCoverALineOfAnotherLayer`, `GapFillTest.underLines_addsTwoPixelsOfLineOnly` và các test đóng khe; `EditorFillTest.fill_*` | Giữ; test mới `refill_underLines_stillGoesUnderTheLine` chặn bản sửa làm hỏng ca tô lại |

Ba câu viết lại là ba câu của mục này, đúng plan (không cần ngoại lệ của ADR-0031); phiên đưa chúng vào commit test của bước 3, vì chúng đỏ trên khung rỗng (mục 4).

Kết quả `scripts/existing-tests.py` (lần chạy cuối, 2 file Kotlin sửa của mục 3.2): 348 test dùng tên hay tag của hai file; 51 ở nhóm "Cần xem trước", 256 ở nhóm "Nên xem". Phần lớn khớp vì chữ chung (`area`, `undo`, `count`, `limit`) ở module khác, không dùng công cụ tô. Các test của tô đã đọc: `GapFillTest.runs_boundTheArea` (nhóm "Cần xem trước") và mọi test đóng khe, lấn dưới nét của `GapFillTest`, `FillStepTest` chạm vào giấy, không chạm trúng nét: giữ; `EditorFillTest.fill_*` chạm vào giấy hay chạm lại vùng đặc đã tô (alpha 255, `ON_LINE` cho cùng kết quả): giữ. Chỉ ba câu ở bảng trên đổi; cả bộ đã qua trên nhánh thử (mục 4.1).

## 4. Kiểm thử

Bộ ảnh thử của `FillStepTest` có sẵn từ T-024: khung 200 × 400 nền trắng, hai layer (`bottom`, `top`), vòng vẽ bằng `BrushSpec(PENCIL, 4f, <màu mực>, 100)` qua tâm nét (40.5, 100.5)–(160.5, 300.5), `ring(0)` không khe (plan thêm tham số `ink`, mặc định `INK = 0xFF1E1E24`); chạm trúng nét là `(LEFT.toInt(), CENTER_Y)` = (40, 200); `medium` là "Medium · 4 px", 20%, "Fill under lines" bật. Bộ ảnh thử của `GapFillTest`: vòng vuông nét cứng 4 px trong khung 200 × 200, chạm trúng nét ở (`RING + 1`, `CENTER`) = (41, 94).

**Số đo trên code của nhánh chính (test tạm, trước khi sửa, 2026-12-12, commit `06cb2ae`):**

- `FillStepTest`, chạm (40, 200), "Fill under lines" bật: điểm nửa trong suốt (alpha 1..254) cả ảnh 1 276 → 0; điểm đổi alpha 1 276; alpha hàng 200 từ x = 34 tới 48 `[0, 0, 0, 0, 128, 255, 255, 255, 128, 0, …]` → `[0, 0, 0, 0, 255, 255, 255, 255, 255, 0, …]`: nét trái có 3 điểm đặc thành 5 (mép ngoài x = 38 và mép trong x = 42 thành đặc, dày thêm 1 px mỗi bên); số điểm có alpha khác 0 trên hàng 5 → 5.
- `GapFill.area` trên vòng nét cứng có thêm một điểm mực alpha 128 (`0x801E1E24`) cạnh nét ở cả hai phía (bốn hướng): nét 1 664 điểm, mép 828; chạm (41, 94), bật "Fill under lines": `INSIDE` 1 664, `UNDER` 1 652 (828 điểm mép và 824 điểm giấy alpha 0).
- Chạm (40, 200) khi vòng nằm ở layer dưới, layer trên đang vẽ: có bước tô, layer trên được tạo ảnh và phủ màu lên nét.

**Số đo trên bản sửa đầu của plan (nhánh thử, commit `429fb90`, ca do rà soát plan nêu):** dung sai 0%, mực `0x1E1E24`: 28 điểm đổi alpha (mép mịn lệch màu do làm tròn rơi về `UNDER`, thành đặc). Layer dưới tô kín `GREEN`, vòng ở layer trên, chạm (40, 200) bằng `BLUE`: 1 264 điểm của layer trên đổi alpha (trên ảnh gộp mép là đặc nên là `UNDER`, trong layer của nét nó alpha 128 và bị trộn thành đặc). Với sai số `255 / (2 alpha) + 1` của rà soát: 8 điểm đổi alpha ở 0% (góc vòng, `0x4A18181F`).

**Số đo sau khi sửa (nhánh thử, mục 4.1):** ở mọi ca của bảng dưới, điểm đổi alpha 0; vòng mực `0x1E1E24` dung sai 20%: điểm nửa trong suốt 1 276 → 1 276, hàng 200 giữ `[…, 128, 255, 255, 255, 128, …]` (3 điểm đặc), 0 điểm chưa đổi màu khi bật; tắt: mép nhạt giữ màu mực. Hai layer: 0 điểm đổi alpha, (40, 200) là `BLUE`, layer dưới không đổi. Vòng ở layer khác: `null`, layer trên không có ảnh. Tô lại vùng đã tô (xanh lá, tắt "Fill under lines") bằng xanh dương, bật: điểm mép trong x = 42 `0x801E1E24` → `0xFF2E4080` (đặc, mực trên màu, như T-024).

Mọi test dưới đây đã viết và chạy (mục 4.1); tên, thân và câu khẳng định lấy từ nhánh thử (`git show origin/trial/T-063-to-trung-net:<tệp>`), phiên chép nguyên.

| Tiêu chí chấp nhận | Loại test | Tên test hoặc cách kiểm tra |
| --- | --- | --- |
| Chạm trúng nét giữ mép mịn, nét không dày thêm, ở mọi dung sai và màu mực; hoàn tác trả đúng từng điểm (KB-4, tiêu chí 3 và 4) | Unit test (Robolectric `NATIVE`) | `FillStepTest.tapOnLine_keepsTheSmoothedEdge_undoneToEveryPixel`: với mực `INK`, `RED = 0xFFE5484D`, `BLUE = 0xFF3E63DD`, dung sai 20% và 0%, "Fill under lines" bật và tắt: `ring(0, ink = mực)`, chạm (40, 200) bằng `GREEN`: số điểm đổi alpha so với trước là 0; số điểm nửa trong suốt bằng trước; số điểm đặc của hàng 200 từ x = 0 tới 100 bằng trước; (40, 200) là `GREEN`; ở 20%: (100, 100) là `GREEN`, bật: 0 điểm `notRecolored` (một kênh khác `GREEN` quá sai số làm tròn `255 / (2 alpha) + 1`), tắt (đối chứng): số đó lớn hơn 0; `undo` rồi `Bitmap.sameAs(trước)`, `redo` rồi `sameAs(sau)`. Ở 0% chỉ các điểm đúng màu điểm chạm nối nhau, chỗ hai nét gặp nhau có điểm lệch một mức cắt vòng (như trước T-063), nên phần xa điểm chạm chỉ kiểm ở 20% |
| Mép mịn khi layer khác có màu dưới nét | Unit test (Robolectric `NATIVE`) | `FillStepTest.tapOnLine_colorUnderItOnAnotherLayer_keepsTheSmoothedEdge`: ô `bottom` là ảnh kín `GREEN`, `ring(0)` ở `top`, chạm (40, 200) bằng `BLUE` vào `top`: số điểm của `top` đổi alpha 0, số điểm đặc hàng 200 bằng trước, (40, 200) là `BLUE`, ảnh `bottom` không đổi (`sameAs`), `undo` trả đúng `top` |
| `GapFill` đánh dấu nét và các điểm quanh nét, giữ màu và dung sai | Unit test (thuần) | `GapFillTest.tapOnLine_underLines_edgeAroundTheLine`: với `smoothedRing(EDGE = 0x801E1E24)` và `smoothedRing(OTHER_EDGE = 0x80E5484D)` (vòng nét cứng, điểm giấy cạnh nét theo bốn hướng thành màu mép), chạm (41, 94) bật: `count(ON_LINE)` = số điểm mực (1 664); mọi điểm mép là `LINE_EDGE`; `count(INSIDE)` 0, `count(UNDER)` 0; `area.tapped` = `INK`, `area.limit` = 51. Đối chứng tắt: `count(ON_LINE)` = số điểm mực, `count(LINE_EDGE)` 0. Đối chứng chạm vào giấy: `count(LINE_EDGE)` 0, `count(UNDER)` > 0 |
| So màu có sai số làm tròn | Unit test (thuần) | `GapFillTest.sameColor_readBackAtEveryAlpha_isTheSameColor`: với 6 màu (`INK`, `0xFFE5484D`, `0xFF3E63DD`, `0xFF30A46C`, trắng, `0xFF808080`), alpha 1..254 và lệch −2..2 mức đã nhân alpha (`readBack`: nhân alpha làm tròn như Skia, cộng lệch, chia lại làm tròn): `sameColor(đọc lại, màu, 0)`; điểm đo thật `0x4A18181F` cùng màu `INK` ở 0%; đối chứng: mực đọc lại (lệch −2..2) không cùng màu `0xFF30A46C` ở 51 với alpha 16..254 |
| Tô lại vùng đã tô vẫn lấn dưới nét (giữ T-024, KB-4 tiêu chí 3) | Unit test (Robolectric `NATIVE`), chặn hồi quy | `FillStepTest.refill_underLines_stillGoesUnderTheLine`: tô bên trong `GREEN` tắt "Fill under lines", điểm mép trong đầu tiên trên hàng 200 (đo: x = 42, alpha 128), tô lại bên trong `BLUE` bật: (100, 200) là `BLUE`; điểm mép có alpha 255 và kênh xanh dương nhỏ hơn của `BLUE`; trước đó alpha 128. Qua trên code của nhánh chính; đỏ với bản sửa không so màu (`0x803E64DD`) |
| Nét nửa trong suốt giữ độ trong suốt | Unit test (Robolectric `NATIVE`) | `FillStepTest.tapOnSeeThroughLine_staysSeeThrough`: một nét `pencil.copy(opacityPercent = 50)` từ (40.5, 100.5) tới (160.5, 100.5), chạm (100, 100): alpha sau bằng alpha trước (127), trong 1..254, kênh xanh lá lớn hơn của mực + 60 |
| Chạm lại cùng màu vào nét đã đổi màu không thêm bước | Unit test (Robolectric `NATIVE`) | `FillStepTest.tapOnLine_sameColorAgain_null`: chạm (40, 200) `GREEN` rồi chạm lại `GREEN`: `null`; đối chứng `BLUE`: có bước |
| Nét của layer khác không bị phủ (câu hỏi 1) | Unit test (Robolectric `NATIVE`) | `FillStepTest.tapOnLineOfAnotherLayer_changesNothing`: `ring(0, layer = bottom)`, `commitFill(top, 40, 200, …)` là `null`, ô `top` không có ảnh; đối chứng `commitFill(bottom, 40, 200, …)` có bước |
| Câu khẳng định có sẵn viết lại (mục 3.5) | Unit test (thuần) | `GapFillTest.tapOnLine_takesTheConnectedLineOnly`, `GapFillTest.tolerance_takesNearColorsOnly` |
| Mép mịn sau khi tô trúng nét trên máy | Kiểm tra thủ công (máy thật: khác — mép mịn 1 px chỉ thấy khi phóng to canvas bằng hai ngón và nhìn bằng mắt; kịch bản emulator chỉ kiểm thẻ, chữ và trạng thái nút, không đọc điểm ảnh) | Trên bản staging: vẽ một nét "Pencil", chọn màu khác, công cụ tô (mặc định bật "Fill under lines"), chạm vào giữa nét; phóng to: nét đổi màu, mép vẫn mịn, không dày hơn nét bên cạnh chưa tô; hoàn tác một lần trả nét cũ. Làm lại với "Tolerance" 0% |

**Khung rỗng của bước 3:** commit test gồm 8 test mới, các hàm và hằng phụ trợ của mục 3.2, ba câu viết lại của mục 3.5, và trong `GapFill.kt` chỉ phần để test biên dịch được: hai hằng `ON_LINE = 3`, `LINE_EDGE = 4` (không KDoc), hai tham số `tapped: Int = 0`, `limit: Int = 0` của `FillArea` (không dùng), và `internal fun sameColor(a: Int, b: Int, limit: Int): Boolean = false`. Kết quả trên khung này ở mục 4.1.

**Ngoại lệ viết test trước:** `FillStepTest.refill_underLines_stillGoesUnderTheLine` là test chặn hồi quy cho hành vi có sẵn (tô lại vùng đã tô vẫn lấn dưới nét), nên qua trên khung rỗng; đối chứng của nó là bản sửa không so màu, đã đo đỏ trên nhánh thử (điểm mép thành `0x803E64DD`, "the edge made solid, the color under it expected:<255> but was:<128>"). Phiên không cần dựng lại bản sai đó.

### 4.1. Chạy thử

- **Đã chạy thử:** toàn bộ cách sửa và test của mục 3.1, 4 trên nhánh `trial/T-063-to-trung-net` từ `origin/main` (`06cb2ae`). Bản đầu (`429fb90`, 2026-12-12) qua `check.sh`; rà soát plan tìm ra hai ca còn lỗi (dung sai 0%, màu ở layer khác dưới nét). Bản sửa theo rà soát: commit test `517543b` (test mới, khung rỗng dựng trên `429fb90`), commit code `eb85706`. Không phải kỹ thuật mới (E dưới 2); chạy thử vì đây là plan sửa lỗi đo được và để phiên chép code.
- **Lệnh:** `./gradlew :feature:editor:testDebugUnitTest --tests '*FillStepTest' --tests '*GapFillTest' --tests '*EditorFillTest'` (khung rỗng và sau khi sửa), rồi `scripts/check.sh`.
- **Kết quả:**
  - Khung rỗng của phiên (mục 4: code của `06cb2ae` cộng hai hằng, hai tham số, `sameColor = false`), 2026-12-14: 52 test của `FillStepTest`, `GapFillTest`, `EditorFillTest`, 9 đỏ đúng lý do: `tapOnLine_keepsTheSmoothedEdge_undoneToEveryPixel` "ink ff1e1e24, tolerance 20, under lines true: pixels whose alpha changed expected:<0> but was:<1276>"; `tapOnLine_colorUnderItOnAnotherLayer_keepsTheSmoothedEdge` "pixels whose alpha changed expected:<0> but was:<1276>"; `tapOnSeeThroughLine_staysSeeThrough` "alpha kept expected:<127> but was:<255>"; `tapOnLine_sameColorAgain_null` "nothing changes expected null, but was:<…FillStep…>"; `tapOnLineOfAnotherLayer_changesNothing` "expected null, but was:<…FillStep…>"; `sameColor_readBackAtEveryAlpha_isTheSameColor` "1000000"; `tapOnLine_underLines_edgeAroundTheLine` "801e1e24: the line expected:<1664> but was:<0>"; `tapOnLine_takesTheConnectedLineOnly` "every pixel of the ring expected:<1664> but was:<0>"; `tolerance_takesNearColorsOnly` "expected:<40000> but was:<0>". `refill_underLines_stillGoesUnderTheLine` qua (ngoại lệ ở mục 4).
  - Test mới của rà soát trên bản đầu (`517543b`: `429fb90` cộng `LINE_EDGE`, `tapped`, `limit`, `sameColor` `internal`): 52 test, 4 đỏ đúng lý do: dung sai 0% "ink ff1e1e24, tolerance 0, under lines true: pixels whose alpha changed expected:<0> but was:<28>"; hai layer "expected:<0> but was:<1264>"; `sameColor` "1000000" (mực đọc lại ở alpha 1 khác màu ở 0%); `GapFill` "801e1e24: the line expected:<1664> but was:<2492>" (bản đầu tính mép là `ON_LINE`).
  - Trên đường tới bản cuối: sai số `255 / (2 alpha) + 1` còn 8 điểm đổi alpha ở 0% (`0x4A18181F`, góc vòng); `ownEdge` chỉ nhận alpha 1..254 còn 5 điểm chưa đổi màu (góc vòng, điểm đặc lệch màu); ở 0% vòng `RED` bị cắt ở góc (điểm lệch một mức), nên phần xa điểm chạm chỉ kiểm ở 20%.
  - Sau khi sửa (`eb85706`): 52 qua. `scripts/check.sh`: "Test JVM: 3906 test, 0 lỗi. Ảnh screenshot: 201", `./feature/editor: 464 test, 0 lỗi`, "Cổng chất lượng: QUA"; không ảnh chuẩn nào đổi. Một lần chạy trước đó đỏ ở hai test script có hẹn giờ (`merge-if-green --update, only files main-guard ignores: a red check after the update is refused`, `device-scenario: the file deadline leaves room for the reset`), khi máy vừa ngủ nhiều giờ và bốn agent cùng chạy; chạy lại qua, phần đổi của plan không chạm script.
- **Cách phiên lấy code:** `git fetch origin trial/T-063-to-trung-net` rồi `git show FETCH_HEAD:<tệp>` cho bốn tệp của mục 3.2; commit test (với khung rỗng của mục 4, dựng trên code của nhánh chính) trước, commit code sau. Không có ảnh chuẩn hay tệp nhị phân nào trên nhánh thử.

## 5. Chấm rủi ro

**Điểm chặn bị chạm:** Không có. Không quảng cáo, sự kiện, dữ liệu gửi đi, khóa DataStore, quyền, thư viện hay module core.

| Tiêu chí | Điểm (0 đến 3) | Lý do |
| --- | --- | --- |
| A. Phạm vi thay đổi | 1 | Hai tệp code, hai tệp test, một module feature; thêm hai hằng và hai tham số có mặc định vào `FillArea` công khai, một hàm `internal`; không đổi chữ ký hàm nào khác |
| B. Độ rõ của yêu cầu | 1 | Ticket nói rõ kết quả mong đợi và cách đo; AI tự quyết bốn chi tiết nhỏ có ghi ở câu hỏi 1 tới 4 (layer khác, nét nửa trong suốt, công tắc tắt, giới hạn đã biết) |
| C. Khả năng kiểm chứng tự động | 0 | Mọi tiêu chí có test JVM trên ảnh vẽ bằng cọ thật, đo từng điểm ảnh, ở hai dung sai, ba màu mực và hai layer; dòng kiểm tay chỉ xem lại trên máy |
| D. Ảnh hưởng chéo | 2 | Sửa `FillStep.kt`, `GapFill.kt` và test của chúng; T-027 (layer 1 đến 5) có thể đổi cách tô theo layer đang chọn và sửa `FillStep.kt`, `FillStepTest.kt`; không đổi hành vi mà feature khác dựa vào |
| E. Độ mới của kỹ thuật | 1 | Biến thể nhỏ của thuật toán tô có sẵn; phần mới là so màu có sai số làm tròn của ảnh nhân alpha |
| **Tổng** | 5 | **Mức: Trung bình** |

## 6. Ảnh hưởng chéo

- File hoặc thành phần dùng chung bị chạm: không. `FillStep.kt`, `GapFill.kt` chỉ do công cụ tô dùng (`EditorViewModel.commitFill`, `FrameContent.findFillArea`).
- Task khác cùng đợt (T-063, T-026, T-027, T-062, chạy nối tiếp, cùng sửa `:feature:editor`): T-027 (layer 1 đến 5) có thể đụng `FillStep.kt` (`commitFill` theo layer đang chọn, `visiblePixels` theo layer ẩn hiện) và `FillStepTest.kt`; câu hỏi 1 của plan này (chạm nét hay màu của layer khác) liên quan trực tiếp tới việc chọn layer. T-026 (menu "thêm", thước, đối xứng) và T-062 (chọn vùng) dự kiến không đụng `drawing/GapFill.kt`, `drawing/FillStep.kt`; có thể cùng sửa `FrameContent.kt`, `EditorStep.kt` mà plan này không sửa.
- Đề xuất thứ tự chạy: đầu đợt (đã thống nhất: T-063, T-026, T-027, T-062), vì nhỏ và chỉ hai tệp code; T-027 viết trên `FillStep.kt` đã có `ON_LINE`, `LINE_EDGE`.

## 7. Điều kiện dừng riêng

- Một test có sẵn của `FillStepTest`, `GapFillTest` hay `EditorFillTest` ngoài ba câu của mục 3.5 đỏ sau khi sửa (hành vi tô vào giấy, đóng khe, lấn dưới nét khi tô vào giấy phải giữ nguyên): dừng.
- Cần sửa `EditorViewModel.kt`, `CellPatch.kt` hay `UndoHistory.kt` để hoàn tác đúng: dừng (plan giữ chúng nguyên).

## 8. Câu hỏi cho người duyệt

1. **Chạm vào nét hay vùng màu của layer khác.** Màu chỉ ghi vào layer đang vẽ và alpha lấy từ layer đó. Hai ca:
   - Chạm trúng nét của layer khác. Hôm nay: màu đặc được phủ lên nét ở layer đang vẽ (nét trông như đổi màu, mép thành đặc). Sau khi sửa: không có gì đổi, không có bước hoàn tác, không có phản hồi nào trên màn hình.
   - Chạm vào vùng màu đã tô ở layer khác (ví dụ tô màu ở layer riêng dưới nét, rồi chọn layer trên để tô lại). Hôm nay: vùng đặc đó là "chạm trúng thứ đã vẽ", nên màu đặc được phủ lên cả vùng ở layer đang vẽ (trông như tô lại). Sau khi sửa: cũng không có gì xảy ra, không phản hồi.
   - Đề xuất của AI: giữ như sau khi sửa, cùng nguyên tắc câu hỏi 4 của plan T-024 ("không phủ nét của layer khác"); người dùng chọn layer của nét hay vùng (T-027) để đổi màu. Nên có phản hồi khi chạm không đổi gì (ví dụ dòng nhắc chọn layer có nét đó): đề xuất để T-027 quyết, vì chọn layer có ở đó. Phương án khác: giữ cách phủ đặc như hôm nay cho riêng hai ca này (mép nét vẫn dày ở ca thứ nhất).
2. **Nét nửa trong suốt (độ mờ của cọ dưới 100%).** Hôm nay chạm vào thì nét thành đặc. Sau khi sửa, nét đổi màu mà giữ độ trong suốt (đo: alpha 127 giữ 127). Đề xuất của AI: giữ độ trong suốt, đúng câu "giữ độ trong suốt của từng điểm" của ticket và câu hỏi 3 của plan T-024 (tô không theo "Opacity"). Phương án khác: chạm vào nét nửa trong suốt làm nó đặc như hôm nay.
3. **Tắt "Fill under lines" khi chạm trúng nét.** Mép mịn nhạt (alpha dưới 204 với dung sai 20%) giữ màu cũ: nét đỏ có viền mảnh màu mực ở mép. Đề xuất của AI: theo công tắc (tắt thì không đụng tới mép của nét); công tắc mặc định bật nên người dùng thường không gặp. Phương án khác: chạm trúng nét luôn đổi cả mép, không theo công tắc.
4. **Giới hạn đã biết, không phải hồi quy** (đề xuất của AI: chấp nhận, ghi lại):
   - Mép mịn của một nét khác màu gần màu nét được chạm (trong dung sai cộng sai số làm tròn) chạm vào nét được chạm cũng đổi màu theo (giữ alpha), vì không tách được mép của hai nét gần màu.
   - Chạm đúng một điểm mép alpha thấp (cọ mềm, mép rộng): điểm đó là điểm chạm, chỉ các điểm mép gần mức alpha đó nối với nó đổi màu, thân nét giữ màu cũ (thân khác điểm chạm quá dung sai).
   - Mép mềm rộng hơn 2 px (`UNDER_LINES_PX`, cọ mềm): phần mép xa thân nét hơn 2 px giữ màu cũ.
   - Ở dung sai 0%, chỉ các điểm đúng màu điểm chạm nối nhau: chỗ hai nét gặp nhau có điểm lệch một mức làm tròn cắt nét, phần nét bên kia giữ màu cũ (có từ T-024).
   - Ở dung sai 20%, điểm mép mực alpha dưới 16 cạnh vùng đã tô có thể bị coi là cùng màu vùng khi tô lại (sai số làm tròn ở alpha thấp lớn), nên đổi màu thay vì lấn dưới; các điểm đó gần như không thấy.
5. **Viền màu cũ khi tô lại vùng đã tô** (câu hỏi 9 của plan T-024) không thuộc ticket này và không đổi: test `refill_underLines_stillGoesUnderTheLine` giữ đúng hành vi đó.

### Rà soát độc lập của plan này (2026-12-12) được xử lý thế nào

- Nên sửa 1 (sai số làm tròn, dung sai 0%): thêm sai số theo alpha vào `sameColor`. Số sai số chọn theo điểm đo thật (lệch 2 mức ở chỗ hai nét gặp nhau), rộng hơn đề xuất `255 / (2 alpha) + 1` của rà soát, vì đề xuất đó còn 8 điểm đổi alpha ở 0% (đo trên nhánh thử: `0x4A18181F`). Thêm test ở 0% với ba màu mực, và test thuần `sameColor`.
- Nên sửa 2 (nhiều layer): sửa ngay, theo hướng rà soát gợi ý: `GapFill` trả `LINE_EDGE` cho mọi điểm quanh nét được chạm, `FillStep` quyết theo điểm trong layer đang vẽ; giữ màu và dung sai trong `FillArea`. Thêm test hai layer.
- Nên sửa 3: câu hỏi 1 ghi rõ ca chạm vào vùng màu ở layer khác.
- Ghi chú (chạm điểm mép alpha thấp, mép mềm rộng hơn 2 px): câu hỏi 4. KDoc `commitFill` đã ngắt dòng.

## 9. Quyết định duyệt

<!-- Người duyệt điền, hoặc AI ghi theo lời đồng ý trong phiên của người duyệt, nguyên văn (ADR-0048, phần C). Plan `lane: quick`: ghi "Duyệt trong phiên làm nhanh" kèm lời đồng ý. -->

- **Quyết định:** Duyệt
- **Người duyệt:** Nhật, **duyệt chéo:** không cần (rủi ro trung bình)
- **Ghi chú:** Duyệt cả đợt 20261212-01 ngày 2026-12-18, trong phiên, AI ghi theo lời đồng ý nguyên văn: "Duyệt đợt 20261212-01: plan T-063, T-026, T-027, T-062 và danh sách RUN-20261212-01, bắt đầu phiên khi merge; đồng ý mọi đề xuất ở mục 8 của các plan, T-027 hiện "4 / 5", đổi ticket T-026 sang cỡ M, rủi ro medium; đóng PR #103 và #104. Tôi vừa duyệt vừa duyệt chéo T-027 và T-062 vì nhóm chỉ có một dev." Mọi câu hỏi ở mục 8 theo đề xuất.

## 10. Nhật ký thực hiện

### RUN-20261212-01, phiên bản plan 1

- **Kết quả:** đã merge (PR #107, commit merge 488ca93, 2026-12-18 11:52 UTC)
- **Nhánh, PR:** `claude/T-063-to-trung-net`, #107 (commit test `efe8e27`, commit code `12ba119`)
- **Đã làm:** bước 3 đến 5 do phiên con làm trong worktree `../task-T-063`. `GapFill` thêm `FillArea.ON_LINE`, `FillArea.LINE_EDGE`, giữ màu điểm chạm và dung sai trong vùng; `FillStep` giữ alpha từng điểm của layer đang vẽ khi tô `ON_LINE` và `LINE_EDGE` cùng màu nét. Code giống hệt nhánh thử `trial/T-063-to-trung-net` (diff rỗng ở cả bốn file).
- **Test viết trước:** 8 test mới và 3 câu khẳng định viết lại của mục 3.5; trên khung rỗng 9 test đỏ đúng lý do (thông điệp khớp mục 4.1), `refill_underLines_stillGoesUnderTheLine` qua ngay như mục 4 nêu (test chặn hồi quy). Test viết chặt thêm đối chứng: 0. Test JVM mọi module trên khung rỗng: 3906 test, 9 đỏ, đều là 9 test trên; không test nào ngoài mục 3.2 đỏ.
- **Rà soát độc lập:** 0 chặn, 0 nên sửa, 1 ghi chú (nhánh `redo` sau `pack` của `FillStep`, vùng lớn hơn `PACK_RUNS_ABOVE`, chưa test nào đi qua; plan không yêu cầu).
- **Kết quả CI:** `scripts/check.sh` trên máy qua (3906 test JVM, 0 lỗi, 201 ảnh); `pr-check` xanh vòng đầu (lần chạy 50286458219).
- **Lệch so với plan:** Không có. Phần ngoài mục 3.2: không có. Câu khẳng định cũ viết lại theo đúng câu viết sẵn ở mục 3.5: `GapFillTest.tapOnLine_takesTheConnectedLineOnly` (`INSIDE` thành `ON_LINE`), `GapFillTest.tolerance_takesNearColorsOnly` (hai câu, `INSIDE` thành `ON_LINE`).
- **Việc còn lại:** không có.
- **Cần người xem:** ghi chú của rà soát (nhánh `redo` sau `pack`). Nhánh `claude/T-063-to-trung-net` script merge không xóa được, người xóa tay.
