package com.hcmute.lms.lmsapi.dto.common;

import com.hcmute.lms.lmsapi.util.PageableValidationUtils;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.experimental.SuperBuilder;
import org.springframework.data.domain.Page;

/**
 * Envelope phản hồi phân trang chuẩn dùng chung cho toàn bộ hệ thống LMS-API (F01 / ADR 0003 /
 * API-CONTRACT §5.1.3).
 *
 * @param <T> kiểu dữ liệu của các phần tử trong trang
 */
@Data
@SuperBuilder
@NoArgsConstructor
@AllArgsConstructor
public class PageResponse<T> {

  /** Mảng chứa danh sách đối tượng dữ liệu trong trang hiện tại. */
  @lombok.Builder.Default private List<T> content = new ArrayList<>();

  /** Chỉ số trang hiện tại (0-indexed). */
  private int page;

  /** Kích thước trang thực tế được áp dụng. */
  private int size;

  /** Tổng số lượng bản ghi thỏa mãn điều kiện trong CSDL. */
  private long totalElements;

  /** Tổng số trang (ceil(totalElements / size)). Khi totalElements = 0 thì totalPages = 0. */
  private int totalPages;

  /** true nếu đây là trang cuối cùng (hoặc danh sách rỗng); false nếu vẫn còn trang tiếp theo. */
  private boolean last;

  /** Khởi tạo PageResponse từ danh sách dữ liệu và thông tin phân trang thủ công. */
  public static <T> PageResponse<T> of(List<T> content, int page, int size, long totalElements) {
    int calculatedTotalPages =
        totalElements == 0 ? 0 : (int) Math.ceil((double) totalElements / (size > 0 ? size : 1));
    boolean isLast = totalElements == 0 || page >= calculatedTotalPages - 1;

    return PageResponse.<T>builder()
        .content(content != null ? content : new ArrayList<>())
        .page(page)
        .size(size)
        .totalElements(totalElements)
        .totalPages(calculatedTotalPages)
        .last(isLast)
        .build();
  }

  /**
   * Phân trang một danh sách đã có đầy đủ trong bộ nhớ (kết quả đo lường, báo cáo...). Chỉ phần tử
   * của trang hiện tại mới được đưa qua {@code mapper}, để các bước tra cứu bổ sung (mã sinh viên,
   * mã chuẩn...) chỉ chạy cho trang đó.
   *
   * @param page chỉ số trang (0-indexed), size trong [1, 100]; sai biên thì ném HTTP 400
   */
  public static <S, T> PageResponse<T> slice(
      List<S> all, int page, int size, Function<List<S>, List<T>> mapper) {
    PageableValidationUtils.validate(page, size);
    long total = all.size();
    long from = Math.min((long) page * size, total);
    long to = Math.min(from + size, total);
    List<S> pageItems = all.subList((int) from, (int) to);
    return of(mapper.apply(pageItems), page, size, total);
  }

  /** Chuyển đổi từ đối tượng Spring Data {@link Page} sang {@link PageResponse}. */
  public static <T> PageResponse<T> from(Page<T> springPage) {
    if (springPage == null) {
      return of(new ArrayList<>(), 0, 20, 0L);
    }
    return of(
        springPage.getContent(),
        springPage.getNumber(),
        springPage.getSize(),
        springPage.getTotalElements());
  }
}
