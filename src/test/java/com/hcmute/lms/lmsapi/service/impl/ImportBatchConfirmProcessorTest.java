package com.hcmute.lms.lmsapi.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.hcmute.lms.lmsapi.document.Assessment;
import com.hcmute.lms.lmsapi.document.AssessmentItem;
import com.hcmute.lms.lmsapi.document.AuditEntity;
import com.hcmute.lms.lmsapi.document.Clo;
import com.hcmute.lms.lmsapi.document.CourseSection;
import com.hcmute.lms.lmsapi.document.ImportBatch;
import com.hcmute.lms.lmsapi.document.ImportStats;
import com.hcmute.lms.lmsapi.document.Score;
import com.hcmute.lms.lmsapi.document.Student;
import com.hcmute.lms.lmsapi.document.User;
import com.hcmute.lms.lmsapi.dto.auth.UserPrincipal;
import com.hcmute.lms.lmsapi.dto.score.ImportBatchResponse;
import com.hcmute.lms.lmsapi.enums.AssessmentStatus;
import com.hcmute.lms.lmsapi.enums.AuditAction;
import com.hcmute.lms.lmsapi.enums.ImportBatchStatus;
import com.hcmute.lms.lmsapi.enums.ReimportPolicy;
import com.hcmute.lms.lmsapi.enums.Role;
import com.hcmute.lms.lmsapi.mapper.ImportBatchMapper;
import com.hcmute.lms.lmsapi.repository.AssessmentRepository;
import com.hcmute.lms.lmsapi.repository.CloRepository;
import com.hcmute.lms.lmsapi.repository.ImportBatchRepository;
import com.hcmute.lms.lmsapi.repository.ScoreRepository;
import com.hcmute.lms.lmsapi.repository.StudentRepository;
import com.hcmute.lms.lmsapi.repository.UserRepository;
import com.hcmute.lms.lmsapi.service.AuditService;
import java.util.List;
import java.util.Map;
import java.util.Set;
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
@DisplayName("ImportBatchConfirmProcessor: làm giàu thông tin dễ đọc cho audit SCORE_UPDATE")
class ImportBatchConfirmProcessorTest {

  @Mock private ImportBatchRepository batchRepository;
  @Mock private ScoreRepository scoreRepository;
  @Mock private AssessmentRepository assessmentRepository;
  @Mock private StudentRepository studentRepository;
  @Mock private CloRepository cloRepository;
  @Mock private UserRepository userRepository;
  @Mock private ImportBatchMapper batchMapper;
  @Mock private AuditService auditService;
  @Mock private AssessmentAttainmentProcessor attainmentProcessor;
  @Mock private MongoTemplate mongoTemplate;

  private ImportBatchConfirmProcessor processor;

  private String batchId;
  private String sectionId;
  private String assessmentId;
  private String studentId;
  private String item1Id;
  private String item2Id;
  private String clo1Id;
  private String clo2Id;
  private String oldUserId;
  private String actorId;

  @BeforeEach
  void setUp() {
    processor =
        new ImportBatchConfirmProcessor(
            batchRepository,
            scoreRepository,
            assessmentRepository,
            studentRepository,
            cloRepository,
            userRepository,
            batchMapper,
            auditService,
            attainmentProcessor,
            mongoTemplate);
    batchId = new ObjectId().toHexString();
    sectionId = new ObjectId().toHexString();
    assessmentId = new ObjectId().toHexString();
    studentId = new ObjectId().toHexString();
    item1Id = new ObjectId().toHexString();
    item2Id = new ObjectId().toHexString();
    clo1Id = new ObjectId().toHexString();
    clo2Id = new ObjectId().toHexString();
    oldUserId = new ObjectId().toHexString();
    actorId = new ObjectId().toHexString();
  }

  private ImportBatch validatedBatch() {
    return ImportBatch.builder()
        .id(batchId)
        .sectionId(sectionId)
        .assessmentId(assessmentId)
        .fileName("phuc-khao-gk.xlsx")
        .status(ImportBatchStatus.VALIDATED)
        .build();
  }

  private CourseSection section() {
    return CourseSection.builder().id(sectionId).code("CS101-01").build();
  }

  private Assessment assessment() {
    return Assessment.builder()
        .id(assessmentId)
        .code("GK")
        .name("Giữa kỳ")
        .status(AssessmentStatus.SCORE_ENTERED)
        .items(
            List.of(
                AssessmentItem.builder().id(item1Id).code("Q1").build(),
                AssessmentItem.builder().id(item2Id).code("Q2").build()))
        .build();
  }

  private UserPrincipal actor() {
    return UserPrincipal.builder()
        .id(actorId)
        .username("gv_moi")
        .roles(List.of(Role.LECTURER))
        .build();
  }

  @Test
  @DisplayName(
      "OVERWRITE: chỉ đưa dòng thực sự đổi điểm vào changes[] và đính kèm mã/tên dễ đọc cho UI")
  @SuppressWarnings("unchecked")
  void confirmOverwrite_recordsOnlyModifiedChangesWithHumanReadableFields() {
    ImportBatch batch = validatedBatch();
    Score existingChanged =
        Score.builder()
            .id(new ObjectId().toHexString())
            .sectionId(sectionId)
            .assessmentId(assessmentId)
            .studentId(studentId)
            .itemId(item1Id)
            .cloId(clo1Id)
            .rawScore(3.0)
            .maxScore(5.0)
            .updatedBy(oldUserId)
            .build();
    Score existingUnchanged =
        Score.builder()
            .id(new ObjectId().toHexString())
            .sectionId(sectionId)
            .assessmentId(assessmentId)
            .studentId(studentId)
            .itemId(item2Id)
            .cloId(clo2Id)
            .rawScore(4.0)
            .maxScore(5.0)
            .updatedBy(oldUserId)
            .build();

    ScoreRowValidator.Result result =
        new ScoreRowValidator.Result(
            2,
            0,
            List.of(),
            List.of(
                new ScoreRowValidator.Draft(2, studentId, item1Id, clo1Id, 4.5, 5.0),
                new ScoreRowValidator.Draft(3, studentId, item2Id, clo2Id, 4.0, 5.0),
                new ScoreRowValidator.Draft(
                    4, new ObjectId().toHexString(), item1Id, clo1Id, 2.0, 5.0)));

    when(scoreRepository.findBySectionIdAndAssessmentId(sectionId, assessmentId))
        .thenReturn(List.of(existingChanged, existingUnchanged));
    when(batchRepository.save(any(ImportBatch.class))).thenAnswer(i -> i.getArgument(0));
    when(batchMapper.toResponse(any(ImportBatch.class)))
        .thenReturn(ImportBatchResponse.builder().id(batchId).build());
    when(studentRepository.findAllById(Set.of(studentId)))
        .thenReturn(
            List.of(
                Student.builder()
                    .id(studentId)
                    .studentCode("22110123")
                    .fullName("Nguyễn Văn A")
                    .build()));
    when(cloRepository.findAllById(Set.of(clo1Id)))
        .thenReturn(List.of(Clo.builder().id(clo1Id).code("CLO1").build()));
    when(userRepository.findAllById(any()))
        .thenReturn(
            List.of(
                User.builder().id(oldUserId).username("gv_cu").fullName("Trần Văn Cũ").build(),
                User.builder().id(actorId).username("gv_moi").fullName("Lê Thị Mới").build()));

    processor.confirm(
        batch,
        section(),
        assessment(),
        ReimportPolicy.OVERWRITE,
        "Phúc khảo",
        result,
        ImportStats.builder().totalRows(2).validRows(2).errorRows(0).scoreCount(3).build(),
        actor());

    ArgumentCaptor<Map<String, Object>> beforeCap = ArgumentCaptor.forClass(Map.class);
    ArgumentCaptor<Map<String, Object>> afterCap = ArgumentCaptor.forClass(Map.class);
    verify(auditService)
        .record(
            eq(AuditAction.SCORE_UPDATE),
            any(AuditEntity.class),
            beforeCap.capture(),
            afterCap.capture(),
            eq("Phúc khảo"),
            eq(actorId),
            eq(null));

    Map<String, Object> before = beforeCap.getValue();
    Map<String, Object> after = afterCap.getValue();
    assertThat(before)
        .containsEntry("sectionCode", "CS101-01")
        .containsEntry("assessmentCode", "GK")
        .containsEntry("assessmentName", "Giữa kỳ")
        .containsEntry("fileName", "phuc-khao-gk.xlsx")
        .containsEntry("overwrittenCount", 2)
        .containsEntry("changedCount", 1);
    assertThat(after).containsEntry("insertedCount", 1).containsEntry("changedCount", 1);

    List<Map<String, Object>> beforeChanges = (List<Map<String, Object>>) before.get("changes");
    List<Map<String, Object>> afterChanges = (List<Map<String, Object>>) after.get("changes");
    assertThat(beforeChanges).hasSize(1);
    assertThat(afterChanges).hasSize(1);

    assertThat(beforeChanges.get(0))
        .containsEntry("studentCode", "22110123")
        .containsEntry("studentName", "Nguyễn Văn A")
        .containsEntry("itemCode", "Q1")
        .containsEntry("cloCode", "CLO1")
        .containsEntry("rawScore", 3.0)
        .containsEntry("maxScore", 5.0)
        .containsEntry("updatedByName", "Trần Văn Cũ")
        .containsEntry("scoreId", existingChanged.getId());

    assertThat(afterChanges.get(0))
        .containsEntry("studentCode", "22110123")
        .containsEntry("studentName", "Nguyễn Văn A")
        .containsEntry("itemCode", "Q1")
        .containsEntry("cloCode", "CLO1")
        .containsEntry("rawScore", 4.5)
        .containsEntry("maxScore", 5.0)
        .containsEntry("updatedByName", "Lê Thị Mới");
  }

  @Test
  @DisplayName(
      "OVERWRITE nhưng không có ô nào đổi điểm: changes rỗng và không truy vấn thêm Student/Clo/User")
  @SuppressWarnings("unchecked")
  void confirmOverwrite_whenNoScoreModified_skipsLookupAndLeavesChangesEmpty() {
    ImportBatch batch = validatedBatch();
    Score existingUnchanged =
        Score.builder()
            .id(new ObjectId().toHexString())
            .sectionId(sectionId)
            .assessmentId(assessmentId)
            .studentId(studentId)
            .itemId(item1Id)
            .cloId(clo1Id)
            .rawScore(3.0)
            .maxScore(5.0)
            .updatedBy(oldUserId)
            .build();
    ScoreRowValidator.Result result =
        new ScoreRowValidator.Result(
            1,
            0,
            List.of(),
            List.of(new ScoreRowValidator.Draft(2, studentId, item1Id, clo1Id, 3.0, 5.0)));

    when(scoreRepository.findBySectionIdAndAssessmentId(sectionId, assessmentId))
        .thenReturn(List.of(existingUnchanged));
    when(batchRepository.save(any(ImportBatch.class))).thenAnswer(i -> i.getArgument(0));
    when(batchMapper.toResponse(any(ImportBatch.class)))
        .thenReturn(ImportBatchResponse.builder().id(batchId).build());

    processor.confirm(
        batch,
        section(),
        assessment(),
        ReimportPolicy.OVERWRITE,
        "Nhập lại file",
        result,
        ImportStats.builder().totalRows(1).validRows(1).errorRows(0).scoreCount(1).build(),
        actor());

    ArgumentCaptor<Map<String, Object>> beforeCap = ArgumentCaptor.forClass(Map.class);
    verify(auditService)
        .record(
            eq(AuditAction.SCORE_UPDATE),
            any(AuditEntity.class),
            beforeCap.capture(),
            any(),
            eq("Nhập lại file"),
            eq(actorId),
            eq(null));
    assertThat(beforeCap.getValue())
        .containsEntry("overwrittenCount", 1)
        .containsEntry("changedCount", 0);
    assertThat((List<Map<String, Object>>) beforeCap.getValue().get("changes")).isEmpty();
    verify(attainmentProcessor).recalculateAndSave(eq(section()), any(Assessment.class), any());
    verifyNoInteractions(studentRepository, cloRepository, userRepository);
  }
}
