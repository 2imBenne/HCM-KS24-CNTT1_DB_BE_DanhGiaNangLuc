# Bài làm CinemaBox – Database + Backend

Họ tên:
Mã sinh viên:
Lớp:

## Pha 1 (không dùng AI)

Tự đánh dấu phần đã xong trước mốc 1 (chỉ để GV tham khảo, không thay cho kết quả chấm):

- [ ] I1  - [ ] I2  - [ ] I3  - [ ] Endpoint GET /api/movies/{id}/showtimes
- [ ] F1  - [ ] F2  - [ ] F3  - [ ] API khách hàng (tạo, xem, danh sách, validate, lỗi)

Ghi chú (nếu có):

## Pha 2 (được dùng AI)

### Cách bạn chống bán vượt số ghế khi nhiều người đặt cùng lúc

(2–5 câu: chọn cách nào, vì sao, đã kiểm chứng bằng gì)

### Cách bạn hoàn tác khi thanh toán lỗi

### Test bạn đã viết (tên lớp, tên test, mỗi test kiểm tra điều gì)

### Nhật ký dùng AI

| # | Bạn hỏi AI điều gì | AI gợi ý gì | Bạn giữ / sửa / bỏ, vì sao |
|---|---|---|---|
| 1 | Đọc đề và dự án, triển khai Mục 4.1. | AI bổ sung 3 truy vấn I1–I3, DTO suất chiếu, endpoint GET /api/movies/{id}/showtimes và xử lý id sai kiểu trả 400 BAD_REQUEST. | Đã kiểm chứng mã bằng InternRequirementsTest: lọc, JOIN, thứ tự, biên ngày, đúng 5 trường JSON, phim không có suất, phim không tồn tại và id sai kiểu. Chạy .\gradlew.bat test bootJar thành công: 7 test mới và 2 test mẫu đều đạt. |
| 2 |  |  |  |
| 3 |  |  |  |
