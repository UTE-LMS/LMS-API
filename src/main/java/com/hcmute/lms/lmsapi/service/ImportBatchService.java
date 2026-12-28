package com.hcmute.lms.lmsapi.service;

import com.hcmute.lms.lmsapi.dto.auth.UserPrincipal;
import com.hcmute.lms.lmsapi.dto.common.PageResponse;
import com.hcmute.lms.lmsapi.dto.score.ImportBatchAttainmentPreviewResponse;
import com.hcmute.lms.lmsapi.dto.score.ImportBatchCreateRequest;
import com.hcmute.lms.lmsapi.dto.score.ImportBatchResponse;
import com.hcmute.lms.lmsapi.dto.score.ImportFilePreviewResponse;
import com.hcmute.lms.lmsapi.dto.score.ImportRowErrorResponse;
import java.util.List;
import org.springframework.data.domain.Pageable;

/** Nhập điểm từ tệp CSV (F05b, US-21..24). Quyền theo lớp được kiểm ở controller. */
public interface ImportBatchService {

  /**
   * Tải tệp, kiểm tra điều kiện nhập và cấp lô {@code UPLOADED} (US-21). Không tạo lô (không ghi
   * gì) khi: bài chưa APPROVED/SCORE_ENTERED, lớp/học kỳ khóa điểm, bài không phải ITEM, tệp đã
   * CONFIRMED trước đó (409), lỗi cấp tệp (400), ánh xạ cột sai.
   *
   * @param content nội dung tệp gốc: CSV (UTF-8) hoặc .xlsx (theo đuôi {@code fileName}, ADR 0015)
   */
  ImportBatchResponse createBatch(
      String sectionId,
      String assessmentId,
      String fileName,
      byte[] content,
      ImportBatchCreateRequest request,
      UserPrincipal actor);

  /**
   * Đọc tệp .csv hoặc .xlsx và trả về tên cột cùng số dòng dữ liệu, không lưu gì. Giao diện dùng để
   * tự ánh xạ cột (trình duyệt không đọc được .xlsx). Lỗi cấp tệp trả 400 giống {@link
   * #createBatch}.
   */
  ImportFilePreviewResponse previewFile(String fileName, byte[] content);

  /**
   * Kiểm tra từng dòng, ghi {@code import_row_errors} (thay lỗi của lần kiểm tra trước) và chuyển
   * lô sang VALIDATED hoặc HAS_ERRORS (US-22, US-23). Chạy lại được khi lô chưa xác nhận.
   */
  ImportBatchResponse validateBatch(String batchId, UserPrincipal actor);

  /**
   * Xác nhận lô VALIDATED trong một transaction: ghi toàn bộ scores, chuyển bài sang SCORE_ENTERED
   * nếu đây là lô đầu, chuyển lô sang CONFIRMED và ghi audit {@code IMPORT_CONFIRM}; lỗi giữa chừng
   * thì không ghi gì (US-24).
   */
  ImportBatchResponse confirmBatch(String batchId, UserPrincipal actor);

  /**
   * Mức đạt CLO dự kiến của bài nếu xác nhận lô VALIDATED này ngay bây giờ (ADR 0028). Dùng cùng
   * bước kiểm tra lại và cùng phép tính với {@link #confirmBatch}, không ghi gì. Lô không ở
   * VALIDATED, lớp/bài không cho nhập điểm, dữ liệu đã đổi hoặc CLO thiếu ngưỡng đạt: 422.
   */
  ImportBatchAttainmentPreviewResponse previewAttainment(String batchId);

  /**
   * Chuyển lô sang ROLLED_BACK. Lô chưa xác nhận (UPLOADED, VALIDATED, HAS_ERRORS) chỉ đổi trạng
   * thái. Lô CONFIRMED được gỡ trong một transaction (ADR 0027): xóa điểm lô đã thêm, trả điểm lô
   * đã ghi đè về giá trị trước đó, tính lại mức đạt CLO của bài và ghi audit; từ chối 422 khi điểm
   * đã dùng trong lượt tính chính thức, đã bị lô sau ghi đè hoặc không đủ dữ liệu để khôi phục.
   *
   * @param reason bắt buộc với lô CONFIRMED (thiếu thì 400), tùy chọn với lô chưa xác nhận
   */
  ImportBatchResponse rollbackBatch(String batchId, String reason, UserPrincipal actor);

  ImportBatchResponse getBatch(String batchId);

  /** Các lô của một bài trong một lớp, mới nhất trước. */
  List<ImportBatchResponse> listBatches(String sectionId, String assessmentId);

  /** Lỗi theo dòng của lô, sắp theo số dòng. */
  PageResponse<ImportRowErrorResponse> getErrors(String batchId, Pageable pageable);
}
