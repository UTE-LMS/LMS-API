package com.hcmute.lms.lmsapi.service;

import com.hcmute.lms.lmsapi.dto.auth.UserPrincipal;
import com.hcmute.lms.lmsapi.dto.common.CsvImportResultResponse;
import com.hcmute.lms.lmsapi.dto.common.PageResponse;
import com.hcmute.lms.lmsapi.dto.score.AssessmentScoreTemplate;
import com.hcmute.lms.lmsapi.dto.section.EnrollmentImportResponse;
import com.hcmute.lms.lmsapi.dto.section.EnrollmentListResponse;
import com.hcmute.lms.lmsapi.dto.section.EnrollmentResponse;
import com.hcmute.lms.lmsapi.dto.section.EnrollmentStatusUpdateRequest;
import com.hcmute.lms.lmsapi.dto.section.StudentEnrollmentBriefResponse;
import com.hcmute.lms.lmsapi.enums.EnrollmentStatus;
import com.hcmute.lms.lmsapi.util.PageableValidationUtils;
import java.io.InputStream;
import java.util.Collection;
import org.springframework.web.multipart.MultipartFile;

/** Ghi danh sinh viên vào lớp học phần (F05a / US-20). */
public interface EnrollmentService {

  /**
   * Danh sách ghi danh của lớp (có phân trang, lọc trạng thái và tìm kiếm theo mã/họ tên sinh viên)
   * kèm tổng số đếm ENROLLED/WITHDRAWN toàn lớp.
   *
   * @param status lọc theo trạng thái (null: lấy cả hai)
   * @param search tìm theo mã SV hoặc họ tên (không phân biệt hoa thường, null: không lọc)
   * @param page chỉ số trang (0-indexed)
   * @param size kích thước trang (1..100)
   */
  EnrollmentListResponse getEnrollments(
      String sectionId, EnrollmentStatus status, String search, int page, int size);

  /**
   * Sinh viên đã khử trùng ghi danh trong nhiều lớp (một request thay cho vòng lặp theo từng lớp),
   * hỗ trợ tìm kiếm theo MSSV/họ tên và phân trang. Mỗi sectionId phải thuộc phạm vi READ của người
   * gọi; chỉ cần một lớp không được phép thì từ chối toàn bộ (fail-closed, không lộ dữ liệu của lớp
   * ngoài phạm vi).
   *
   * @param sectionIds các lớp cần lấy (bắt buộc khác rỗng, tối đa {@value #MAX_BATCH_SECTION_IDS})
   * @param status trạng thái ghi danh cần lấy (null: lấy cả hai)
   * @param search từ khóa tìm theo MSSV hoặc họ tên (không phân biệt hoa thường, null: không lọc)
   * @param page chỉ số trang (0-indexed)
   * @param size kích thước trang (1..100)
   * @param principal người dùng đang gọi (để kiểm tra phạm vi READ theo từng lớp)
   */
  PageResponse<StudentEnrollmentBriefResponse> getEnrollmentsBySections(
      Collection<String> sectionIds,
      EnrollmentStatus status,
      String search,
      int page,
      int size,
      UserPrincipal principal);

  default PageResponse<StudentEnrollmentBriefResponse> getEnrollmentsBySections(
      Collection<String> sectionIds, EnrollmentStatus status, UserPrincipal principal) {
    return getEnrollmentsBySections(
        sectionIds,
        status,
        null,
        PageableValidationUtils.DEFAULT_PAGE,
        PageableValidationUtils.DEFAULT_SIZE,
        principal);
  }

  /** Giới hạn số lớp trong một lần hỏi batch để tránh tải không kiểm soát. */
  int MAX_BATCH_SECTION_IDS = 100;

  /**
   * Nhập danh sách lớp từ tệp CSV (US-20/AC-1..AC-3): chỉ ghi danh ENROLLED những sinh viên đã tồn
   * tại trong hệ thống; mã sinh viên chưa tồn tại được báo lỗi theo dòng. Một thao tác thống nhất:
   * có dòng lỗi thì không ghi gì và trả lỗi theo từng dòng; thành công thì cập nhật sĩ số của lớp.
   * Chỉ được phép khi lớp và học kỳ còn OPEN.
   *
   * @param csv nội dung tệp CSV (UTF-8); luồng do người gọi đóng
   */
  EnrollmentImportResponse importEnrollments(String sectionId, InputStream csv, String actor);

  /**
   * Rút khỏi lớp hoặc ghi danh lại (US-20/AC-4); tính lại sĩ số của lớp trong cùng giao dịch. Chỉ
   * được phép khi lớp và học kỳ còn OPEN.
   */
  EnrollmentResponse updateStatus(
      String enrollmentId, EnrollmentStatusUpdateRequest request, String actorUsername);

  AssessmentScoreTemplate generateTemplateCsv();

  AssessmentScoreTemplate generateBulkTemplateCsv();

  CsvImportResultResponse importEnrollmentsBulk(MultipartFile file, UserPrincipal principal);
}
