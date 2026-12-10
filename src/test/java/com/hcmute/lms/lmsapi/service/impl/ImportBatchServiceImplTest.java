package com.hcmute.lms.lmsapi.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.hcmute.lms.lmsapi.document.Assessment;
import com.hcmute.lms.lmsapi.document.AssessmentItem;
import com.hcmute.lms.lmsapi.document.CourseSection;
import com.hcmute.lms.lmsapi.document.ImportBatch;
import com.hcmute.lms.lmsapi.document.ImportColumnMapping;
import com.hcmute.lms.lmsapi.document.OutcomeMapping;
import com.hcmute.lms.lmsapi.document.Term;
import com.hcmute.lms.lmsapi.dto.ImportBatchCreateRequest;
import com.hcmute.lms.lmsapi.dto.ImportColumnMappingDto;
import com.hcmute.lms.lmsapi.dto.UserPrincipal;
import com.hcmute.lms.lmsapi.enums.AssessmentScope;
import com.hcmute.lms.lmsapi.enums.AssessmentStatus;
import com.hcmute.lms.lmsapi.enums.ImportBatchStatus;
import com.hcmute.lms.lmsapi.enums.ReimportPolicy;
import com.hcmute.lms.lmsapi.enums.SectionStatus;
import com.hcmute.lms.lmsapi.enums.TermStatus;
import com.hcmute.lms.lmsapi.exception.AppException;
import com.hcmute.lms.lmsapi.mapper.ImportBatchMapper;
import com.hcmute.lms.lmsapi.repository.AssessmentRepository;
import com.hcmute.lms.lmsapi.repository.CourseSectionRepository;
import com.hcmute.lms.lmsapi.repository.EnrollmentRepository;
import com.hcmute.lms.lmsapi.repository.ImportBatchRepository;
import com.hcmute.lms.lmsapi.repository.ImportRowErrorRepository;
import com.hcmute.lms.lmsapi.repository.ProgramCourseRepository;
import com.hcmute.lms.lmsapi.repository.ProgramVersionRepository;
import com.hcmute.lms.lmsapi.repository.ScoreRepository;
import com.hcmute.lms.lmsapi.repository.StudentRepository;
import com.hcmute.lms.lmsapi.repository.SyllabusRepository;
import com.hcmute.lms.lmsapi.repository.TermRepository;
import com.hcmute.lms.lmsapi.repository.UserRepository;
import com.hcmute.lms.lmsapi.service.AuditService;
import com.hcmute.lms.lmsapi.service.ImportFileStorage;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;
import org.bson.types.ObjectId;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.mongodb.core.MongoTemplate;

@ExtendWith(MockitoExtension.class)
@DisplayName("F05b: ImportBatchServiceImpl unit tests")
class ImportBatchServiceImplTest {

  private static final byte[] CSV = "studentCode,Q1\nS1,4\n".getBytes(StandardCharsets.UTF_8);

  @Mock private CourseSectionRepository sectionRepository;
  @Mock private AssessmentRepository assessmentRepository;
  @Mock private TermRepository termRepository;
  @Mock private EnrollmentRepository enrollmentRepository;
  @Mock private StudentRepository studentRepository;
  @Mock private ImportBatchRepository batchRepository;
  @Mock private ImportRowErrorRepository rowErrorRepository;
  @Mock private ScoreRepository scoreRepository;
  @Mock private SyllabusRepository syllabusRepository;
  @Mock private ProgramCourseRepository programCourseRepository;
  @Mock private ProgramVersionRepository programVersionRepository;
  @Mock private AssessmentItemValidator assessmentItemValidator;
  @Mock private ImportFileStorage fileStorage;
  @Mock private ScoreRowValidator rowValidator;
  @Mock private ImportBatchMapper batchMapper;
  @Mock private AuditService auditService;
  @Mock private MongoTemplate mongoTemplate;
  @Mock private UserRepository userRepository;

  private ImportBatchServiceImpl service;
  private String sectionId;
  private String assessmentId;
  private String termId;
  private String itemId;
  private String cloId;
  private UserPrincipal actor;

  @BeforeEach
  void setUp() {
    ImportColumnMappingResolver columnMappingResolver =
        new ImportColumnMappingResolver(batchRepository, assessmentItemValidator);
    ImportBatchConfirmProcessor confirmProcessor =
        new ImportBatchConfirmProcessor(
            batchRepository,
            scoreRepository,
            assessmentRepository,
            batchMapper,
            auditService,
            mongoTemplate);
    service =
        new ImportBatchServiceImpl(
            sectionRepository,
            assessmentRepository,
            termRepository,
            enrollmentRepository,
            studentRepository,
            batchRepository,
            rowErrorRepository,
            scoreRepository,
            syllabusRepository,
            programCourseRepository,
            programVersionRepository,
            fileStorage,
            rowValidator,
            batchMapper,
            auditService,
            columnMappingResolver,
            confirmProcessor,
            userRepository);
    sectionId = new ObjectId().toHexString();
    assessmentId = new ObjectId().toHexString();
    termId = new ObjectId().toHexString();
    itemId = new ObjectId().toHexString();
    cloId = new ObjectId().toHexString();
    actor = UserPrincipal.builder().id(new ObjectId().toHexString()).username("giangvien").build();
  }

  private void stubOpenSectionAndAssessment() {
    when(sectionRepository.findById(sectionId))
        .thenReturn(
            Optional.of(
                CourseSection.builder()
                    .id(sectionId)
                    .code("CS101-01")
                    .termId(termId)
                    .status(SectionStatus.OPEN)
                    .build()));
    when(termRepository.findById(termId))
        .thenReturn(
            Optional.of(Term.builder().id(termId).code("HK1").status(TermStatus.OPEN).build()));
    when(assessmentRepository.findById(assessmentId))
        .thenReturn(
            Optional.of(
                Assessment.builder()
                    .id(assessmentId)
                    .sectionId(sectionId)
                    .code("GK")
                    .scope(AssessmentScope.SECTION)
                    .status(AssessmentStatus.LOCKED)
                    .items(
                        List.of(
                            AssessmentItem.builder()
                                .id(itemId)
                                .code("Q1")
                                .outcomeMappings(
                                    List.of(
                                        OutcomeMapping.builder()
                                            .cloId(cloId)
                                            .maxScore(4.0)
                                            .build()))
                                .build()))
                    .build()));
  }

  private ImportBatchCreateRequest request() {
    return ImportBatchCreateRequest.builder()
        .reimportPolicy(ReimportPolicy.REJECT_ON_CONFLICT)
        .columnMapping(
            ImportColumnMappingDto.builder()
                .studentColumn("studentCode")
                .items(
                    List.of(
                        ImportColumnMappingDto.Entry.builder()
                            .column("Q1")
                            .itemId(itemId)
                            .cloId(cloId)
                            .build()))
                .build())
        .build();
  }

  @Test
  @DisplayName("US-21 (ADR 0013): ghi lô thất bại thì tệp vừa lưu bị xóa và lỗi được ném lại")
  void createBatchDeletesStoredFileWhenSavingTheBatchFails() {
    stubOpenSectionAndAssessment();
    when(fileStorage.save(anyString(), any(), anyString())).thenReturn("ref.csv");
    when(batchRepository.save(any())).thenThrow(new IllegalStateException("DỮ LIỆU THỬ NGHIỆM"));

    assertThatThrownBy(
            () -> service.createBatch(sectionId, assessmentId, "a.csv", CSV, request(), actor))
        .isInstanceOf(IllegalStateException.class);

    verify(fileStorage).delete("ref.csv");
  }

  @Test
  @DisplayName("US-21: tên tệp người dùng gửi được làm sạch")
  void fileNameIsSanitised() {
    stubOpenSectionAndAssessment();
    when(fileStorage.save(anyString(), any(), anyString())).thenReturn("ref.csv");
    when(batchRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

    for (String raw :
        new String[] {"C:\\Users\\gv\\diem.csv", "../../etc/diem.csv", null, "  ", "dir/"}) {
      service.createBatch(sectionId, assessmentId, raw, CSV, request(), actor);
    }

    ArgumentCaptor<ImportBatch> saved = ArgumentCaptor.forClass(ImportBatch.class);
    verify(batchRepository, org.mockito.Mockito.times(5)).save(saved.capture());
    assertThat(saved.getAllValues())
        .extracting(ImportBatch::getFileName)
        .containsExactly("diem.csv", "diem.csv", "scores.csv", "scores.csv", "scores.csv");
    assertThat(saved.getValue().getStatus()).isEqualTo(ImportBatchStatus.UPLOADED);
    assertThat(saved.getValue().getUploadedBy()).isEqualTo(actor.getId());
  }

  @Test
  @DisplayName("US-22: tệp gốc đã lưu bị đổi (checksum lệch) -> lỗi 500")
  void validateDetectsTamperedStoredFile() {
    stubOpenSectionAndAssessment();
    ImportBatch batch =
        ImportBatch.builder()
            .id(new ObjectId().toHexString())
            .sectionId(sectionId)
            .assessmentId(assessmentId)
            .fileRef("ref.csv")
            .fileChecksum("0".repeat(64))
            .status(ImportBatchStatus.UPLOADED)
            .columnMapping(
                ImportColumnMapping.builder()
                    .studentColumn("studentCode")
                    .items(
                        List.of(
                            ImportColumnMapping.Entry.builder()
                                .column("Q1")
                                .itemId(itemId)
                                .cloId(cloId)
                                .build()))
                    .build())
            .build();
    when(batchRepository.findById(batch.getId())).thenReturn(Optional.of(batch));
    when(fileStorage.load("ref.csv")).thenReturn(CSV);

    assertThatThrownBy(() -> service.validateBatch(batch.getId(), actor))
        .isInstanceOfSatisfying(
            AppException.class,
            ex -> {
              assertThat(ex.getHttpStatus().value()).isEqualTo(500);
              assertThat(ex.getMessage()).contains("checksum");
            });

    verify(rowErrorRepository, never()).deleteByBatchId(anyString());
  }

  private static byte[] xlsxScores() {
    try (org.apache.poi.xssf.usermodel.XSSFWorkbook wb =
            new org.apache.poi.xssf.usermodel.XSSFWorkbook();
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream()) {
      org.apache.poi.ss.usermodel.Sheet sheet = wb.createSheet("Diem");
      sheet.createRow(0).createCell(0).setCellValue("studentCode");
      sheet.getRow(0).createCell(1).setCellValue("Q1");
      sheet.createRow(1).createCell(0).setCellValue("S1");
      sheet.getRow(1).createCell(1).setCellValue(4);
      wb.write(out);
      return out.toByteArray();
    } catch (java.io.IOException ex) {
      throw new IllegalStateException(ex);
    }
  }

  @Test
  @DisplayName(
      "ADR 0015: tải lên .xlsx -> nguồn EXCEL, lưu tệp gốc đuôi .xlsx, checksum tính trên tệp gốc")
  void createBatchAcceptsXlsx() {
    stubOpenSectionAndAssessment();
    byte[] xlsx = xlsxScores();
    when(fileStorage.save(anyString(), any(), anyString())).thenReturn("ref.xlsx");
    when(batchRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

    service.createBatch(sectionId, assessmentId, "diem.xlsx", xlsx, request(), actor);

    verify(fileStorage)
        .save(
            anyString(),
            org.mockito.ArgumentMatchers.eq(xlsx),
            org.mockito.ArgumentMatchers.eq(".xlsx"));
    ArgumentCaptor<ImportBatch> saved = ArgumentCaptor.forClass(ImportBatch.class);
    verify(batchRepository).save(saved.capture());
    assertThat(saved.getValue().getSourceSystem())
        .isEqualTo(com.hcmute.lms.lmsapi.enums.ImportSourceSystem.EXCEL);
    assertThat(saved.getValue().getFileName()).isEqualTo("diem.xlsx");
    assertThat(saved.getValue().getFileChecksum())
        .isEqualTo(com.hcmute.lms.lmsapi.util.ChecksumUtils.sha256Hex(xlsx));
  }

  @Test
  @DisplayName("ADR 0015: nguồn EXCEL mà tệp là .csv -> bị từ chối, không lưu gì")
  void createBatchRejectsExcelSourceWithCsvFile() {
    stubOpenSectionAndAssessment();
    ImportBatchCreateRequest excel = request();
    excel.setSourceSystem(com.hcmute.lms.lmsapi.enums.ImportSourceSystem.EXCEL);

    assertThatThrownBy(
            () -> service.createBatch(sectionId, assessmentId, "diem.csv", CSV, excel, actor))
        .isInstanceOf(com.hcmute.lms.lmsapi.exception.BusinessRuleViolationException.class)
        .hasMessageContaining(".xlsx");

    verify(fileStorage, never()).save(anyString(), any(), anyString());
  }

  @Test
  @DisplayName("ADR 0015: kiểm tra lô đọc lại tệp .xlsx đã lưu và đưa đúng bảng cho bộ kiểm tra")
  void validateBatchReadsStoredXlsx() {
    stubOpenSectionAndAssessment();
    byte[] xlsx = xlsxScores();
    ImportBatch batch =
        ImportBatch.builder()
            .id(new ObjectId().toHexString())
            .sectionId(sectionId)
            .assessmentId(assessmentId)
            .fileRef("ref.xlsx")
            .fileChecksum(com.hcmute.lms.lmsapi.util.ChecksumUtils.sha256Hex(xlsx))
            .status(ImportBatchStatus.UPLOADED)
            .columnMapping(
                ImportColumnMapping.builder()
                    .studentColumn("studentCode")
                    .items(
                        List.of(
                            ImportColumnMapping.Entry.builder()
                                .column("Q1")
                                .itemId(itemId)
                                .cloId(cloId)
                                .build()))
                    .build())
            .build();
    when(batchRepository.findById(batch.getId())).thenReturn(Optional.of(batch));
    when(batchRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
    when(fileStorage.load("ref.xlsx")).thenReturn(xlsx);
    ArgumentCaptor<com.hcmute.lms.lmsapi.util.ScoreCsvParser.Table> table =
        ArgumentCaptor.forClass(com.hcmute.lms.lmsapi.util.ScoreCsvParser.Table.class);
    when(rowValidator.validate(
            table.capture(), org.mockito.ArgumentMatchers.anyInt(), any(), any(), any(), any()))
        .thenReturn(new ScoreRowValidator.Result(1, 0, List.of(), List.of()));

    service.validateBatch(batch.getId(), actor);

    assertThat(table.getValue().headers()).containsExactly("studentCode", "Q1");
    assertThat(table.getValue().rows()).hasSize(1);
    assertThat(table.getValue().rows().get(0).lineNumber()).isEqualTo(2);
    assertThat(table.getValue().rows().get(0).cells()).containsExactly("S1", "4");
    assertThat(batch.getStatus()).isEqualTo(ImportBatchStatus.VALIDATED);
  }

  @Test
  @DisplayName("ADR 0015: xem trước trả tên cột và số dòng cho cả .csv và .xlsx giống nhau")
  void previewFileReadsCsvAndXlsx() {
    var fromCsv = service.previewFile("diem.csv", CSV);
    var fromXlsx = service.previewFile("diem.xlsx", xlsxScores());

    assertThat(fromCsv.headers()).containsExactly("studentCode", "Q1");
    assertThat(fromCsv.rowCount()).isEqualTo(1);
    assertThat(fromXlsx).isEqualTo(fromCsv);
  }

  @Test
  @DisplayName("ADR 0015: xem trước tệp .xlsx hỏng -> lỗi 400 dễ hiểu")
  void previewFileRejectsBrokenXlsx() {
    byte[] broken = {'P', 'K', 1, 2, 3};

    assertThatThrownBy(() -> service.previewFile("diem.xlsx", broken))
        .isInstanceOf(AppException.class)
        .hasMessageContaining(".xlsx");
  }

  @Test
  @DisplayName("#9: getBatch enrich uploadedByName/confirmedByName từ users (một lần findAllById)")
  void getBatch_enrichesUploaderAndConfirmerNames() {
    String batchId = new ObjectId().toHexString();
    String uploaderId = new ObjectId().toHexString();
    String confirmerId = new ObjectId().toHexString();
    ImportBatch batch =
        ImportBatch.builder()
            .id(batchId)
            .sectionId(sectionId)
            .assessmentId(assessmentId)
            .uploadedBy(uploaderId)
            .confirmedBy(confirmerId)
            .status(ImportBatchStatus.CONFIRMED)
            .build();
    when(batchRepository.findById(batchId)).thenReturn(Optional.of(batch));
    when(batchMapper.toResponse(batch))
        .thenReturn(
            com.hcmute.lms.lmsapi.dto.ImportBatchResponse.builder()
                .id(batchId)
                .uploadedBy(uploaderId)
                .confirmedBy(confirmerId)
                .build());
    when(userRepository.findAllById(any()))
        .thenReturn(
            List.of(
                com.hcmute.lms.lmsapi.document.User.builder()
                    .id(uploaderId)
                    .username("gv1")
                    .fullName("Giảng viên Một (DỮ LIỆU THỬ NGHIỆM)")
                    .build(),
                com.hcmute.lms.lmsapi.document.User.builder()
                    .id(confirmerId)
                    .username("gv2")
                    .fullName("Giảng viên Hai (DỮ LIỆU THỬ NGHIỆM)")
                    .build()));

    var response = service.getBatch(batchId);

    assertThat(response.getUploadedByName()).isEqualTo("Giảng viên Một (DỮ LIỆU THỬ NGHIỆM)");
    assertThat(response.getConfirmedByName()).isEqualTo("Giảng viên Hai (DỮ LIỆU THỬ NGHIỆM)");
  }
}
