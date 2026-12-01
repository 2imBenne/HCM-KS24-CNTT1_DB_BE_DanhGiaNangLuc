package vn.rikkei.cinemabox.booking;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public record CreateBookingRequest(
        @NotNull(message = "Khách hàng không được để trống")
        Long customerId,

        @NotNull(message = "Suất chiếu không được để trống")
        Long showtimeId,

        @NotNull(message = "Số lượng vé không được để trống")
        @Min(value = 1, message = "Số lượng vé tối thiểu là 1")
        @Max(value = 5, message = "Số lượng vé tối đa là 5")
        Integer quantity) {
}
