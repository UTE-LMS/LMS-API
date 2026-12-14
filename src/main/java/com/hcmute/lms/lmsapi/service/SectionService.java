package com.hcmute.lms.lmsapi.service;

import com.hcmute.lms.lmsapi.dto.auth.UserPrincipal;
import com.hcmute.lms.lmsapi.dto.auth.UserResponse;
import com.hcmute.lms.lmsapi.dto.common.CsvImportResultResponse;
import com.hcmute.lms.lmsapi.dto.common.PageResponse;
import com.hcmute.lms.lmsapi.dto.score.AssessmentScoreTemplate;
import com.hcmute.lms.lmsapi.dto.section.SectionAssessmentsWorkspaceResponse;
import com.hcmute.lms.lmsapi.dto.section.SectionRequest;
import com.hcmute.lms.lmsapi.dto.section.SectionResponse;
import com.hcmute.lms.lmsapi.dto.section.SectionStatusUpdateRequest;
import com.hcmute.lms.lmsapi.dto.section.SectionUpdateRequest;
import java.util.List;
import org.springframework.web.multipart.MultipartFile;

/** Quản lý lớp học phần (F05a / US-19). */
public interface SectionService {

  /**
   * Liệt kê lớp học phần có phân trang mà người gọi được phép đọc (US-19/AC-4: giảng viên chỉ thấy
   * lớp mình phụ trách), hỗ trợ lọc theo năm học, học kỳ, học phần, danh sách giảng viên và tìm
   * theo mã lớp.
   *
   * @param academicYear lọc theo năm học (chỉ áp dụng khi termId trống; null: không lọc)
   * @param termId lọc theo học kỳ (null: không lọc)
   * @param courseId lọc theo học phần (null: không lọc)
   * @param lecturerIds lọc các lớp có giảng viên nằm trong danh sách (hỗ trợ nhiều ObjectId; null
   *     hoặc rỗng: không lọc)
   * @param search tìm theo mã lớp (không phân biệt hoa thường, null: không lọc)
   * @param page chỉ số trang (0-indexed)
   * @param size kích thước trang (1..100)
   */
  PageResponse<SectionResponse> getSections(
      UserPrincipal principal,
      String academicYear,
      String termId,
      String courseId,
      List<String> lecturerIds,
      String search,
      int page,
      int size);

  /**
   * Liệt kê giảng viên đang hoạt động ({@code Role.LECTURER}, {@code UserStatus.ACTIVE}), có thể
   * lọc theo Khoa.
   *
   * @param facultyId lọc theo Khoa (null: lấy tất cả giảng viên đang hoạt động)
   */
  List<UserResponse> getActiveLecturers(String facultyId);

  SectionResponse getSection(String id);

  /**
   * Không gian làm việc danh sách bài đánh giá của lớp đã ghép sẵn: thông tin lớp, bài của lớp,
   * khung mẫu của đề cương, chương, CLO và metadata học phần trong một lần gọi.
   *
   * <p>Quyền: người gọi phải có READ trên lớp (kiểm tra ở controller) và, đối với danh sách khung
   * mẫu, phải có READ trên đề cương — thiếu quyền READ trên đề cương thì {@code templates} trả rỗng
   * thay vì từ chối toàn bộ workspace.
   */
  SectionAssessmentsWorkspaceResponse getAssessmentsWorkspace(
      String sectionId, UserPrincipal principal);

  SectionResponse createSection(SectionRequest request);

  SectionResponse updateLecturers(String id, SectionUpdateRequest request);

  default SectionResponse updateStatus(
      String id, SectionStatusUpdateRequest request, String actorUsername) {
    return updateStatus(id, request, actorUsername, true);
  }

  SectionResponse updateStatus(
      String id, SectionStatusUpdateRequest request, String actorUsername, boolean canReopenLocked);

  AssessmentScoreTemplate generateTemplateCsv();

  CsvImportResultResponse importSections(MultipartFile file, UserPrincipal principal);
}
