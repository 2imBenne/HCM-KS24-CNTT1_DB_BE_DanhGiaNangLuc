package vn.rikkei.cinemabox;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import vn.rikkei.cinemabox.booking.Booking;
import vn.rikkei.cinemabox.booking.BookingRepository;
import vn.rikkei.cinemabox.booking.BookingResponse;
import vn.rikkei.cinemabox.booking.CreateBookingRequest;
import vn.rikkei.cinemabox.common.ApiError;
import vn.rikkei.cinemabox.showtime.Showtime;
import vn.rikkei.cinemabox.showtime.ShowtimeRepository;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class BookingIntegrationTest {

    @Autowired
    private TestRestTemplate restTemplate;

    @Autowired
    private ShowtimeRepository showtimeRepository;

    @Autowired
    private BookingRepository bookingRepository;

    @Test
    void thanhToanBiTuChoiHoanTacDuLieu() {
        long showtimeId = 14L;
        int initialSeats = showtimeRepository.findById(showtimeId).orElseThrow().getAvailableSeats();
        long initialConfirmedCount = countConfirmedBookings(showtimeId);

        CreateBookingRequest request = new CreateBookingRequest(2L, showtimeId, 5);
        ResponseEntity<ApiError> response = restTemplate.postForEntity("/api/bookings", request, ApiError.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.PAYMENT_REQUIRED);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().error()).isEqualTo("PAYMENT_FAILED");

        Showtime after = showtimeRepository.findById(showtimeId).orElseThrow();
        assertThat(after.getAvailableSeats()).isEqualTo(initialSeats);
        assertThat(countConfirmedBookings(showtimeId)).isEqualTo(initialConfirmedCount);
    }

    @Test
    void datVeDongThoiKhongBanVuotGhe() throws Exception {
        long showtimeId = 7L;
        int initialSeats = showtimeRepository.findById(showtimeId).orElseThrow().getAvailableSeats();
        int initialConfirmedQty = sumConfirmedQuantity(showtimeId);

        int threads = 6;
        List<ResponseEntity<String>> results = runConcurrentBookings(threads, i -> new CreateBookingRequest(2L, showtimeId, 2));

        long createdCount = results.stream().filter(r -> r.getStatusCode() == HttpStatus.CREATED).count();
        long conflictCount = results.stream()
                .filter(r -> r.getStatusCode() == HttpStatus.CONFLICT && r.getBody() != null && r.getBody().contains("NOT_ENOUGH_SEATS"))
                .count();

        assertThat(createdCount).isEqualTo(4);
        assertThat(conflictCount).isEqualTo(2);

        Showtime after = showtimeRepository.findById(showtimeId).orElseThrow();
        assertThat(after.getAvailableSeats()).isZero();
        int addedConfirmedQty = sumConfirmedQuantity(showtimeId) - initialConfirmedQty;
        assertThat(after.getAvailableSeats() + addedConfirmedQty).isEqualTo(initialSeats);
        assertAllConfirmedHavePaymentRef(showtimeId);
    }

    @Test
    void datVeDongThoiLanThanhToanBiTuChoi() throws Exception {
        long showtimeId = 14L;
        int initialSeats = showtimeRepository.findById(showtimeId).orElseThrow().getAvailableSeats();
        int initialConfirmedQty = sumConfirmedQuantity(showtimeId);

        int threads = 6;
        List<ResponseEntity<String>> results = runConcurrentBookings(threads, i ->
                new CreateBookingRequest(2L, showtimeId, (i % 2 == 0) ? 4 : 5));

        long createdCount = results.stream().filter(r -> r.getStatusCode() == HttpStatus.CREATED).count();
        long paymentFailedCount = results.stream()
                .filter(r -> r.getStatusCode() == HttpStatus.PAYMENT_REQUIRED && r.getBody() != null && r.getBody().contains("PAYMENT_FAILED"))
                .count();

        assertThat(createdCount).isEqualTo(3);
        assertThat(paymentFailedCount).isEqualTo(3);

        Showtime after = showtimeRepository.findById(showtimeId).orElseThrow();
        int addedConfirmedQty = sumConfirmedQuantity(showtimeId) - initialConfirmedQty;
        assertThat(addedConfirmedQty).isEqualTo(12);
        assertThat(after.getAvailableSeats()).isEqualTo(initialSeats - 12);
        assertAllConfirmedHavePaymentRef(showtimeId);
    }

    @Test
    void huyVeConfirmedTraLaiGheVaTuChoiHuyLai() {
        long showtimeId = 9L;
        int initialSeats = showtimeRepository.findById(showtimeId).orElseThrow().getAvailableSeats();

        ResponseEntity<BookingResponse> created = restTemplate.postForEntity(
                "/api/bookings", new CreateBookingRequest(2L, showtimeId, 2), BookingResponse.class);
        assertThat(created.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        Long bookingId = created.getBody().id();
        assertThat(showtimeRepository.findById(showtimeId).orElseThrow().getAvailableSeats()).isEqualTo(initialSeats - 2);

        ResponseEntity<BookingResponse> cancelled = restTemplate.postForEntity(
                "/api/bookings/" + bookingId + "/cancel", null, BookingResponse.class);
        assertThat(cancelled.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(cancelled.getBody()).isNotNull();
        assertThat(cancelled.getBody().status()).isEqualTo("CANCELLED");
        assertThat(showtimeRepository.findById(showtimeId).orElseThrow().getAvailableSeats()).isEqualTo(initialSeats);

        ResponseEntity<ApiError> secondCancel = restTemplate.postForEntity(
                "/api/bookings/" + bookingId + "/cancel", null, ApiError.class);
        assertThat(secondCancel.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(secondCancel.getBody()).isNotNull();
        assertThat(secondCancel.getBody().error()).isEqualTo("INVALID_STATE");
    }

    private List<ResponseEntity<String>> runConcurrentBookings(int threads, java.util.function.IntFunction<CreateBookingRequest> requestFactory)
            throws Exception {
        ExecutorService executor = Executors.newFixedThreadPool(threads);
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<ResponseEntity<String>>> futures = new ArrayList<>();

        for (int i = 0; i < threads; i++) {
            final int index = i;
            futures.add(executor.submit(() -> {
                ready.countDown();
                start.await();
                return restTemplate.postForEntity("/api/bookings", requestFactory.apply(index), String.class);
            }));
        }

        ready.await();
        start.countDown();

        List<ResponseEntity<String>> results = new ArrayList<>();
        for (Future<ResponseEntity<String>> future : futures) {
            results.add(future.get());
        }
        executor.shutdown();
        return results;
    }

    private long countConfirmedBookings(long showtimeId) {
        return bookingRepository.findAll().stream()
                .filter(b -> b.getShowtime().getId().equals(showtimeId) && "CONFIRMED".equals(b.getStatus()))
                .count();
    }

    private int sumConfirmedQuantity(long showtimeId) {
        return bookingRepository.findAll().stream()
                .filter(b -> b.getShowtime().getId().equals(showtimeId) && "CONFIRMED".equals(b.getStatus()))
                .mapToInt(Booking::getQuantity)
                .sum();
    }

    private void assertAllConfirmedHavePaymentRef(long showtimeId) {
        List<Booking> confirmed = bookingRepository.findAll().stream()
                .filter(b -> b.getShowtime().getId().equals(showtimeId) && "CONFIRMED".equals(b.getStatus()))
                .toList();
        assertThat(confirmed).allSatisfy(b -> assertThat(b.getPaymentRef()).isNotBlank());
    }
}
