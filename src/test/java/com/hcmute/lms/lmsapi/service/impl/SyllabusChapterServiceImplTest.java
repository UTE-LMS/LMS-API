package com.hcmute.lms.lmsapi.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.hcmute.lms.lmsapi.document.Clo;
import com.hcmute.lms.lmsapi.document.Syllabus;
import com.hcmute.lms.lmsapi.document.SyllabusChapter;
import com.hcmute.lms.lmsapi.dto.AssessmentScoreTemplate;
import com.hcmute.lms.lmsapi.dto.SyllabusChapterImportResponse;
import com.hcmute.lms.lmsapi.dto.SyllabusChapterRequest;
import com.hcmute.lms.lmsapi.dto.SyllabusChapterResponse;
import com.hcmute.lms.lmsapi.enums.SyllabusStatus;
import com.hcmute.lms.lmsapi.exception.AppException;
import com.hcmute.lms.lmsapi.exception.BusinessRuleViolationException;
import com.hcmute.lms.lmsapi.exception.ResourceNotFoundException;
import com.hcmute.lms.lmsapi.repository.AssessmentRepository;
import com.hcmute.lms.lmsapi.repository.CloRepository;
import com.hcmute.lms.lmsapi.repository.SyllabusChapterRepository;
import com.hcmute.lms.lmsapi.repository.SyllabusRepository;
import com.hcmute.lms.lmsapi.util.XlsxCsvConverter;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;

@ExtendWith(MockitoExtension.class)
@DisplayName("SyllabusChapterServiceImpl")
class SyllabusChapterServiceImplTest {

  private static final String SYLLABUS_ID = "671dcba5f123456789abc100";
  private static final String OTHER_SYLLABUS_ID = "671dcba5f123456789abc999";
  private static final String CHAPTER_ID = "671dcba5f123456789abc200";
  private static final String CHAPTER_2_ID = "671dcba5f123456789abc201";
  private static final String CLO1_ID = "671dcba5f123456789abc001";
  private static final String CLO2_ID = "671dcba5f123456789abc002";

  @Mock private SyllabusChapterRepository chapterRepository;
  @Mock private SyllabusRepository syllabusRepository;
  @Mock private CloRepository cloRepository;
  @Mock private AssessmentRepository assessmentRepository;

  @InjectMocks private SyllabusChapterServiceImpl service;

  private Syllabus activeSyllabus() {
    return Syllabus.builder().id(SYLLABUS_ID).status(SyllabusStatus.CONFIRMED).build();
  }

  private MockMultipartFile csvFile(String name, String content) {
    return new MockMultipartFile(
        "file", name, "text/csv", content.getBytes(StandardCharsets.UTF_8));
  }

  private MockMultipartFile xlsxFile(String name, String csvContent) {
    byte[] xlsx = XlsxCsvConverter.fromCsv(csvContent.getBytes(StandardCharsets.UTF_8));
    return new MockMultipartFile(
        "file", name, "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", xlsx);
  }

  @Test
  @DisplayName("Sinh tệp mẫu CSV sử dụng danh sách CLO của đề cương")
  void generateImportTemplateCsv_withClos() {
    when(syllabusRepository.findById(SYLLABUS_ID)).thenReturn(Optional.of(activeSyllabus()));
    when(cloRepository.findBySyllabusIdOrderByCodeAsc(SYLLABUS_ID))
        .thenReturn(
            List.of(
                Clo.builder().id(CLO2_ID).syllabusId(SYLLABUS_ID).code("CLO2").build(),
                Clo.builder().id(CLO1_ID).syllabusId(SYLLABUS_ID).code("CLO1").build()));

    AssessmentScoreTemplate template = service.generateImportTemplateCsv(SYLLABUS_ID);

    assertThat(template.fileName()).isEqualTo("syllabus-chapters-template.csv");
    String text = new String(template.content(), StandardCharsets.UTF_8);
    assertThat(text)
        .contains("code,title,description,cloCodes")
        .contains("CH1,Chương 1: Tổng quan,Giới thiệu các khái niệm nền tảng,CLO1")
        .contains("CH2,Chương 2: Ứng dụng và phân tích,Nội dung thực hành và bài tập,CLO1;CLO2");
  }

  @Test
  @DisplayName("Sinh tệp mẫu CSV khi đề cương chưa có CLO dùng mặc định CLO1")
  void generateImportTemplateCsv_withoutClos_usesDefaultClo1() {
    when(syllabusRepository.findById(SYLLABUS_ID)).thenReturn(Optional.of(activeSyllabus()));
    when(cloRepository.findBySyllabusIdOrderByCodeAsc(SYLLABUS_ID)).thenReturn(List.of());

    AssessmentScoreTemplate template = service.generateImportTemplateCsv(SYLLABUS_ID);

    String text = new String(template.content(), StandardCharsets.UTF_8);
    assertThat(text)
        .contains("CH1,Chương 1: Tổng quan,Giới thiệu các khái niệm nền tảng,CLO1")
        .contains("CH2,Chương 2: Ứng dụng và phân tích,Nội dung thực hành và bài tập,CLO1");
  }

  @Test
  @DisplayName("Sinh tệp mẫu CSV cho đề cương không tồn tại -> 404")
  void generateImportTemplateCsv_missingSyllabus_throwsNotFound() {
    when(syllabusRepository.findById(SYLLABUS_ID)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> service.generateImportTemplateCsv(SYLLABUS_ID))
        .isInstanceOf(ResourceNotFoundException.class);
  }

  @Test
  @DisplayName(
      "Import chương từ CSV thành công: khớp CLO không phân biệt hoa thường, cảnh báo chương chưa có CLO")
  void importChapters_csvSuccess() {
    Clo clo1 = Clo.builder().id(CLO1_ID).syllabusId(SYLLABUS_ID).code("CLO1").bloomLevel(2).build();
    Clo clo2 = Clo.builder().id(CLO2_ID).syllabusId(SYLLABUS_ID).code("CLO2").bloomLevel(3).build();

    when(syllabusRepository.findById(SYLLABUS_ID)).thenReturn(Optional.of(activeSyllabus()));
    when(cloRepository.findBySyllabusIdOrderByCodeAsc(SYLLABUS_ID)).thenReturn(List.of(clo1, clo2));
    when(cloRepository.findAllById(any())).thenReturn(List.of(clo1, clo2));

    SyllabusChapter saved1 =
        SyllabusChapter.builder()
            .id(CHAPTER_ID)
            .syllabusId(SYLLABUS_ID)
            .code("CH1")
            .title("Chương 1")
            .cloIds(List.of(CLO2_ID, CLO1_ID))
            .build();
    SyllabusChapter saved2 =
        SyllabusChapter.builder()
            .id(CHAPTER_2_ID)
            .syllabusId(SYLLABUS_ID)
            .code("CH2")
            .title("Chương 2")
            .cloIds(List.of())
            .build();

    when(chapterRepository.findBySyllabusIdOrderByCodeAsc(SYLLABUS_ID))
        .thenReturn(List.of(), List.of(saved1, saved2));
    when(chapterRepository.saveAll(anyList())).thenAnswer(inv -> inv.getArgument(0));

    String csv =
        "\uFEFFcode,title,description,cloCodes\n"
            + "CH1,Chương 1,Mô tả 1,clo2; CLO1; clo2\n"
            + "CH2,Chương 2,,\n";

    SyllabusChapterImportResponse response =
        service.importChapters(SYLLABUS_ID, csvFile("chapters.csv", csv));

    assertThat(response.getSyllabusId()).isEqualTo(SYLLABUS_ID);
    assertThat(response.getTotalRows()).isEqualTo(2);
    assertThat(response.getImportedCount()).isEqualTo(2);
    assertThat(response.getUpdatedCount()).isEqualTo(0);
    assertThat(response.getWarnings())
        .hasSize(1)
        .first()
        .asString()
        .contains("Dòng 3")
        .contains("CH2");
    assertThat(response.getChapters()).hasSize(2);
    assertThat(response.getChapters().get(0).getClos())
        .extracting(SyllabusChapterResponse.CloBrief::getCode)
        .containsExactly("CLO1", "CLO2");
  }

  @Test
  @DisplayName("Import chương từ Excel .xlsx thành công")
  void importChapters_xlsxSuccess() {
    Clo clo1 = Clo.builder().id(CLO1_ID).syllabusId(SYLLABUS_ID).code("CLO1").bloomLevel(2).build();
    when(syllabusRepository.findById(SYLLABUS_ID)).thenReturn(Optional.of(activeSyllabus()));
    when(cloRepository.findBySyllabusIdOrderByCodeAsc(SYLLABUS_ID)).thenReturn(List.of(clo1));
    when(cloRepository.findAllById(any())).thenReturn(List.of(clo1));

    SyllabusChapter saved =
        SyllabusChapter.builder()
            .id(CHAPTER_ID)
            .syllabusId(SYLLABUS_ID)
            .code("CH1")
            .title("Chương 1")
            .description("Nội dung 1")
            .cloIds(List.of(CLO1_ID))
            .build();
    when(chapterRepository.findBySyllabusIdOrderByCodeAsc(SYLLABUS_ID))
        .thenReturn(List.of(), List.of(saved));
    when(chapterRepository.saveAll(anyList())).thenAnswer(inv -> inv.getArgument(0));

    String csv = "code,title,description,cloCodes\nCH1,Chương 1,Nội dung 1,CLO1\n";
    SyllabusChapterImportResponse response =
        service.importChapters(SYLLABUS_ID, xlsxFile("chapters.xlsx", csv));

    assertThat(response.getTotalRows()).isEqualTo(1);
    assertThat(response.getImportedCount()).isEqualTo(1);
    assertThat(response.getUpdatedCount()).isEqualTo(0);
    assertThat(response.getChapters()).hasSize(1);
    assertThat(response.getChapters().get(0).getCode()).isEqualTo("CH1");
  }

  @Test
  @DisplayName("Import upsert chương đã tồn tại theo code, giữ nguyên ID và cột tùy chọn bị bỏ qua")
  void importChapters_upsertPreservesIdAndOmittedOptionalColumns() {
    Clo clo1 = Clo.builder().id(CLO1_ID).syllabusId(SYLLABUS_ID).code("CLO1").bloomLevel(2).build();
    SyllabusChapter existing =
        SyllabusChapter.builder()
            .id(CHAPTER_ID)
            .syllabusId(SYLLABUS_ID)
            .code("CH1")
            .title("Tên cũ")
            .description("Mô tả cũ")
            .cloIds(List.of(CLO1_ID))
            .build();
    SyllabusChapter created =
        SyllabusChapter.builder()
            .id(CHAPTER_2_ID)
            .syllabusId(SYLLABUS_ID)
            .code("CH2")
            .title("Chương 2")
            .cloIds(List.of())
            .build();

    when(syllabusRepository.findById(SYLLABUS_ID)).thenReturn(Optional.of(activeSyllabus()));
    when(cloRepository.findBySyllabusIdOrderByCodeAsc(SYLLABUS_ID)).thenReturn(List.of(clo1));
    when(cloRepository.findAllById(any())).thenReturn(List.of(clo1));
    when(chapterRepository.findBySyllabusIdOrderByCodeAsc(SYLLABUS_ID))
        .thenReturn(List.of(existing), List.of(existing, created));
    when(chapterRepository.saveAll(anyList())).thenAnswer(inv -> inv.getArgument(0));

    String csv = "code,title\nch1,Tên mới\nCH2,Chương 2\n";
    SyllabusChapterImportResponse response =
        service.importChapters(SYLLABUS_ID, csvFile("chapters.csv", csv));

    assertThat(response.getImportedCount()).isEqualTo(1);
    assertThat(response.getUpdatedCount()).isEqualTo(1);
    assertThat(existing.getId()).isEqualTo(CHAPTER_ID);
    assertThat(existing.getTitle()).isEqualTo("Tên mới");
    assertThat(existing.getDescription()).isEqualTo("Mô tả cũ");
    assertThat(existing.getCloIds()).containsExactly(CLO1_ID);
    assertThat(response.getWarnings()).hasSize(1).first().asString().contains("CH2");
  }

  @Test
  @DisplayName("Từ chối tệp .xls cũ với hướng dẫn chuyển sang .xlsx hoặc .csv")
  void importChapters_legacyXlsRejected() {
    when(syllabusRepository.findById(SYLLABUS_ID)).thenReturn(Optional.of(activeSyllabus()));

    assertThatThrownBy(() -> service.importChapters(SYLLABUS_ID, csvFile("chapters.xls", "a,b\n")))
        .isInstanceOf(AppException.class)
        .hasMessageContaining(".xls");
  }

  @Test
  @DisplayName("Từ chối tệp rỗng hoặc chỉ có dòng tiêu đề")
  void importChapters_emptyOrHeaderOnlyRejected() {
    when(syllabusRepository.findById(SYLLABUS_ID)).thenReturn(Optional.of(activeSyllabus()));

    assertThatThrownBy(() -> service.importChapters(SYLLABUS_ID, csvFile("empty.csv", "")))
        .isInstanceOf(BusinessRuleViolationException.class);
    assertThatThrownBy(
            () -> service.importChapters(SYLLABUS_ID, csvFile("header.csv", "code,title\n")))
        .isInstanceOf(BusinessRuleViolationException.class)
        .hasMessageContaining("ít nhất 1 dòng dữ liệu");
  }

  @Test
  @DisplayName("Từ chối tệp thiếu cột bắt buộc code hoặc title")
  void importChapters_missingRequiredColumnRejected() {
    when(syllabusRepository.findById(SYLLABUS_ID)).thenReturn(Optional.of(activeSyllabus()));

    assertThatThrownBy(
            () ->
                service.importChapters(SYLLABUS_ID, csvFile("chapters.csv", "code,desc\nCH1,x\n")))
        .isInstanceOf(BusinessRuleViolationException.class)
        .hasMessageContaining("title");
  }

  @Test
  @DisplayName("Từ chối dữ liệu dòng không hợp lệ: mã sai regex, tên trống, tên/mô tả vượt độ dài")
  void importChapters_invalidRowFieldsRejectedWithoutSaving() {
    when(syllabusRepository.findById(SYLLABUS_ID)).thenReturn(Optional.of(activeSyllabus()));
    when(chapterRepository.findBySyllabusIdOrderByCodeAsc(SYLLABUS_ID)).thenReturn(List.of());
    when(cloRepository.findBySyllabusIdOrderByCodeAsc(SYLLABUS_ID)).thenReturn(List.of());

    assertThatThrownBy(
            () ->
                service.importChapters(
                    SYLLABUS_ID, csvFile("bad.csv", "code,title\nCH 1,Chương 1\n")))
        .isInstanceOf(BusinessRuleViolationException.class)
        .hasMessageContaining("mã chương không hợp lệ");

    assertThatThrownBy(
            () -> service.importChapters(SYLLABUS_ID, csvFile("bad.csv", "code,title\nCH1,   \n")))
        .isInstanceOf(BusinessRuleViolationException.class)
        .hasMessageContaining("tên chương không được để trống");

    String longTitle = "A".repeat(256);
    assertThatThrownBy(
            () ->
                service.importChapters(
                    SYLLABUS_ID, csvFile("bad.csv", "code,title\nCH1," + longTitle + "\n")))
        .isInstanceOf(BusinessRuleViolationException.class)
        .hasMessageContaining("tối đa 255");

    String longDesc = "D".repeat(1001);
    assertThatThrownBy(
            () ->
                service.importChapters(
                    SYLLABUS_ID,
                    csvFile("bad.csv", "code,title,description\nCH1,OK," + longDesc + "\n")))
        .isInstanceOf(BusinessRuleViolationException.class)
        .hasMessageContaining("tối đa 1000");

    verify(chapterRepository, never()).saveAll(anyList());
  }

  @Test
  @DisplayName("Trùng mã chương trong cùng tệp -> từ chối toàn bộ, không lưu nửa chừng")
  void importChapters_duplicateCodeInFile_allOrNothing() {
    when(syllabusRepository.findById(SYLLABUS_ID)).thenReturn(Optional.of(activeSyllabus()));
    when(chapterRepository.findBySyllabusIdOrderByCodeAsc(SYLLABUS_ID)).thenReturn(List.of());
    when(cloRepository.findBySyllabusIdOrderByCodeAsc(SYLLABUS_ID)).thenReturn(List.of());

    String csv = "code,title\nCH1,Chương 1\nch1,Chương 1 lặp\n";
    assertThatThrownBy(() -> service.importChapters(SYLLABUS_ID, csvFile("dup.csv", csv)))
        .isInstanceOf(BusinessRuleViolationException.class)
        .hasMessageContaining("bị trùng trong tệp");

    verify(chapterRepository, never()).saveAll(anyList());
  }

  @Test
  @DisplayName(
      "CLO không thuộc đề cương trong tệp -> từ chối toàn bộ, không lưu dòng hợp lệ trước đó")
  void importChapters_unknownCloCode_allOrNothing() {
    Clo clo1 = Clo.builder().id(CLO1_ID).syllabusId(SYLLABUS_ID).code("CLO1").build();
    when(syllabusRepository.findById(SYLLABUS_ID)).thenReturn(Optional.of(activeSyllabus()));
    when(chapterRepository.findBySyllabusIdOrderByCodeAsc(SYLLABUS_ID)).thenReturn(List.of());
    when(cloRepository.findBySyllabusIdOrderByCodeAsc(SYLLABUS_ID)).thenReturn(List.of(clo1));

    String csv = "code,title,cloCodes\nCH1,Chương 1,CLO1\nCH2,Chương 2,CLO99\n";
    assertThatThrownBy(() -> service.importChapters(SYLLABUS_ID, csvFile("bad-clo.csv", csv)))
        .isInstanceOf(BusinessRuleViolationException.class)
        .hasMessageContaining("CLO99");

    verify(chapterRepository, never()).saveAll(anyList());
  }

  @Test
  @DisplayName("Đề cương ARCHIVED hoặc không tồn tại bị chặn import chương")
  void importChapters_archivedOrMissingSyllabus_rejected() {
    Syllabus archived = Syllabus.builder().id(SYLLABUS_ID).status(SyllabusStatus.ARCHIVED).build();
    when(syllabusRepository.findById(SYLLABUS_ID)).thenReturn(Optional.of(archived));

    assertThatThrownBy(
            () ->
                service.importChapters(
                    SYLLABUS_ID, csvFile("chapters.csv", "code,title\nCH1,Chương 1\n")))
        .isInstanceOf(BusinessRuleViolationException.class)
        .hasMessageContaining("ARCHIVED");

    when(syllabusRepository.findById(OTHER_SYLLABUS_ID)).thenReturn(Optional.empty());
    assertThatThrownBy(
            () ->
                service.importChapters(
                    OTHER_SYLLABUS_ID, csvFile("chapters.csv", "code,title\nCH1,Chương 1\n")))
        .isInstanceOf(ResourceNotFoundException.class);
  }

  @Test
  @DisplayName("Cập nhật chương và xóa chương không bị tham chiếu thành công")
  void updateAndDeleteChapter_success() {
    SyllabusChapter existing =
        SyllabusChapter.builder()
            .id(CHAPTER_ID)
            .syllabusId(SYLLABUS_ID)
            .code("CH1")
            .title("Cũ")
            .cloIds(List.of())
            .build();
    when(syllabusRepository.findById(SYLLABUS_ID)).thenReturn(Optional.of(activeSyllabus()));
    when(chapterRepository.findById(CHAPTER_ID)).thenReturn(Optional.of(existing));
    when(chapterRepository.existsBySyllabusIdAndCode(SYLLABUS_ID, "CH1B")).thenReturn(false);
    when(chapterRepository.save(any(SyllabusChapter.class))).thenAnswer(inv -> inv.getArgument(0));
    when(assessmentRepository.existsByChapterIdsContaining(CHAPTER_ID)).thenReturn(false);

    SyllabusChapterResponse updated =
        service.updateChapter(
            SYLLABUS_ID,
            CHAPTER_ID,
            SyllabusChapterRequest.builder().code("CH1B").title("Mới").cloIds(List.of()).build());
    assertThat(updated.getCode()).isEqualTo("CH1B");

    service.deleteChapter(SYLLABUS_ID, CHAPTER_ID);
    verify(chapterRepository).delete(existing);
  }

  @Test
  @DisplayName(
      "Cập nhật chương: trùng mã -> 409, CLO thuộc đề cương khác -> 422, đề cương ARCHIVED -> 422")
  void updateChapter_validationAndConflictCases() {
    SyllabusChapter existing =
        SyllabusChapter.builder()
            .id(CHAPTER_ID)
            .syllabusId(SYLLABUS_ID)
            .code("CH1")
            .title("Chương 1")
            .cloIds(List.of())
            .build();
    when(syllabusRepository.findById(SYLLABUS_ID)).thenReturn(Optional.of(activeSyllabus()));
    when(chapterRepository.findById(CHAPTER_ID)).thenReturn(Optional.of(existing));
    when(chapterRepository.existsBySyllabusIdAndCode(SYLLABUS_ID, "CH2")).thenReturn(true);

    assertThatThrownBy(
            () ->
                service.updateChapter(
                    SYLLABUS_ID,
                    CHAPTER_ID,
                    SyllabusChapterRequest.builder().code("CH2").title("Chương 2").build()))
        .isInstanceOf(AppException.class)
        .hasMessageContaining("CH2");

    when(cloRepository.findAllById(any()))
        .thenReturn(
            List.of(Clo.builder().id(CLO1_ID).syllabusId(OTHER_SYLLABUS_ID).code("CLO1").build()));
    assertThatThrownBy(
            () ->
                service.updateChapter(
                    SYLLABUS_ID,
                    CHAPTER_ID,
                    SyllabusChapterRequest.builder()
                        .code("CH1")
                        .title("Chương 1")
                        .cloIds(List.of(CLO1_ID))
                        .build()))
        .isInstanceOf(BusinessRuleViolationException.class)
        .hasMessageContaining("không thuộc đề cương");

    Syllabus archived = Syllabus.builder().id(SYLLABUS_ID).status(SyllabusStatus.ARCHIVED).build();
    when(syllabusRepository.findById(SYLLABUS_ID)).thenReturn(Optional.of(archived));
    assertThatThrownBy(
            () ->
                service.updateChapter(
                    SYLLABUS_ID,
                    CHAPTER_ID,
                    SyllabusChapterRequest.builder().code("CH1").title("Chương 1").build()))
        .isInstanceOf(BusinessRuleViolationException.class)
        .hasMessageContaining("ARCHIVED");
  }

  @Test
  @DisplayName("Không cho xóa chương đang được bài đánh giá tham chiếu -> 409")
  void deleteReferencedChapter_throwsConflict() {
    SyllabusChapter existing =
        SyllabusChapter.builder()
            .id(CHAPTER_ID)
            .syllabusId(SYLLABUS_ID)
            .code("CH1")
            .title("Chương 1")
            .build();
    when(syllabusRepository.findById(SYLLABUS_ID)).thenReturn(Optional.of(activeSyllabus()));
    when(chapterRepository.findById(CHAPTER_ID)).thenReturn(Optional.of(existing));
    when(assessmentRepository.existsByChapterIdsContaining(CHAPTER_ID)).thenReturn(true);

    assertThatThrownBy(() -> service.deleteChapter(SYLLABUS_ID, CHAPTER_ID))
        .isInstanceOf(AppException.class)
        .hasMessageContaining("đang được bài đánh giá tham chiếu");
  }

  @Test
  @DisplayName("Lấy danh sách chương cho đề cương không tồn tại -> 404")
  void getChapters_missingSyllabus_throwsNotFound() {
    when(syllabusRepository.findById(SYLLABUS_ID)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> service.getChapters(SYLLABUS_ID))
        .isInstanceOf(ResourceNotFoundException.class);
  }
}
