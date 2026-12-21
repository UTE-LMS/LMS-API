# ADR 0025: Thông báo thiếu liên kết CLO–PI khi ghi danh

## Bối cảnh và quyết định

Khi một lớp dùng đề cương chưa có liên kết CLO–PI với phiên bản CTĐT của sinh viên, học phần có thể không đóng góp vào PI. Sau khi ghi danh, hệ thống đối chiếu từng cặp đề cương và phiên bản CTĐT; việc thiếu liên kết không tự động suy ra ánh xạ và không ngăn ghi danh.

Lưu collection `notifications` theo người nhận và nhóm lớp–đề cương–phiên bản CTĐT. Người nhận là admin và trưởng/phó khoa của CTĐT. Mỗi người có `readAt` riêng; `resolvedAt` cho biết cảnh báo không còn cần xử lý. Số lượng đếm các ghi danh ENROLLED cùng lớp và CTĐT. Danh sách sinh viên tra cứu theo dữ liệu hiện tại, kể cả với cảnh báo đã xử lý; không phải ảnh chụp lịch sử.

`openKey` duy nhất trong các cảnh báo còn mở, chỉ mục sparse bảo vệ khỏi hai thông báo mở trùng; sau xử lý xóa khóa mở và giữ lại lịch sử. Kiểm soát phiên bản giúp phát hiện cập nhật đồng thời thay vì âm thầm ghi đè.

## Vận hành

Chạy cập nhật schema và chỉ mục bằng quy trình MongoDB đã phê duyệt của dự án trước khi bật backend. Với dữ liệu ghi danh cũ, admin gọi `POST /api/v1/notifications/reconcile?page=0&size=100` lần lượt từng trang lớp đến khi phản hồi `last=true`; chạy lại được. Người dùng có quyền gọi `GET /api/v1/notifications`, `GET /api/v1/notifications/unread-count`, `PUT /api/v1/notifications/{id}/read` và `GET /api/v1/notifications/{id}/students`. Lãnh đạo khoa chỉ xem thông báo của mình trong khoa hiện tại.

Kiểm tra này xác nhận có ít nhất một liên kết giữa đề cương và CTĐT, không xác nhận độ phủ mọi CLO hoặc PI. Các thay đổi phân công người dùng sau khi tạo cảnh báo cần được đối chiếu lại bằng thao tác reconcile.

Danh sách thông báo hỗ trợ tham số tùy chọn `unread=true|false` và `resolved=true|false`, cùng `page`, `size`; danh sách sinh viên trong chi tiết được phân trang.
