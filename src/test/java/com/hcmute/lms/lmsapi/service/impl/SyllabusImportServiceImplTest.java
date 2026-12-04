package com.hcmute.lms.lmsapi.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.hcmute.lms.lmsapi.document.Clo;
import com.hcmute.lms.lmsapi.document.CloPiLink;
import com.hcmute.lms.lmsapi.document.Syllabus;
import com.hcmute.lms.lmsapi.dto.AssessmentScoreTemplate;
import com.hcmute.lms.lmsapi.dto.CloResponse;
import com.hcmute.lms.lmsapi.dto.SyllabusCsvImportResponse;
import com.hcmute.lms.lmsapi.enums.SyllabusStatus;
import com.hcmute.lms.lmsapi.exception.BusinessRuleViolationException;
import com.hcmute.lms.lmsapi.mapper.CloMapper;
import com.hcmute.lms.lmsapi.mapper.CloPiLinkMapper;
import com.hcmute.lms.lmsapi.repository.CloPiLinkRepository;
import com.hcmute.lms.lmsapi.repository.CloRepository;
import com.hcmute.lms.lmsapi.repository.CourseRepository;
import com.hcmute.lms.lmsapi.repository.PiRepository;
import com.hcmute.lms.lmsapi.repository.SyllabusChapterRepository;
import com.hcmute.lms.lmsapi.repository.SyllabusRepository;
import com.hcmute.lms.lmsapi.service.AuditService;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;

@ExtendWith(MockitoExtension.class)
@DisplayName("SyllabusImportServiceImpl: tách CLO và bảo toàn clo_pi_links khi re-import")
class SyllabusImportServiceImplTest {

  private static final String COURSE_ID = "671dcba5f123456789abc021";
  private static final String SYL_ID = "671dcba5f123456789abc022";
  private static final String PV_ID = "671dcba5f123456789abc023";
  private static final String OLD_CLO1_ID = "671dcba5f123456789abc031";
  private static final String OLD_CLO2_ID = "671dcba5f123456789abc032";
  private static final String NEW_CLO1_ID = "671dcba5f123456789abc041";

  @Mock private CourseRepository courseRepository;
  @Mock private SyllabusRepository syllabusRepository;
  @Mock private CloRepository cloRepository;
  @Mock private CloPiLinkRepository cloPiLinkRepository;
  @Mock private PiRepository piRepository;
  @Mock private SyllabusChapterRepository syllabusChapterRepository;
  @Mock private CloMapper cloMapper;
  @Mock private CloPiLinkMapper cloPiLinkMapper;
  @Mock private AuditService auditService;

  @InjectMocks private SyllabusImportServiceImpl syllabusImportService;

  @BeforeEach
  void setUp() {
    lenient().when(courseRepository.existsById(COURSE_ID)).thenReturn(true);
    lenient()
        .when(syllabusRepository.save(any(Syllabus.class)))
        .thenAnswer(
            inv -> {
              Syllabus s = inv.getArgument(0);
              if (s.getId() == null) {
                s.setId(SYL_ID);
              }
              return s;
            });
    lenient()
        .when(cloMapper.toResponseList(anyList()))
        .thenAnswer(
            inv ->
                inv.<List<Clo>>getArgument(0).stream()
                    .map(c -> CloResponse.builder().id(c.getId()).code(c.getCode()).build())
                    .toList());
  }

  private MockMultipartFile csvFile(String content) {
    return new MockMultipartFile(
        "file", "syllabus.csv", "text/csv", content.getBytes(StandardCharsets.UTF_8));
  }

  @Test
  @DisplayName("generateTemplateCsv chỉ gồm 4 cột CLO, không còn piCode/linkWeight")
  void generateTemplateCsv_FourColumnsOnly() {
    AssessmentScoreTemplate template = syllabusImportService.generateTemplateCsv();

    assertThat(template.fileName()).isEqualTo("syllabus-clo-template.csv");
    String text = new String(template.content(), StandardCharsets.UTF_8);
    assertThat(text).contains("cloCode,cloDescription,bloomLevel,defaultPassThreshold");
    assertThat(text).doesNotContain("piCode").doesNotContain("linkWeight");
  }

  @Test
  @DisplayName("Import đề cương mới độc lập với CTĐT trả linkCount = 0")
  void importNewSyllabus_IndependentOfProgramVersion() {
    when(syllabusRepository.findByCourseIdAndVersion(COURSE_ID, "2026.1"))
        .thenReturn(Optional.empty());
    when(cloRepository.saveAll(anyList()))
        .thenAnswer(
            inv -> {
              List<Clo> list = inv.getArgument(0);
              list.get(0).setId(NEW_CLO1_ID);
              return list;
            });

    String csv = "cloCode,cloDescription,bloomLevel,defaultPassThreshold\nCLO1,Mô tả,3,0.6\n";
    SyllabusCsvImportResponse res =
        syllabusImportService.importSyllabusCsv(COURSE_ID, "2026.1", null, csvFile(csv), "actor-1");

    assertThat(res.getSyllabusId()).isEqualTo(SYL_ID);
    assertThat(res.getCloCount()).isEqualTo(1);
    assertThat(res.getLinkCount()).isZero();
  }

  @Test
  @DisplayName("Import lại đề cương: remap cloId mới sang các clo_pi_links hiện có")
  void reimportSyllabus_RemapsExistingCloPiLinks() {
    Syllabus existing =
        Syllabus.builder()
            .id(SYL_ID)
            .courseId(COURSE_ID)
            .version("2026.1")
            .status(SyllabusStatus.CONFIRMED)
            .build();
    Clo oldClo1 = Clo.builder().id(OLD_CLO1_ID).syllabusId(SYL_ID).code("CLO1").build();
    CloPiLink existingLink =
        CloPiLink.builder()
            .id("link-1")
            .syllabusId(SYL_ID)
            .programVersionId(PV_ID)
            .cloId(OLD_CLO1_ID)
            .piId("pi-1")
            .weight(0.5)
            .build();

    when(syllabusRepository.findByCourseIdAndVersion(COURSE_ID, "2026.1"))
        .thenReturn(Optional.of(existing));
    when(cloRepository.findBySyllabusIdOrderByCodeAsc(SYL_ID)).thenReturn(List.of(oldClo1));
    when(cloPiLinkRepository.findBySyllabusId(SYL_ID)).thenReturn(List.of(existingLink));
    when(syllabusChapterRepository.findBySyllabusIdOrderByCodeAsc(SYL_ID)).thenReturn(List.of());
    when(cloRepository.saveAll(anyList()))
        .thenAnswer(
            inv -> {
              List<Clo> list = inv.getArgument(0);
              list.get(0).setId(NEW_CLO1_ID);
              return list;
            });
    when(cloPiLinkRepository.saveAll(anyList())).thenAnswer(inv -> inv.getArgument(0));
    when(piRepository.findAllById(any())).thenReturn(List.of());
    when(cloPiLinkMapper.toResponseList(anyList(), any())).thenReturn(List.of());

    String csv = "cloCode,cloDescription,bloomLevel,defaultPassThreshold\nCLO1,Cập nhật,4,0.6\n";
    SyllabusCsvImportResponse res =
        syllabusImportService.importSyllabusCsv(COURSE_ID, "2026.1", null, csvFile(csv), "actor-1");

    @SuppressWarnings("unchecked")
    ArgumentCaptor<List<CloPiLink>> linkCaptor = ArgumentCaptor.forClass(List.class);
    verify(cloPiLinkRepository).saveAll(linkCaptor.capture());
    assertThat(linkCaptor.getValue().get(0).getCloId()).isEqualTo(NEW_CLO1_ID);
    assertThat(res.getLinkCount()).isEqualTo(1);
  }

  @Test
  @DisplayName("Import lại đề cương cố xóa CLO đang liên kết với PI -> từ chối 422")
  void reimportSyllabus_RemovingLinkedCloThrows422() {
    Syllabus existing =
        Syllabus.builder()
            .id(SYL_ID)
            .courseId(COURSE_ID)
            .version("2026.1")
            .status(SyllabusStatus.CONFIRMED)
            .build();
    Clo oldClo1 = Clo.builder().id(OLD_CLO1_ID).syllabusId(SYL_ID).code("CLO1").build();
    Clo oldClo2 = Clo.builder().id(OLD_CLO2_ID).syllabusId(SYL_ID).code("CLO2").build();
    CloPiLink linkToClo2 =
        CloPiLink.builder()
            .id("link-2")
            .syllabusId(SYL_ID)
            .programVersionId(PV_ID)
            .cloId(OLD_CLO2_ID)
            .piId("pi-1")
            .weight(0.5)
            .build();

    when(syllabusRepository.findByCourseIdAndVersion(COURSE_ID, "2026.1"))
        .thenReturn(Optional.of(existing));
    when(cloRepository.findBySyllabusIdOrderByCodeAsc(SYL_ID))
        .thenReturn(List.of(oldClo1, oldClo2));
    when(cloPiLinkRepository.findBySyllabusId(SYL_ID)).thenReturn(List.of(linkToClo2));

    // CSV mới bỏ mất CLO2
    String csv = "cloCode,cloDescription,bloomLevel,defaultPassThreshold\nCLO1,Giữ lại,3,0.6\n";

    assertThatThrownBy(
            () ->
                syllabusImportService.importSyllabusCsv(
                    COURSE_ID, "2026.1", null, csvFile(csv), "actor-1"))
        .isInstanceOf(BusinessRuleViolationException.class)
        .hasMessageContaining("CLO2");
  }
}
