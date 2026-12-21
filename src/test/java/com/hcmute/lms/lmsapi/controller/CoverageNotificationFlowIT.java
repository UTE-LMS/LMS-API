package com.hcmute.lms.lmsapi.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hcmute.lms.lmsapi.document.Course;
import com.hcmute.lms.lmsapi.document.CourseSection;
import com.hcmute.lms.lmsapi.document.CoverageNotification;
import com.hcmute.lms.lmsapi.document.Faculty;
import com.hcmute.lms.lmsapi.document.Program;
import com.hcmute.lms.lmsapi.document.ProgramVersion;
import com.hcmute.lms.lmsapi.document.Student;
import com.hcmute.lms.lmsapi.document.Syllabus;
import com.hcmute.lms.lmsapi.document.Term;
import com.hcmute.lms.lmsapi.document.User;
import com.hcmute.lms.lmsapi.enums.ProgramVersionStatus;
import com.hcmute.lms.lmsapi.enums.Role;
import com.hcmute.lms.lmsapi.enums.SyllabusStatus;
import com.hcmute.lms.lmsapi.testsupport.IntegrationTestBase;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockMultipartFile;

/** DỮ LIỆU THỬ NGHIỆM: đi từ import ghi danh đến xử lý thông báo qua API. */
class CoverageNotificationFlowIT extends IntegrationTestBase {
  private String sectionId;

  @AfterEach
  void removeOwnNotifications() {
    if (sectionId != null) {
      mongo()
          .remove(
              Query.query(Criteria.where("sectionId").is(sectionId)), CoverageNotification.class);
    }
  }

  @Test
  void enrollmentNotifiesEachFacultyAndImportingLinkResolvesOnlyMatchingVersion() throws Exception {
    Faculty facultyA = fixtures.faculty();
    Faculty facultyB = fixtures.faculty();
    User admin = fixtures.user(Role.ADMIN);
    User deanA = facultyUser(Role.DEAN, facultyA);
    User deanB = facultyUser(Role.VICE_DEAN, facultyB);
    User lecturer = facultyUser(Role.LECTURER, facultyA);
    ProgramVersion versionA = programVersion(facultyA);
    ProgramVersion versionB = programVersion(facultyB);
    Course course = fixtures.course();
    fixtures.programCourse(versionA, course);
    fixtures.programCourse(versionB, course);
    Syllabus syllabus = fixtures.syllabus(course, SyllabusStatus.CONFIRMED);
    fixtures.clo(syllabus, "CLO1");
    var plo = fixtures.plo(versionA, "PLO1");
    fixtures.pi(versionA, plo, "PI1.1");
    Term term = fixtures.term();
    CourseSection section = fixtures.section(course.getId(), List.of());
    section.setSyllabusId(syllabus.getId());
    section.setTermId(term.getId());
    section = mongo().save(section);
    sectionId = section.getId();
    Student studentA = student(versionA);
    Student studentB = student(versionB);

    String adminToken = fixtures.bearer(admin);
    String tokenA = fixtures.bearer(deanA);
    String tokenB = fixtures.bearer(deanB);
    var importFile =
        csv("studentCode\n" + studentA.getStudentCode() + "\n" + studentB.getStudentCode() + "\n");
    mockMvc
        .perform(
            multipart("/api/v1/sections/{id}/enrollments/import", sectionId)
                .file(importFile)
                .header(HttpHeaders.AUTHORIZATION, adminToken))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.reusedStudents").value(2));

    mockMvc
        .perform(getAs(adminToken, "/api/v1/notifications"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.totalElements").value(2));

    var listA =
        mockMvc
            .perform(getAs(tokenA, "/api/v1/notifications"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.totalElements").value(1))
            .andExpect(jsonPath("$.content[0].programVersionId").value(versionA.getId()))
            .andExpect(jsonPath("$.content[0].affectedStudentCount").value(1))
            .andReturn();
    String notificationA = read(listA, "$.content[0].id");
    var listB =
        mockMvc
            .perform(getAs(tokenB, "/api/v1/notifications"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.totalElements").value(1))
            .andExpect(jsonPath("$.content[0].programVersionId").value(versionB.getId()))
            .andReturn();
    String notificationB = read(listB, "$.content[0].id");
    assertThat(notificationA).isNotEqualTo(notificationB);
    mockMvc
        .perform(getAs(fixtures.bearer(lecturer), "/api/v1/notifications"))
        .andExpect(status().isForbidden());
    mockMvc
        .perform(getAs(tokenB, "/api/v1/notifications/{id}/students", notificationA))
        .andExpect(status().isNotFound());
    mockMvc
        .perform(getAs(tokenA, "/api/v1/notifications/{id}/students", notificationA))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.totalElements").value(1))
        .andExpect(jsonPath("$.content[0].studentCode").value(studentA.getStudentCode()));
    mockMvc
        .perform(putAs(tokenA, "/api/v1/notifications/{id}/read", null, notificationA))
        .andExpect(status().isOk());
    mockMvc
        .perform(getAs(tokenA, "/api/v1/notifications/unread-count"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.count").value(0));
    mockMvc
        .perform(getAs(tokenB, "/api/v1/notifications/unread-count"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.count").value(1));

    mockMvc
        .perform(
            multipart("/api/v1/syllabi/{id}/clo-pi-links/import", syllabus.getId())
                .file(csv("cloCode,piCode,linkWeight\nCLO1,PI1.1,0.5\n"))
                .param("programVersionId", versionA.getId())
                .header(HttpHeaders.AUTHORIZATION, adminToken))
        .andExpect(status().isOk());
    mockMvc
        .perform(getAs(tokenA, "/api/v1/notifications?resolved=true"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.totalElements").value(1))
        .andExpect(jsonPath("$.content[0].resolvedAt").isNotEmpty())
        .andExpect(jsonPath("$.content[0].readAt").isNotEmpty());
    mockMvc
        .perform(getAs(tokenB, "/api/v1/notifications?resolved=false"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.content[0].id").value(notificationB));
  }

  private User facultyUser(Role role, Faculty faculty) {
    User user = fixtures.user(role);
    user.setFacultyId(faculty.getId());
    return mongo().save(user);
  }

  private ProgramVersion programVersion(Faculty faculty) {
    Program program = fixtures.program();
    program.setFacultyId(faculty.getId());
    mongo().save(program);
    return fixtures.programVersion(program, ProgramVersionStatus.ACTIVE);
  }

  private Student student(ProgramVersion version) {
    Student student = fixtures.student();
    student.setProgramVersionId(version.getId());
    return mongo().save(student);
  }

  private MockMultipartFile csv(String content) {
    return new MockMultipartFile(
        "file", "test.csv", "text/csv", content.getBytes(StandardCharsets.UTF_8));
  }
}
