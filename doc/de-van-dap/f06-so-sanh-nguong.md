# So sánh ngưỡng đạt trong đo lường

- Hàm so sánh xét đạt khi giá trị lớn hơn hoặc bằng ngưỡng, hoặc thấp hơn ngưỡng không quá `1e-12`.
- Hàm dùng chung cho kết quả CLO bài đánh giá, CLO học phần, PI và PLO để hạn chế phân loại sai do sai số `double`. Giá trị tính toán vẫn được lưu nguyên.
- `1e-12` là dung sai kỹ thuật được chọn cho các giá trị chuẩn hóa trong khoảng 0–1, không phải ngưỡng đạt nghiệp vụ. Dung sai này cũng cho phép giá trị thực thấp hơn ngưỡng trong phạm vi đó được tính đạt; cần đối chiếu nếu có quy định làm tròn chính thức.
- Bỏ hàm này có thể khiến giá trị bằng ngưỡng theo toán học bị xếp chưa đạt. Kết quả đã lưu từ các lần chạy trước không tự thay đổi; cần chạy lại phép tính theo quy trình hiện có nếu muốn cập nhật.
