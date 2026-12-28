package com.hcmute.lms.lmsapi.integration;

import static org.assertj.core.api.Assertions.assertThat;

import com.hcmute.lms.lmsapi.document.Faculty;
import com.hcmute.lms.lmsapi.enums.Role;
import com.hcmute.lms.lmsapi.testsupport.IntegrationTestBase;
import com.jayway.jsonpath.JsonPath;
import java.io.ByteArrayOutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.http.HttpHeaders;

/**
 * Giới hạn dung lượng tệp tải lên (US-20/AC-3, TD-39).
 *
 * <p>Giới hạn multipart do Tomcat áp dụng, MockMvc không đi qua Tomcat nên không chứng minh được.
 * Vì vậy test này mở cổng thật và gửi yêu cầu HTTP thật. Tệp cấu hình của test không khai báo khóa
 * {@code spring.servlet.multipart.*}, nên giá trị đang kiểm là mặc định đi kèm mã nguồn.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@DisplayName("Giới hạn dung lượng tệp tải lên (US-20/AC-3, TD-39)")
class UploadSizeLimitIntegrationTest extends IntegrationTestBase {

  /** Phải bằng IMPORT_MAX_BYTES của LMS-UI (import-file.util.ts). */
  private static final int MAX_FILE_BYTES = 10 * 1024 * 1024;

  private static final String TOO_LARGE_MESSAGE = "Tệp tải lên vượt quá dung lượng cho phép";
  private static final String BOUNDARY = "----uploadSizeLimitTest";
  private static final String FACULTY_CODE = "ITEST_UPLOAD_LIMIT";
  private static final String MISSING_SECTION_ID = "000000000000000000000000";

  @Value("${local.server.port}")
  private int port;

  @AfterEach
  void cleanImportedFaculty() {
    mongo().remove(Query.query(Criteria.where("code").is(FACULTY_CODE)), Faculty.class);
  }

  @Test
  @DisplayName("Tệp đúng 10 MB được nhận và nhập bình thường")
  void fileAtLimitIsAccepted() throws Exception {
    HttpResponse<String> response =
        upload("/api/v1/faculties/import", Map.of("file", facultyCsv(MAX_FILE_BYTES)));

    assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
    assertThat(JsonPath.<Integer>read(response.body(), "$.successCount")).isEqualTo(1);
  }

  /** Ca 5 MB: phần dư lớn hơn 2 MB, mức mà Tomcat mặc định ngắt kết nối thay vì trả phản hồi. */
  @ParameterizedTest(name = "vượt {0} byte")
  @ValueSource(ints = {1, 5 * 1024 * 1024})
  @DisplayName("Tệp vượt 10 MB bị từ chối: client nhận được 400 VALIDATION_ERROR")
  void fileOverLimitIsRejected(int extraBytes) throws Exception {
    String path = "/api/v1/faculties/import";
    HttpResponse<String> response =
        upload(path, Map.of("file", facultyCsv(MAX_FILE_BYTES + extraBytes)));

    assertThat(response.statusCode()).as(response.body()).isEqualTo(400);
    assertThat(JsonPath.<String>read(response.body(), "$.code")).isEqualTo("VALIDATION_ERROR");
    assertThat(JsonPath.<String>read(response.body(), "$.message")).isEqualTo(TOO_LARGE_MESSAGE);
    assertThat(JsonPath.<String>read(response.body(), "$.path")).isEqualTo(path);
  }

  @Test
  @DisplayName("Endpoint nhận hai tệp: cả hai tệp 10 MB trong một yêu cầu không bị chặn dung lượng")
  void twoFilesAtLimitFitInOneRequest() throws Exception {
    Map<String, byte[]> files = new LinkedHashMap<>();
    files.put("file", facultyCsv(MAX_FILE_BYTES));
    files.put("cloWeightsFile", facultyCsv(MAX_FILE_BYTES));

    HttpResponse<String> response =
        upload("/api/v1/sections/" + MISSING_SECTION_ID + "/assessments/import/preview", files);

    // Multipart được đọc trước @PreAuthorize: vượt dung lượng thì đã nhận 400.
    // Lớp không tồn tại nên phân quyền trả 403, tức là cả hai tệp đã đọc xong.
    assertThat(response.statusCode()).as(response.body()).isEqualTo(403);
  }

  /** CSV một khoa hợp lệ, đệm thêm một dòng toàn khoảng trắng cho đủ {@code size} byte. */
  private static byte[] facultyCsv(int size) {
    byte[] csv = new byte[size];
    Arrays.fill(csv, (byte) ' ');
    byte[] data =
        ("code,name,description\n" + FACULTY_CODE + ",Khoa thu gioi han tep,Du lieu gia\n")
            .getBytes(StandardCharsets.UTF_8);
    System.arraycopy(data, 0, csv, 0, data.length);
    return csv;
  }

  private HttpResponse<String> upload(String path, Map<String, byte[]> files) throws Exception {
    ByteArrayOutputStream body = new ByteArrayOutputStream();
    for (Map.Entry<String, byte[]> file : files.entrySet()) {
      String name = file.getKey();
      String partHeader =
          "--"
              + BOUNDARY
              + "\r\nContent-Disposition: form-data; name=\""
              + name
              + "\"; filename=\""
              + name
              + ".csv\"\r\nContent-Type: text/csv\r\n\r\n";
      body.write(partHeader.getBytes(StandardCharsets.UTF_8));
      body.write(file.getValue());
      body.write("\r\n".getBytes(StandardCharsets.UTF_8));
    }
    body.write(("--" + BOUNDARY + "--\r\n").getBytes(StandardCharsets.UTF_8));

    HttpRequest request =
        HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
            .timeout(Duration.ofSeconds(60))
            .header(HttpHeaders.AUTHORIZATION, fixtures.bearerFor(Role.ADMIN))
            .header(HttpHeaders.CONTENT_TYPE, "multipart/form-data; boundary=" + BOUNDARY)
            .POST(HttpRequest.BodyPublishers.ofByteArray(body.toByteArray()))
            .build();
    try (HttpClient client = HttpClient.newHttpClient()) {
      return client.send(request, HttpResponse.BodyHandlers.ofString());
    }
  }
}
