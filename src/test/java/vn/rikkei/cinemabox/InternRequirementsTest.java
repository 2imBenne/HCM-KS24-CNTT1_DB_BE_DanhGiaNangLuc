package vn.rikkei.cinemabox;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Timestamp;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class InternRequirementsTest {

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper objectMapper;

    @BeforeEach
    void prepareIndependentData() {
        // Dữ liệu riêng; mỗi test rollback để không ảnh hưởng test API mẫu.
        for (String table : List.of("bookings", "showtimes", "customers", "rooms", "movies")) {
            jdbc.update("DELETE FROM " + table);
        }
        jdbc.update("""
                INSERT INTO movies (id, title, genre, duration_min, age_rating, release_date) VALUES
                (101, 'Zeta', 'ACTION', 120, 'T16', '2026-01-01'),
                (102, 'Omega', 'ACTION', 130, 'T18', '2026-01-01'),
                (103, 'Alpha', 'DRAMA', 100, 'T18', '2026-01-01'),
                (104, 'Family', 'ANIMATION', 90, 'P', '2026-01-01'),
                (105, 'Beta', 'ACTION', 110, 'T16', '2026-01-01')
                """);
        jdbc.update("""
                INSERT INTO rooms (id, name, total_seats) VALUES
                (101, 'Room A', 50), (102, 'Room B', 50)
                """);
        jdbc.update("""
                INSERT INTO customers (id, full_name, email) VALUES
                (101, 'Customer A', 'a@test.example'), (102, 'Customer B', 'b@test.example')
                """);
        jdbc.update("""
                INSERT INTO showtimes (id, movie_id, room_id, start_time, price, available_seats) VALUES
                (201, 101, 101, '2026-12-04 00:00:00', 110000, 7),
                (202, 101, 102, '2026-12-06 23:59:59.999', 120000, 0),
                (203, 101, 101, '2026-12-07 00:00:00', 130000, 8),
                (204, 101, 101, '2026-12-03 23:59:59.999', 100000, 9),
                (205, 102, 102, '2026-12-05 00:00:00', 140000, 10),
                (206, 102, 101, '2026-12-05 00:00:00', 150000, 11),
                (207, 103, 101, '2026-12-05 12:00:00', 160000, 12),
                (208, 102, 101, '2026-12-05 23:59:59.999', 170000, 13),
                (209, 102, 101, '2026-12-06 00:00:00', 180000, 14)
                """);
        jdbc.update("""
                INSERT INTO bookings
                    (id, customer_id, showtime_id, quantity, total_amount, status, payment_ref, created_at)
                VALUES
                (301, 101, 205, 1, 140000, 'CONFIRMED', 'TEST-301', '2026-11-01 10:00:00'),
                (302, 102, 206, 2, 300000, 'CONFIRMED', 'TEST-302', '2026-12-06 10:00:00'),
                (303, 101, 207, 3, 480000, 'CONFIRMED', 'TEST-303', '2026-12-04 10:00:00'),
                (304, 102, 208, 4, 680000, 'CONFIRMED', 'TEST-304', '2026-12-05 10:00:00'),
                (305, 101, 201, 5, 550000, 'CONFIRMED', 'TEST-305', '2026-12-05 10:00:00'),
                (306, 101, 209, 1, 180000, 'CONFIRMED', 'TEST-306', '2026-12-05 10:00:00'),
                (307, 101, 205, 2, 280000, 'CANCELLED', NULL, '2026-12-05 10:00:00')
                """);
    }

    @Test
    void i1FiltersRatingsAndSortsByRatingThenTitle() throws Exception {
        List<Map<String, Object>> rows = query("i1_phim_tuoi_lon.sql");

        assertColumns(rows, "TITLE", "AGE_RATING", "DURATION_MIN");
        assertThat(rows).extracting(row -> row.get("TITLE"))
                .containsExactly("Alpha", "Omega", "Beta", "Zeta");
        assertThat(rows).extracting(row -> row.get("AGE_RATING"))
                .containsExactly("T18", "T18", "T16", "T16");
        assertThat(rows).extracting(row -> row.get("DURATION_MIN"))
                .containsExactly(100, 130, 110, 120);
    }

    @Test
    void i2FiltersActionUsesExclusiveUpperBoundAndSortsTiesByRoom() throws Exception {
        List<Map<String, Object>> rows = query("i2_suat_phim_hanh_dong.sql");

        assertColumns(rows, "TITLE", "ROOM_NAME", "START_TIME");
        assertThat(rows).extracting(row -> row.get("TITLE"))
                .containsExactly("Zeta", "Omega", "Omega", "Omega", "Omega", "Zeta");
        assertThat(rows).extracting(row -> row.get("ROOM_NAME"))
                .containsExactly("Room A", "Room A", "Room B", "Room A", "Room A", "Room B");
        assertThat(rows).extracting(row -> row.get("START_TIME"))
                .containsExactly(
                        Timestamp.valueOf("2026-12-04 00:00:00"),
                        Timestamp.valueOf("2026-12-05 00:00:00"),
                        Timestamp.valueOf("2026-12-05 00:00:00"),
                        Timestamp.valueOf("2026-12-05 23:59:59.999"),
                        Timestamp.valueOf("2026-12-06 00:00:00"),
                        Timestamp.valueOf("2026-12-06 23:59:59.999"));
    }

    @Test
    void i3UsesShowtimeDateExcludesCancelledAndSortsTiesByBookingId() throws Exception {
        List<Map<String, Object>> rows = query("i3_ve_ngay_05_12.sql");

        assertColumns(rows, "BOOKING_ID", "FULL_NAME", "TITLE", "START_TIME", "QUANTITY");
        assertThat(rows).extracting(row -> row.get("BOOKING_ID"))
                .containsExactly(301L, 302L, 303L, 304L);
        assertThat(rows).extracting(row -> row.get("FULL_NAME"))
                .containsExactly("Customer A", "Customer B", "Customer A", "Customer B");
        assertThat(rows).extracting(row -> row.get("TITLE"))
                .containsExactly("Omega", "Omega", "Alpha", "Omega");
        assertThat(rows).extracting(row -> row.get("QUANTITY")).containsExactly(1, 2, 3, 4);
        assertThat(rows.get(0).get("START_TIME")).isEqualTo(Timestamp.valueOf("2026-12-05 00:00:00"));
        assertThat(rows.get(3).get("START_TIME")).isEqualTo(Timestamp.valueOf("2026-12-05 23:59:59.999"));
    }

    @Test
    void showtimesReturnsOnlyRequestedMovieSortedWithExactlyFiveFields() throws Exception {
        String json = mvc.perform(get("/api/movies/101/showtimes"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);

        JsonNode body = objectMapper.readTree(json);
        assertThat(body.isArray()).isTrue();
        assertThat(body.size()).isEqualTo(4);
        long[] ids = {204, 201, 202, 203};
        String[] rooms = {"Room A", "Room A", "Room B", "Room A"};
        String[] times = {"2026-12-03T23:59:59", "2026-12-04T00:00:00",
                "2026-12-06T23:59:59", "2026-12-07T00:00:00"};
        long[] prices = {100000, 110000, 120000, 130000};
        int[] seats = {9, 7, 0, 8};
        for (int i = 0; i < body.size(); i++) {
            JsonNode item = body.get(i);
            assertThat(item.size()).isEqualTo(5);
            assertThat(item.get("id").asLong()).isEqualTo(ids[i]);
            assertThat(item.get("roomName").asText()).isEqualTo(rooms[i]);
            assertThat(item.get("startTime").asText()).isEqualTo(times[i]);
            assertThat(item.get("price").asLong()).isEqualTo(prices[i]);
            assertThat(item.get("availableSeats").asInt()).isEqualTo(seats[i]);
        }
    }

    @Test
    void movieWithoutShowtimesReturnsEmptyArray() throws Exception {
        mvc.perform(get("/api/movies/104/showtimes"))
                .andExpect(status().isOk())
                .andExpect(content().json("[]"));
    }

    @Test
    void missingMovieReturnsCommonNotFoundError() throws Exception {
        mvc.perform(get("/api/movies/9999/showtimes"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.error").value("NOT_FOUND"))
                .andExpect(jsonPath("$.message").value("Không tìm thấy phim id=9999"))
                .andExpect(jsonPath("$.path").value("/api/movies/9999/showtimes"))
                .andExpect(jsonPath("$.timestamp").isNotEmpty())
                .andExpect(jsonPath("$.details").isEmpty());
    }

    @Test
    void invalidMovieIdReturnsBadRequestInsteadOfInternalError() throws Exception {
        for (String id : List.of("abc", "9223372036854775808")) {
            mvc.perform(get("/api/movies/{id}/showtimes", id))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.status").value(400))
                    .andExpect(jsonPath("$.error").value("BAD_REQUEST"))
                    .andExpect(jsonPath("$.path").value("/api/movies/" + id + "/showtimes"))
                    .andExpect(jsonPath("$.details").isEmpty());
        }
    }

    private List<Map<String, Object>> query(String fileName) throws Exception {
        return jdbc.queryForList(Files.readString(Path.of("sql", "intern", fileName), StandardCharsets.UTF_8));
    }

    private void assertColumns(List<Map<String, Object>> rows, String... columns) {
        assertThat(rows).isNotEmpty();
        assertThat(rows.get(0).keySet()).containsExactly(columns);
    }
}
