# Bài làm CinemaBox – Database + Backend

Họ tên: Lâm Gia Huy
Mã sinh viên: PTIT-HCM-015
Lớp:

## Pha 1 (không dùng AI)

Tự đánh dấu phần đã xong trước mốc 1 (chỉ để GV tham khảo, không thay cho kết quả chấm):

- [X] I1  - [X] I2  - [X] I3  - [X] Endpoint GET /api/movies/{id}/showtimes
- [X] F1  - [X] F2  - [X] F3  - [X] API khách hàng (tạo, xem, danh sách, validate, lỗi)

Ghi chú (nếu có): Chưa làm được câu c phần 4.2.4

## Pha 2 (được dùng AI)

### Cách bạn chống bán vượt số ghế khi nhiều người đặt cùng lúc

Dùng khóa bi quan (PESSIMISTIC_WRITE trong ShowtimeRepository.findByIdForUpdate) kết hợp thêm ràng buộc CHECK (available_seats >= 0) ngay trong schema.sql. Lúc đầu có cân nhắc Optimistic Lock nhưng nếu nhiều người đặt cùng lúc khi suất vẫn còn ghế thì các request sau dễ bị văng lỗi xung đột dù thực tế chưa hết vé. Dùng khóa bi quan thì các request vào cùng một suất chiếu sẽ chờ nhau theo LOCK_TIMEOUT=10000 đã cấu hình sẵn, xử lý xong từng lượt nên không bị trừ âm ghế. Đã kiểm chứng bằng test chạy 6 luồng đặt vé cùng lúc (datVeDongThoiKhongBanVuotGhe và datVeDongThoiLanThanhToanBiTuChoi) trong BookingIntegrationTest.

### Cách bạn hoàn tác khi thanh toán lỗi

Toàn bộ luồng đặt vé trong BookingService.create được bọc trong @Transactional. Em cho gọi paymentGateway.charge trước rồi mới trừ available_seats và lưu Booking. Khi cổng thanh toán từ chối và ném PaymentFailedException (là RuntimeException), Spring sẽ tự rollback lại transaction, nhả khóa dòng suất chiếu nên số ghế giữ nguyên như cũ và không có bản ghi CONFIRMED nào được lưu; GlobalExceptionHandler bắt lỗi này để trả về HTTP 402 PAYMENT_FAILED.

### Test bạn đã viết (tên lớp, tên test, mỗi test kiểm tra điều gì)

Lớp BookingIntegrationTest (src/test/java/vn/rikkei/cinemabox/BookingIntegrationTest.java):

- thanhToanBiTuChoiHoanTacDuLieu: Đặt vé có tổng tiền vượt 1.000.000đ để FakePaymentGateway từ chối, kiểm tra API trả 402 PAYMENT_FAILED, số ghế trống không đổi và không sinh thêm vé CONFIRMED.
- datVeDongThoiKhongBanVuotGhe: Bắn 6 request song song vào suất chiếu 7 (còn 8 ghế, mỗi request đặt 2 vé), kiểm tra đúng 4 request thành công (201), 2 request báo hết ghế (409 NOT_ENOUGH_SEATS), ghế còn lại bằng 0 và vé CONFIRMED nào cũng có paymentRef.
- datVeDongThoiLanThanhToanBiTuChoi: Bắn 6 request song song vào suất chiếu 14 (xen kẽ 3 request hợp lệ 4 vé và 3 request vượt hạn mức 5 vé), kiểm tra 3 request trả 201, 3 request trả 402 PAYMENT_FAILED và số ghế bị trừ đúng 12 ghế.
- huyVeConfirmedTraLaiGheVaTuChoiHuyLai: Đặt vé trên suất chiếu 9 rồi gọi POST /api/bookings/{id}/cancel, kiểm tra vé chuyển sang CANCELLED, ghế được cộng trả lại, và gọi hủy lần thứ 2 thì bị chặn bằng 409 INVALID_STATE.

### Nhật ký dùng AI

| # | Bạn hỏi AI điều gì | AI gợi ý gì | Bạn giữ / sửa / bỏ, vì sao |
|---|---|---|---|
| 1 | Nhiều người đặt vé cùng lúc vào 1 suất chiếu thì khóa thế nào để không bán lố ghế mà không làm rớt request hợp lệ | Dùng PESSIMISTIC_WRITE trên ShowtimeRepository và thêm CHECK (available_seats >= 0) dưới DB | Giữ, vì cài đặt gọn, không lo lỗi optimistic fail oan khi còn ghế và không bị deadlock do chỉ khóa 1 dòng showtimes. Đã tự chạy test datVeDongThoiKhongBanVuotGhe bằng ./gradlew.bat test thấy pass. |
| 2 | Nếu FakePaymentGateway ném PaymentFailedException thì làm sao rollback sạch dữ liệu và trả đúng HTTP 402 | Đặt @Transactional ở BookingService.create, gọi charge() trước khi lưu vé/trừ ghế và thêm handler cho PaymentFailedException trả 402 | Giữ, vì PaymentFailedException là RuntimeException nên Spring tự rollback luôn, không cần tự hoàn tác bằng tay. Đã kiểm chứng qua test thanhToanBiTuChoiHoanTacDuLieu. |
| 3 | Viết API hủy vé POST /api/bookings/{id}/cancel sao cho không bị cộng nhầm ghế nếu bấm hủy 2 lần cùng lúc | Tạo InvalidStateException trả 409 INVALID_STATE, khóa dòng Booking trước rồi mới khóa Showtime để cộng lại ghế | Giữ, vì khóa lại trước khi kiểm tra status sẽ chặn được trường hợp hủy trùng. Đã kiểm tra bằng test huyVeConfirmedTraLaiGheVaTuChoiHuyLai. |
| 4 | Tính giảm giá 5% cho khách hạng GOLD và làm tròn xuống tới đồng thế nào để không bị sai số | Dùng phép chia nguyên (baseAmount * 95L) / 100L thay vì double | Giữ, vì tính bằng số nguyên long tránh được lỗi làm tròn dấu phẩy động. |
| 5 | Viết test JUnit 5 giả lập nhiều người đặt vé cùng một thời điểm thế nào | Dùng ExecutorService kết hợp CountDownLatch và TestRestTemplate gọi vào port thật | Giữ và chỉnh lại thêm kịch bản bắn xen kẽ request bị từ chối thanh toán để kiểm tra cả trường hợp 402. |
