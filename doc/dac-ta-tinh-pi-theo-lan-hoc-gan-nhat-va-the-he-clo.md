# Đặc tả — Tính PI theo lần học gần nhất theo môn và theo thế hệ CLO của lần học đó

- **Trạng thái:** BẢN NHÁP chờ sinh viên chốt và GVHD/Khoa xác nhận các điểm mở ở Mục 8. Chưa sửa mã nguồn.
- **Ngày lập:** 2026-12-11
- **Người yêu cầu:** `minhat5` (git identity hiện tại; IBS/IT chờ điền)
- **Liên quan:** `doc/dac-ta-thay-doi-nghiep-vu-va-phuong-an-tinh-clo.md` §4.4–§4.6 (công thức PI và quy tắc `LATEST` hiện hành), ADR 0011 (PI suy ra từ CLO), ADR 0014 (đo lường 4 cấp độ, học lại lấy lần gần nhất), ADR 0017 (tách import Đề cương khỏi ánh xạ CLO–PI liên khoa), ADR 0018 (so sánh học kỳ bằng `sortOrder`, bỏ `startDate`/`endDate`), ADR 0019 (gộp import CLO + chương vào đề cương), `doc/plan/F06-do-luong.md` §4.3, `.claude/rules/02-domain-invariants.md` (quy tắc cấp độ 3).
- **Phạm vi:** chỉ tầng tính PI (Cấp độ 3) khi sinh viên học một học phần nhiều lần, đặc biệt khi lần học lại dùng đề cương mới có tập CLO khác. Không đổi công thức Cấp độ 1–2, không đổi Cấp độ 4, không đổi schema (dùng lại các trường đã có: `student_results.{subjectId, syllabusId, sectionId, termId, status, programVersionId}` và `clo_pi_links.{programVersionId, syllabusId, cloId, piId, weight}`).

---

## 1. Bối cảnh và vấn đề

1. Một học phần có thể có nhiều phiên bản đề cương theo thời gian (khác `version`, có thể đã bị `ARCHIVED` khi phiên bản mới được xác nhận). Mỗi phiên bản sinh ra tập CLO riêng với `_id` riêng trong collection `clos` (mã `CLO1` chỉ duy nhất trong một đề cương).
2. Sinh viên có thể học lại / học cải thiện / học trễ một học phần nhiều lần ở các học kỳ khác nhau. Khi học lại, lớp mới dùng đề cương hiện hành — **không** gán lại đề cương cũ đã hết hạn, vì bài kiểm tra và chương học của hai đề cương không giống nhau.
3. Đặc tả hiện hành (§4.4, §4.6 mục 5) và ADR 0014 đã chốt nguyên tắc: tính PI từ kết quả CLO của **lần học hợp lệ gần nhất (`LATEST`)**.

Việc triển khai hiện tại (engine PI) chọn "mới nhất" theo khóa `(sinh viên, cloId)`:

```text
key = studentId + ":" + subjectId   // subjectId = cloId ở cấp CLO
```

Khóa này đúng khi học lại dùng **cùng đề cương** (cùng tập `cloId`, chỉ khác học kỳ). Nhưng khi học lại dùng **đề cương mới** (tập `cloId` khác), kết quả cũ và mới rơi vào khóa khác nhau nên engine giữ và cộng **cả hai thế hệ CLO** vào cùng một PI cho cùng một sinh viên — trái nguyên tắc `LATEST` (phải thay thế, không cộng dồn) và làm méo trọng số chuẩn hóa.

Mục tiêu của đặc tả này: chốt cách chọn lần học và cách tính PI để mỗi sinh viên chỉ đóng góp **một lần học duy nhất cho mỗi môn**, tính bằng **thế hệ CLO của chính lần học đó**, trong khi vẫn giữ nguyên các bất biến đã chốt (I/R/M ≠ trọng số, thiếu dữ liệu ≠ 0, công thức chuẩn hóa mẫu số theo các CLO đã có kết quả).

---

## 2. Khái niệm dùng trong đặc tả

| Khái niệm | Định nghĩa |
|---|---|
| **Lần học** của sinh viên `s` với học phần `c` | Một lớp học phần (`course_sections`) mà `s` có ghi danh `ENROLLED`. Mỗi lần học gắn đúng một đề cương (`syllabusId`) và đúng một học kỳ (`termId`). |
| **Kết quả CLO của lần học** | Các bản ghi `student_results` cấp `CLO` do lần học đó sinh ra, với `subjectId = cloId`, `syllabusId` = đề cương của lớp, `termId` = học kỳ của lớp, `status ∈ {COMPUTED, INSUFFICIENT_DATA, NOT_APPLICABLE}`. |
| **Lần học gần nhất (`LATEST`) của `(s, c)` trong một lần chạy tính** | Lần học có học kỳ mới nhất (theo `terms.sortOrder`, fallback `academicYear → semester → code → id` như ADR 0018) trong số các lần học của `s` với `c` **nằm trong phạm vi sections của lần chạy**, và có ít nhất một kết quả CLO `COMPUTED`. Nếu hòa thứ tự học kỳ (cùng `termId`), lấy lần học có kết quả `COMPUTED` được tính sau / `sectionId` lớn hơn theo thứ tự ổn định để kết quả chạy lại không đổi (xem Mục 6). |
| **Thế hệ CLO** | Tập CLO thuộc một đề cương cụ thể. Hai đề cương khác phiên bản là hai thế hệ khác nhau dù mã hiển thị trùng nhau (ví dụ cùng `CLO1`). |
| **Liên kết áp dụng cho lần học** | Các `clo_pi_links` có `programVersionId` = phiên bản CTĐT của sinh viên, `syllabusId` = đề cương của lần học được chọn, và `cloId` thuộc kết quả CLO `COMPUTED` của lần học đó. |

---

## 3. Quy tắc chọn lần học (áp dụng trước khi tính PI)

Áp dụng cho **mỗi cặp `(sinh viên, học phần)`**, trước khi gom CLO vào bất kỳ PI nào:

1. Chỉ xét các lần học có trong phạm vi của lần chạy tính (xem Mục 7 về phạm vi). Ngoài phạm vi thì không tham gia lần chạy này — không tự nạp thêm dữ liệu ngoài phạm vi.
2. Trong các lần học của `(s, c)`, chọn **đúng một** lần học gần nhất theo thứ tự học kỳ (`LATEST`). Mọi lần học cũ hơn bị **loại khỏi phép tính PI của lần chạy này** (vẫn giữ nguyên kết quả cấp 1–2 trong DB để truy vết lịch sử, không xóa).
3. Lần học được chọn phải có ít nhất một kết quả CLO `COMPUTED`. Nếu lần học gần nhất về thời gian chỉ có `INSUFFICIENT_DATA` / `NOT_APPLICABLE` (chưa đủ điểm để tính cấp 2), thì lần học đó **không** được chọn và cũng **không** rơi về (fallback) lần học cũ hơn — môn `c` coi như sinh viên chưa có đóng góp hợp lệ cho PI trong lần chạy này. Lý do: tôn trọng bất biến "thiếu dữ liệu ≠ 0" và nguyên tắc chỉ dùng `COMPUTED` của lần học gần nhất; dùng tạm điểm cũ sẽ làm PI phản ánh một lần học mà sinh viên đã thay thế.
4. Học đúng hạn, học lại, học cải thiện và học trễ đều dùng chung quy tắc này. "Học trễ" (học ở học kỳ muộn hơn tiến độ chuẩn của khóa) không có cơ chế riêng: chỉ cần lần học đó là lần gần nhất của `(s, c)` trong phạm vi chạy thì các CLO của nó được dùng.
5. Kết quả CLO của lần học được chọn được mang theo `syllabusId` của chính lần học đó sang bước tính PI. Không ánh xạ qua mã CLO (`code`) giữa các thế hệ.

---

## 4. Quy tắc tính PI theo thế hệ CLO của lần học được chọn

Với mỗi sinh viên `s`, mỗi PI `m` thuộc `programVersionId` của `s`:

1. Nạp **toàn bộ** `clo_pi_links` của `programVersionId` đó (gồm cả link của đề cương đã `ARCHIVED`). Không lọc link theo trạng thái đề cương — link cũ vẫn hợp lệ cho sinh viên chưa học lại, link mới hợp lệ cho sinh viên đã học lại bằng đề cương mới.
2. Với mỗi học phần `c`, chỉ xét link thỏa cả ba điều kiện:
   - `link.programVersionId` = CTĐT của `s`;
   - `link.syllabusId` = `syllabusId` của lần học `LATEST` của `(s, c)` đã chọn ở Mục 3;
   - `link.cloId` có kết quả CLO cấp 2 `COMPUTED` trong lần học đó.
   
   Nói cách khác: **một môn chỉ đóng góp qua đúng một thế hệ CLO — thế hệ của lần học gần nhất của sinh viên với môn đó.** Hai thế hệ của cùng một môn không bao giờ cùng xuất hiện trong tử số của một PI cho cùng một sinh viên.
3. Tập `Evaluated(s, PI_m)` là tập các cặp `(c, j)` thỏa điều kiện ở bước 2 và có `link.piId = PI_m`. Công thức giữ nguyên như đặc tả gốc §4.4:

   $$Value(PI_{s,m}) = \frac{\sum_{(c,j) \in \text{Evaluated}(s, PI_m)} W_{CLO_{c,j} \to PI_m} \times Value(CLO_{s,c,j})}{\sum_{(c,j) \in \text{Evaluated}(s, PI_m)} W_{CLO_{c,j} \to PI_m}}$$

   với $W_{CLO_{c,j} \to PI_m} = \text{clo\_pi\_links.weight} \in (0, 1]$, không ép tổng thiết kế bằng $1.0$; mẫu số chỉ cộng các link có dữ liệu của lần học được chọn nên tổng tỷ trọng chuẩn hóa của sinh viên luôn bằng $1.0$.

4. `completeness` của kết quả PI:
   - `availableCount` = số link trong `Evaluated(s, PI_m)` (đã có kết quả `COMPUTED` ở lần học được chọn).
   - `requiredCount` = số link **áp dụng cho sinh viên này**, tức số link của PI `m` thuộc các syllabus của các lần học `LATEST` đã chọn của `s` (mỗi môn chỉ tính đúng một thế hệ). Không đếm link của thế hệ cũ đã bị thay thế, cũng không đếm link của thế hệ mới mà sinh viên chưa học tới. Nhờ vậy sinh viên chỉ học một thế hệ không bị báo thiếu dữ liệu giả tạo vì thế hệ còn lại.
   - `ratio = availableCount / requiredCount`. Nếu `requiredCount = 0` (chưa có môn nào liên kết tới PI này trong các lần học đã chọn) thì PI ở trạng thái `INSUFFICIENT_DATA`, `value = null`, không chia cho 0.
5. Nếu `Evaluated(s, PI_m)` rỗng nhưng `requiredCount > 0` (đã có link áp dụng nhưng chưa có kết quả `COMPUTED` nào, kể cả trường hợp lần học gần nhất thiếu dữ liệu bị loại ở Mục 3.3), PI ở trạng thái `INSUFFICIENT_DATA` với `availableCount = 0`. Không dùng kết quả của lần học cũ hơn để lấp vào.
6. Cấp độ 4 (PLO) giữ nguyên: chỉ tổng hợp từ các PI `COMPUTED` của sinh viên theo `pis.weight` của cùng `programVersionId`. Không đổi cách chọn PI cho PLO trong đặc tả này.

---

## 5. Điều kiện dữ liệu bắt buộc (nếu thiếu thì báo, không tự suy)

1. **Mỗi đề cương mới phải có liên kết CLO–PI riêng trong cùng `programVersionId`** (import qua `POST /api/v1/syllabi/{syllabusId}/clo-pi-links/import`, tệp mẫu `cloCode, piCode, linkWeight`). Ai học lại bằng đề cương mới mà đề cương đó chưa có link trong CTĐT của sinh viên thì phần đóng góp của môn đó bị thiếu trong PI — hệ thống phải **báo cảnh báo độ phủ** ("đề cương X chưa có liên kết CLO–PI trong CTĐT Y") trong kết quả lần chạy, tuyệt đối không tự ánh xạ theo mã CLO trùng nhau giữa hai thế hệ và không tự đặt trọng số.
2. Trọng số của link thế hệ mới do Quản lý CTĐT/Khoa cung cấp như mọi link khác; hệ thống không suy từ trọng số của thế hệ cũ.
3. Link chỉ dùng để tính khi đã `VERIFIED` (theo bất biến hiện hành). Link `UNVERIFIED` không tham gia tính chính thức.
4. Nếu một PI có link thuộc nhiều thế hệ của cùng một môn, việc chọn thế hệ nào cho một sinh viên **không** do cấu hình link quyết định mà do lần học `LATEST` của sinh viên quyết định (Mục 3–4). Không cần thêm cờ "thế hệ đang áp dụng" trên link hay trên PI.

---

## 6. Thứ tự học kỳ và tính ổn định của phép chọn

1. Thứ tự mới/hơn giữa hai lần học được xác định bằng `terms.sortOrder` (năm học × 10 + học kỳ), fallback `academicYear → semester → code → id` — dùng đúng `TermOrderingUtils.compare` hiện hành (ADR 0018). Không dùng `startDate`/`endDate`.
2. Nếu hai lần học của `(s, c)` ở cùng một học kỳ (sinh viên học hai lớp khác nhau của cùng môn trong cùng kỳ — trường hợp hiếm), chọn lần học có kết quả `COMPUTED` **sau cùng theo thứ tự ổn định**: ưu tiên `sectionId` lớn hơn khi mọi tiêu chí học kỳ hòa nhau. Quy tắc này cố ý không dùng điểm cao hơn/thấp hơn để chọn, vì chọn theo điểm sẽ làm PI phụ thuộc vào kết quả thi chứ không phải tiến trình học.
3. Cùng một phạm vi chạy, cùng dữ liệu đầu vào ⇒ cùng tập lần học được chọn. Chạy lại cho cùng kết quả PI (tính xác định).

---

## 7. Phạm vi lần chạy tính (run scope)

1. Phép chọn `LATEST` chỉ xét trong phạm vi sections mà lần chạy nạp vào (theo `sectionIds` / `programVersionId` / `courseIds` / `termId` của request). Đây là hành vi có chủ đích: một run chỉ phản ánh đúng các lớp trong run.
2. Muốn PI phản ánh toàn bộ quá trình học của sinh viên (kể cả các môn đã học ở học kỳ trước và lần học lại mới nhất), lần chạy phải dùng phạm vi `COHORT`/`PROGRAM` đủ các môn của `programVersionId` của sinh viên. Chạy phạm vi `SECTION` chỉ gồm lớp học lại sẽ chỉ tính PI từ lớp đó — báo cáo phải ghi rõ phạm vi này (đã có `scopeRef` trong `calculation_runs`).
3. Sinh viên thuộc nhiều `programVersionId` khác nhau (khác khóa/khoa học chung lớp) vẫn được gom tính theo đúng `students.programVersionId` của từng người như hiện hành; đặc tả này không đổi cơ chế đó. Sinh viên chưa được gán `programVersionId` chỉ có kết quả tới cấp CLO, không tự gán PI/PLO của CTĐT khác.

---

## 8. Điểm mở cần Khoa / GVHD xác nhận

| # | Điểm mở | Đề xuất trong đặc tả này | Nếu Khoa chốt khác thì ảnh hưởng |
|---|---|---|---|
| O1 | Lần học gần nhất thiếu dữ liệu (`INSUFFICIENT_DATA`) nhưng lần học trước đó có `COMPUTED` — có được dùng tạm lần trước cho PI không? | **Không** (Mục 3.3): môn đó không đóng góp cho PI trong lần chạy này, PI có thể `INSUFFICIENT_DATA` một phần. Tôn trọng "thiếu ≠ 0" và "lần mới nhất thay thế lần cũ". | Nếu cho fallback, phải ghi rõ là ngoại lệ và chỉ ra trong báo cáo để tránh hiểu nhầm PI là của lần học mới nhất. |
| O2 | Có dùng lịch sử lần học cũ trong báo cáo PI tích lũy (ví dụ cột "PI từng học qua nhiều thế hệ") không? | Không trong phạm vi đặc tả này; lịch sử chỉ ở cấp 1–2 theo từng lớp để truy vết. | Thêm nhu cầu báo cáo riêng, không đổi công thức PI hiện tại. |
| O3 | Khi đề cương mới đổi cấu trúc CLO, nhóm liên kết mới được duyệt bởi ai và vào thời điểm nào (trước khi mở lớp học lại hay sau)? | Phải có link `VERIFIED` cho đề cương mới trong cùng `programVersionId` trước lần chạy PI chính thức dùng kết quả học lại; thiếu thì cảnh báo độ phủ (Mục 5.1). | Nếu Khoa cho tính tạm bằng link cũ theo mã CLO, cần ADR riêng vì đi ngược nguyên tắc không tự suy ánh xạ. |

---

## 9. Ví dụ minh họa (dữ liệu giả định, chỉ để kiểm chứng công thức)

Giả sử CTĐT `PV1` có `PI1.1` (`passThreshold = 0.6`). Môn `OOP` có hai thế hệ đề cương:

- Đề cương `S-OLD` (đã `ARCHIVED`): `CLO1-old` ($W \to PI1.1 = 0.5$), `CLO2-old` ($W = 0.5$).
- Đề cương `S-NEW` (hiện hành): `CLO1-new` ($W \to PI1.1 = 0.6$), `CLO2-new` ($W = 0.4$).

Sinh viên A học OOP lần 1 bằng `S-OLD` ở HK1, kết quả CLO: `CLO1-old = 0.8`, `CLO2-old = 0.4`. Sinh viên A **không** học lại.

Sinh viên B học OOP lần 1 bằng `S-OLD` ở HK1 (kết quả như A), rồi học lại ở HK3 bằng `S-NEW`, kết quả: `CLO1-new = 0.9`, `CLO2-new = 0.5`.

Tính `PI1.1` của từng sinh viên (giả sử chưa xét các môn khác đóng góp vào `PI1.1`):

- **Sinh viên A:** lần học `LATEST` là HK1/`S-OLD`. Link áp dụng: cả hai link cũ. `Value(PI1.1) = (0.5×0.8 + 0.5×0.4) / (0.5+0.5) = 0.60`. `requiredCount = 2`, `availableCount = 2`, `ratio = 1.0`. → Đạt ngưỡng 0.6.
- **Sinh viên B:** lần học `LATEST` là HK3/`S-NEW`. Chỉ xét link mới, bỏ hoàn toàn kết quả HK1. `Value(PI1.1) = (0.6×0.9 + 0.4×0.5) / (0.6+0.4) = 0.74`. `requiredCount = 2` (hai link của thế hệ mới), `ratio = 1.0`. → Đạt.

Nếu engine cũ (khóa theo `cloId`) tính cho B, tử số sẽ cộng cả bốn CLO của hai thế hệ: `(0.5×0.8 + 0.5×0.4 + 0.6×0.9 + 0.4×0.5) / (0.5+0.5+0.6+0.4) = 1.34 / 2.0 = 0.67` — một con số không tương ứng với bất kỳ lần học thực tế nào của B. Đây chính là lỗi đặc tả này sửa.

Ca học trễ: sinh viên C thuộc khóa theo tiến độ chuẩn phải học OOP ở HK2 nhưng học ở HK4 bằng `S-NEW` (lần đầu và duy nhất trong phạm vi chạy `PROGRAM`). Lần học `LATEST` của `(C, OOP)` là HK4/`S-NEW` ⇒ tính bằng thế hệ mới, cùng cách như sinh viên học lại. Không có đường rẽ riêng cho "trễ".

Ca thiếu dữ liệu điểm mở O1: sinh viên B học lại HK3 nhưng chỉ một bài được nhập điểm nên cấp 2 là `INSUFFICIENT_DATA`. Theo Mục 3.3, môn OOP không đóng góp vào `PI1.1` của B trong run này (`availableCount` từ OOP = 0); điểm cũ HK1 không được dùng thay thế.

---

## 10. Acceptance Criteria cho lần triển khai sau (chưa sửa mã trong đợt này)

- [ ] **AC-PI-01 — Học lại cùng đề cương:** sinh viên học lại cùng một đề cương ở học kỳ sau; PI chỉ dùng kết quả của lần học sau (không cộng, không trung bình hai lần).
- [ ] **AC-PI-02 — Học lại đổi đề cương:** sinh viên học lại bằng đề cương mới cùng `programVersionId`; PI chỉ dùng tập CLO và trọng số của đề cương mới, `requiredCount` không đếm link của đề cương cũ.
- [ ] **AC-PI-03 — Hai thế hệ song song trong cùng một run:** sinh viên chưa học lại tính bằng CLO cũ, sinh viên đã học lại tính bằng CLO mới, trong cùng một lần chạy `COHORT`/`PROGRAM`.
- [ ] **AC-PI-04 — Học trễ:** sinh viên học môn ở học kỳ muộn hơn tiến độ chuẩn (lần đầu tiên với môn đó trong phạm vi chạy) được tính bình thường bằng đề cương của lần học đó.
- [ ] **AC-PI-05 — Lần mới nhất thiếu dữ liệu:** lần học gần nhất chỉ `INSUFFICIENT_DATA` ⇒ môn không đóng góp vào PI, không fallback điểm cũ, PI báo `completeness` đúng (Mục 4.4–4.5).
- [ ] **AC-PI-06 — Thiếu link cho đề cương mới:** đề cương mới chưa có `clo_pi_links` `VERIFIED` trong `programVersionId` ⇒ đóng góp của môn bị thiếu và run có cảnh báo độ phủ; hệ thống không tự suy link theo mã CLO.
- [ ] **AC-PI-07 — Cùng kỳ hai lớp:** hai lần học cùng môn cùng học kỳ ⇒ chọn theo tie-break ổn định ở Mục 6.2; chạy lại cho cùng kết quả.
- [ ] **AC-PI-08 — Phạm vi run:** chạy `SECTION` chỉ gồm lớp học lại ⇒ PI chỉ phản ánh các lớp trong run; chạy `PROGRAM` đủ môn ⇒ `LATEST` xét trên toàn bộ lần học trong phạm vi đó.
- [ ] **AC-PI-09 — Truy vết:** mỗi `inputs[]` của kết quả PI trỏ đúng `refId` của kết quả CLO thuộc lần học được chọn; kết quả cấp 1–2 của các lần học cũ vẫn còn nguyên để truy vết lịch sử.

---

## 11. Hệ quả triển khai (ghi nhận, không thực hiện trong đợt viết đặc tả)

1. Sửa engine PI (`ProgramOutcomeCalculationEngine.computeLevel3Pi`): thay khóa chọn `(studentId, cloId)` bằng bước chọn lần học gần nhất theo `(studentId, courseId)` dựa trên `student_results.syllabusId` + `termId`, rồi lọc link theo `syllabusId` của lần học đó; sửa `requiredCount` theo Mục 4.4. Không đổi schema, không đổi công thức chuẩn hóa.
2. Bổ sung test cho Mục 10 (hiện chưa có test ca học lại/`LATEST` cho tầng PI) và ví dụ tính tay ở Mục 9 làm bộ kiểm chứng độc lập (Rubric K1).
3. Đồng bộ các tài liệu bị ảnh hưởng trong cùng thay đổi khi triển khai: `doc/dac-ta-thay-doi-nghiep-vu-va-phuong-an-tinh-clo.md` §4.4/§4.6, `doc/plan/F06-do-luong.md` §4.3, `.claude/rules/02-domain-invariants.md` (mục cấp độ 3), và ADR mới đánh số tiếp theo sau ADR 0020 ghi nhận quyết định này.
4. UI/báo cáo: hiển thị phạm vi run và cảnh báo độ phủ khi thiếu link cho một thế hệ (Mục 5.1, 7.2). Repo UI có nhật ký riêng.
