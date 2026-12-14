package com.hcmute.lms.lmsapi.mapper;

import static org.assertj.core.api.Assertions.assertThat;

import com.hcmute.lms.lmsapi.document.Enrollment;
import com.hcmute.lms.lmsapi.document.Student;
import com.hcmute.lms.lmsapi.dto.section.EnrollmentResponse;
import com.hcmute.lms.lmsapi.enums.EnrollmentStatus;
import com.hcmute.lms.lmsapi.mapper.impl.EnrollmentMapperImpl;
import java.time.Instant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("EnrollmentMapperImpl: Unit Tests")
class EnrollmentMapperImplTest {

  private EnrollmentMapper mapper;

  @BeforeEach
  void setUp() {
    mapper = new EnrollmentMapperImpl();
  }

  private Enrollment sampleEnrollment() {
    return Enrollment.builder()
        .id("671dcba5f123456789abc601")
        .sectionId("671dcba5f123456789abc501")
        .studentId("671dcba5f123456789abc701")
        .status(EnrollmentStatus.ENROLLED)
        .enrolledAt(Instant.parse("2026-10-01T08:00:00Z"))
        .build();
  }

  @Test
  @DisplayName("toResponse trả về null khi enrollment null")
  void toResponse_nullEnrollment_returnsNull() {
    assertThat(mapper.toResponse(null, null)).isNull();
    assertThat(mapper.toResponse(null, Student.builder().fullName("Nguyễn Văn A").build()))
        .isNull();
  }

  @Test
  @DisplayName("toResponse ánh xạ đủ trường kể cả studentName khi student có dữ liệu")
  void toResponse_withStudent_mapsAllFieldsIncludingStudentName() {
    Enrollment enrollment = sampleEnrollment();
    Student student =
        Student.builder()
            .id("671dcba5f123456789abc701")
            .studentCode("23110001")
            .fullName("Nguyễn Văn A")
            .cohort("K23")
            .build();

    EnrollmentResponse response = mapper.toResponse(enrollment, student);

    assertThat(response).isNotNull();
    assertThat(response.getId()).isEqualTo(enrollment.getId());
    assertThat(response.getSectionId()).isEqualTo(enrollment.getSectionId());
    assertThat(response.getStudentId()).isEqualTo(enrollment.getStudentId());
    assertThat(response.getStudentCode()).isEqualTo("23110001");
    assertThat(response.getStudentName()).isEqualTo("Nguyễn Văn A");
    assertThat(response.getCohort()).isEqualTo("K23");
    assertThat(response.getStatus()).isEqualTo(EnrollmentStatus.ENROLLED);
    assertThat(response.getEnrolledAt()).isEqualTo(enrollment.getEnrolledAt());
  }

  @Test
  @DisplayName("toResponse đặt studentCode, studentName, cohort là null khi student null")
  void toResponse_nullStudent_setsStudentFieldsNull() {
    Enrollment enrollment = sampleEnrollment();

    EnrollmentResponse response = mapper.toResponse(enrollment, null);

    assertThat(response).isNotNull();
    assertThat(response.getId()).isEqualTo(enrollment.getId());
    assertThat(response.getSectionId()).isEqualTo(enrollment.getSectionId());
    assertThat(response.getStudentId()).isEqualTo(enrollment.getStudentId());
    assertThat(response.getStudentCode()).isNull();
    assertThat(response.getStudentName()).isNull();
    assertThat(response.getCohort()).isNull();
    assertThat(response.getStatus()).isEqualTo(EnrollmentStatus.ENROLLED);
    assertThat(response.getEnrolledAt()).isEqualTo(enrollment.getEnrolledAt());
  }

  @Test
  @DisplayName("toResponse đặt studentName là null khi student.fullName null")
  void toResponse_studentWithNullFullName_setsStudentNameNull() {
    Enrollment enrollment = sampleEnrollment();
    Student student =
        Student.builder()
            .id("671dcba5f123456789abc701")
            .studentCode("23110002")
            .fullName(null)
            .cohort("K24")
            .build();

    EnrollmentResponse response = mapper.toResponse(enrollment, student);

    assertThat(response).isNotNull();
    assertThat(response.getStudentCode()).isEqualTo("23110002");
    assertThat(response.getStudentName()).isNull();
    assertThat(response.getCohort()).isEqualTo("K24");
  }
}
