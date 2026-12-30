package com.turfballers;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.flyway.FlywayMigrationStrategy;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpMethod;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.*;
import java.util.concurrent.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;

/** Runs against a real MySQL database that is wiped on start, so its name must end in _test. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(ApplicationTests.CleanDatabase.class)
class ApplicationTests {
    private static final String EMAIL = "admin@example.test";
    private static final String PASSWORD = "Test-Only-Password-1";
    private static final LocalDate TODAY = LocalDate.now(ZoneId.of("Asia/Kolkata"));

    @TestConfiguration
    static class CleanDatabase {
        @Bean
        FlywayMigrationStrategy cleanThenMigrate() {
            return (Flyway flyway) -> {
                flyway.clean();
                flyway.migrate();
            };
        }
    }

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        String url = Optional.ofNullable(System.getenv("TEST_DB_URL"))
                .orElse("jdbc:mysql://127.0.0.1:3306/turfballers_test");
        if (!url.split("\\?")[0].endsWith("_test")) {
            throw new IllegalStateException("TEST_DB_URL must point at a database ending in _test");
        }
        registry.add("spring.datasource.url", () -> url);
        registry.add("spring.flyway.clean-disabled", () -> "false");
        registry.add("app.admin.email", () -> EMAIL);
        registry.add("app.admin.password", () -> PASSWORD);
        registry.add("app.jwt.secret", () -> "test-only-signing-key-0123456789-abcdefgh");
        registry.add("app.rate-limit.login", () -> "1000");
        registry.add("app.rate-limit.public-booking", () -> "1000");
        registry.add("app.rate-limit.public-status", () -> "1000");
    }

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate db;

    private String token;

    private record Reply(int status, JsonNode body, byte[] bytes) {}

    @BeforeEach
    void reset() throws Exception {
        for (String table : List.of("attendance", "payments", "bookings", "members", "expenses", "activity_logs")) {
            db.execute("DELETE FROM " + table);
        }
        token = login(PASSWORD).body.get("token").asText();
    }

    // ---- helpers ----

    private Reply call(String method, String url, Object body, String bearer, String ip) throws Exception {
        MockHttpServletRequestBuilder builder = request(HttpMethod.valueOf(method), url);
        if (bearer != null) builder.header("Authorization", "Bearer " + bearer);
        if (body != null) builder.contentType("application/json").content(json.writeValueAsString(body));
        if (ip != null) builder.with(r -> { r.setRemoteAddr(ip); return r; });
        MvcResult result = mvc.perform(builder).andReturn();
        byte[] bytes = result.getResponse().getContentAsByteArray();
        boolean isJson = String.valueOf(result.getResponse().getContentType()).contains("json");
        return new Reply(result.getResponse().getStatus(), isJson && bytes.length > 0 ? json.readTree(bytes) : null, bytes);
    }

    private Reply admin(String method, String url, Object body) throws Exception {
        return call(method, url, body, token, null);
    }

    private Reply open(String method, String url, Object body) throws Exception {
        return call(method, url, body, null, null);
    }

    private Reply login(String password) throws Exception {
        return open("POST", "/api/auth/login", Map.of("email", EMAIL, "password", password));
    }

    private static Map<String, Object> booking(LocalDate date, String start, String end, String phone, int amount) {
        return new HashMap<>(Map.of("customerName", "Customer " + phone, "phone", phone, "date", date.toString(),
                "startTime", start, "endTime", end, "amount", amount));
    }

    private JsonNode book(LocalDate date, String start, String end, String phone, int amount) throws Exception {
        Reply reply = admin("POST", "/api/bookings", booking(date, start, end, phone, amount));
        assertThat(reply.status).as(String.valueOf(reply.body)).isEqualTo(201);
        return reply.body;
    }

    private Reply publicBooking(LocalDate date, String start, String phone) throws Exception {
        return open("POST", "/api/public/bookings",
                Map.of("name", "Walk In", "phone", phone, "date", date.toString(), "startTime", start));
    }

    private Reply pay(long bookingId, int amount, String type) throws Exception {
        return admin("POST", "/api/payments",
                Map.of("bookingId", bookingId, "amount", amount, "method", "UPI", "type", type));
    }

    private static void money(JsonNode node, int expected) {
        assertThat(node.decimalValue()).isEqualByComparingTo(BigDecimal.valueOf(expected));
    }

    // ---- authentication and access ----

    @Test
    void loginRejectsWrongPasswordAndLogoutRevokesToken() throws Exception {
        assertThat(login("wrong-password").status).isEqualTo(401);
        assertThat(open("POST", "/api/auth/login", Map.of("email", "nobody@example.test", "password", "x")).status)
                .isEqualTo(401);
        assertThat(admin("GET", "/api/auth/me", null).status).isEqualTo(200);
        assertThat(admin("POST", "/api/auth/logout", null).status).isEqualTo(204);
        assertThat(admin("GET", "/api/auth/me", null).status).isEqualTo(401);
    }

    @Test
    void changingThePasswordRevokesOldSignIns() throws Exception {
        String next = "Another-Test-Password-2";
        assertThat(admin("POST", "/api/auth/change-password",
                Map.of("currentPassword", "wrong-one", "newPassword", next)).status).isEqualTo(400);
        assertThat(admin("POST", "/api/auth/change-password",
                Map.of("currentPassword", PASSWORD, "newPassword", "\u00e9".repeat(40))).status).isEqualTo(400);
        assertThat(admin("POST", "/api/auth/change-password",
                Map.of("currentPassword", PASSWORD, "newPassword", next)).status).isEqualTo(204);
        assertThat(admin("GET", "/api/auth/me", null).status).isEqualTo(401);
        assertThat(login(PASSWORD).status).isEqualTo(401);

        token = login(next).body.get("token").asText();
        assertThat(admin("POST", "/api/auth/change-password",
                Map.of("currentPassword", next, "newPassword", PASSWORD)).status).isEqualTo(204);
    }

    @Test
    void passwordIsStoredHashed() {
        String hash = db.queryForObject("SELECT password_hash FROM admin_users", String.class);
        assertThat(hash).startsWith("$2").doesNotContain(PASSWORD);
    }

    @Test
    void adminApisAreClosedToThePublic() throws Exception {
        for (String url : List.of("/api/members", "/api/bookings", "/api/payments", "/api/attendance", "/api/expenses",
                "/api/dashboard/stats", "/api/reports/daily", "/api/settings", "/api/activity")) {
            assertThat(open("GET", url, null).status).as(url).isEqualTo(401);
            assertThat(call("GET", url, null, "not-a-token", null).status).as(url).isEqualTo(401);
        }
        assertThat(open("POST", "/api/auth/register", Map.of()).status).isEqualTo(401);
    }

    // ---- members ----

    @Test
    void duplicateMembersAreRefusedAndDeactivationKeepsTheRecord() throws Exception {
        Reply first = admin("POST", "/api/members",
                Map.of("fullName", "Asha", "phone", "+91 98765 00001", "email", "asha@example.test"));
        assertThat(first.status).isEqualTo(201);
        assertThat(first.body.get("phone").asText()).isEqualTo("9876500001");
        assertThat(admin("POST", "/api/members", Map.of("fullName", "B", "phone", "09876500001")).status).isEqualTo(409);
        assertThat(admin("POST", "/api/members",
                Map.of("fullName", "B", "phone", "9876500002", "email", "ASHA@example.test")).status).isEqualTo(409);
        assertThat(admin("POST", "/api/members", Map.of("fullName", "B", "phone", "123")).status).isEqualTo(400);

        long id = first.body.get("id").asLong();
        assertThat(admin("DELETE", "/api/members/" + id, null).status).isEqualTo(204);
        assertThat(admin("GET", "/api/members/" + id, null).body.at("/member/status").asText()).isEqualTo("INACTIVE");
        assertThat(admin("GET", "/api/members?search=asha", null).body.get("totalElements").asInt()).isEqualTo(1);
    }

    // ---- bookings ----

    @Test
    void confirmedBookingsCannotOverlap() throws Exception {
        LocalDate day = TODAY.plusDays(2);
        book(day, "10:00", "12:00", "9000000001", 1600);
        assertThat(admin("POST", "/api/bookings", booking(day, "11:00", "12:00", "9000000002", 800)).status)
                .isEqualTo(409);
        book(day, "12:00", "13:00", "9000000002", 800); // back to back is fine
        assertThat(admin("POST", "/api/bookings", booking(day, "10:30", "11:30", "9000000003", 800)).status)
                .as("not on the slot grid").isEqualTo(400);
    }

    @Test
    void publicRequestsStayPendingUntilApprovedAndOnlyOneCanBeApproved() throws Exception {
        LocalDate day = TODAY.plusDays(3);
        Reply one = publicBooking(day, "18:00", "9000000001");
        Reply two = publicBooking(day, "18:00", "9000000002");
        assertThat(one.status).isEqualTo(201);
        assertThat(two.status).as("pending requests reserve nothing").isEqualTo(201);
        assertThat(one.body.get("status").asText()).isEqualTo("PENDING");
        assertThat(one.body.has("memberId")).isFalse();
        assertThat(publicBooking(day, "18:00", "9000000001").status).as("same person, same slot").isEqualTo(409);

        List<Long> ids = db.queryForList("SELECT id FROM bookings ORDER BY id", Long.class);
        assertThat(admin("PUT", "/api/bookings/" + ids.get(0) + "/status", Map.of("status", "CONFIRMED")).status)
                .isEqualTo(200);
        assertThat(admin("PUT", "/api/bookings/" + ids.get(1) + "/status", Map.of("status", "CONFIRMED")).status)
                .isEqualTo(409);
        assertThat(admin("PUT", "/api/bookings/" + ids.get(1) + "/status", Map.of("status", "REJECTED")).status)
                .isEqualTo(200);
        assertThat(admin("PUT", "/api/bookings/" + ids.get(1) + "/status", Map.of("status", "CONFIRMED")).status)
                .as("rejected is final").isEqualTo(409);
        assertThat(publicBooking(day, "18:00", "9000000003").status).isEqualTo(409);

        Reply slots = open("GET", "/api/public/availability?date=" + day, null);
        for (JsonNode slot : slots.body) {
            assertThat(slot.get("available").asBoolean()).isEqualTo(!slot.get("startTime").asText().startsWith("18:"));
            assertThat(slot.size()).as("no customer details").isEqualTo(4);
        }
    }

    @Test
    void statusCheckNeedsBothReferenceAndMobile() throws Exception {
        String reference = publicBooking(TODAY.plusDays(1), "09:00", "9000000001").body.get("reference").asText();
        Reply ok = open("POST", "/api/public/bookings/status", Map.of("reference", reference, "phone", "9000000001"));
        assertThat(ok.status).isEqualTo(200);
        assertThat(ok.body.size()).isEqualTo(6);
        assertThat(open("POST", "/api/public/bookings/status",
                Map.of("reference", reference, "phone", "9000000009")).status).isEqualTo(404);
    }

    @Test
    void publicPriceComesFromTheServer() throws Exception {
        LocalDate saturday = TODAY.plusDays(1);
        while (saturday.getDayOfWeek() != DayOfWeek.SATURDAY) saturday = saturday.plusDays(1);
        money(publicBooking(saturday, "10:00", "9000000001").body.get("amount"), 1400);
        money(publicBooking(saturday.plusDays(2), "18:00", "9000000002").body.get("amount"), 1200);
        money(publicBooking(saturday.plusDays(2), "10:00", "9000000003").body.get("amount"), 800);
    }

    @Test
    void publicEndpointRejectsBotsAndPastDates() throws Exception {
        assertThat(open("POST", "/api/public/bookings", Map.of("name", "Bot", "phone", "9000000001",
                "date", TODAY.plusDays(1).toString(), "startTime", "10:00", "website", "spam")).status).isEqualTo(400);
        assertThat(publicBooking(TODAY.minusDays(1), "10:00", "9000000001").status).isEqualTo(400);
        assertThat(publicBooking(TODAY.plusDays(400), "10:00", "9000000001").status).isEqualTo(400);
    }

    @Test
    void simultaneousBookingsForOneSlotProduceExactlyOneConfirmation() throws Exception {
        LocalDate day = TODAY.plusDays(5);
        ExecutorService pool = Executors.newFixedThreadPool(8);
        CountDownLatch go = new CountDownLatch(1);
        List<Future<Integer>> results = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            String phone = "900000100" + i;
            results.add(pool.submit(() -> {
                go.await();
                return admin("POST", "/api/bookings", booking(day, "20:00", "21:00", phone, 800)).status;
            }));
        }
        go.countDown();
        List<Integer> statuses = new ArrayList<>();
        for (Future<Integer> f : results) statuses.add(f.get(60, TimeUnit.SECONDS));
        pool.shutdown();
        assertThat(statuses).filteredOn(s -> s == 201).hasSize(1);
        assertThat(statuses).filteredOn(s -> s == 409).hasSize(7);
    }

    // ---- payments ----

    @Test
    void partialPaymentsRefundsAndDerivedStatus() throws Exception {
        long id = book(TODAY.plusDays(1), "10:00", "12:00", "9000000001", 2000).get("id").asLong();

        Reply p = pay(id, 500, "PAYMENT");
        money(p.body.get("balance"), 1500);
        assertThat(p.body.get("paymentStatus").asText()).isEqualTo("PARTIALLY_PAID");
        money(pay(id, 700, "PAYMENT").body.get("balance"), 800);
        assertThat(pay(id, 801, "PAYMENT").status).as("overpayment").isEqualTo(409);
        p = pay(id, 800, "PAYMENT");
        money(p.body.get("balance"), 0);
        assertThat(p.body.get("paymentStatus").asText()).isEqualTo("PAID");
        assertThat(pay(id, 1, "PAYMENT").status).isEqualTo(409);

        Map<String, Object> cheaper = booking(TODAY.plusDays(1), "10:00", "12:00", "9000000001", 1500);
        assertThat(admin("PUT", "/api/bookings/" + id, cheaper).status).as("below amount paid").isEqualTo(409);

        assertThat(admin("PUT", "/api/bookings/" + id + "/status", Map.of("status", "CANCELLED")).status).isEqualTo(200);
        assertThat(pay(id, 2001, "REFUND").status).isEqualTo(409);
        p = pay(id, 2000, "REFUND");
        assertThat(p.body.get("paymentStatus").asText()).isEqualTo("REFUNDED");
        money(p.body.get("paid"), 0);
        assertThat(admin("GET", "/api/payments/booking/" + id, null).body).as("history is kept").hasSize(4);
        assertThat(admin("DELETE", "/api/payments/1", null).status).isIn(404, 405);

        long paymentId = db.queryForObject("SELECT MIN(id) FROM payments", Long.class);
        assertThat(admin("GET", "/api/payments/" + paymentId + "/receipt", null).body.at("/booking/reference").asText())
                .startsWith("TB-");
    }

    // ---- attendance ----

    @Test
    void attendanceIsRecordedOncePerBooking() throws Exception {
        long past = book(TODAY.minusDays(1), "10:00", "11:00", "9000000001", 800).get("id").asLong();
        long future = book(TODAY.plusDays(1), "10:00", "11:00", "9000000001", 800).get("id").asLong();
        Map<String, Object> present = Map.of("bookingId", past, "status", "PRESENT");
        Reply first = admin("POST", "/api/attendance", present);
        assertThat(first.status).isEqualTo(201);
        assertThat(admin("POST", "/api/attendance", present).status).isEqualTo(409);
        assertThat(admin("POST", "/api/attendance", Map.of("bookingId", future, "status", "PRESENT")).status)
                .isEqualTo(409);
        Reply fixed = admin("PUT", "/api/attendance/" + first.body.get("id").asLong(),
                Map.of("bookingId", past, "status", "ABSENT"));
        assertThat(fixed.body.get("status").asText()).isEqualTo("ABSENT");
    }

    // ---- expenses, dashboard, reports ----

    @Test
    void expensesDashboardAndReportsAddUp() throws Exception {
        long id = book(TODAY, "06:00", "07:00", "9000000001", 1000).get("id").asLong();
        pay(id, 600, "PAYMENT");
        long cancelled = book(TODAY, "07:00", "08:00", "9000000002", 500).get("id").asLong();
        admin("PUT", "/api/bookings/" + cancelled + "/status", Map.of("status", "CANCELLED"));

        Map<String, Object> expense = new HashMap<>(Map.of("description", "Floodlight repair", "amount", 250,
                "date", TODAY.toString(), "category", "MAINTENANCE", "paymentMethod", "CASH"));
        long keep = admin("POST", "/api/expenses", expense).body.get("id").asLong();
        expense.put("amount", 999);
        long voided = admin("POST", "/api/expenses", expense).body.get("id").asLong();
        assertThat(admin("DELETE", "/api/expenses/" + voided, Map.of("reason", "typo")).status).isEqualTo(204);
        expense.put("amount", 300);
        assertThat(admin("PUT", "/api/expenses/" + keep, expense).status).isEqualTo(200);
        assertThat(db.queryForObject("SELECT COUNT(*) FROM expenses", Integer.class)).isEqualTo(2);
        assertThat(db.queryForObject("SELECT COUNT(*) FROM activity_logs WHERE entity_type='EXPENSE'", Integer.class))
                .isEqualTo(4);

        JsonNode stats = admin("GET", "/api/dashboard/stats", null).body;
        assertThat(stats.get("totalMembers").asInt()).isEqualTo(2);
        assertThat(stats.get("totalBookings").asInt()).isEqualTo(2);
        assertThat(stats.get("cancelledBookings").asInt()).isEqualTo(1);
        money(stats.get("totalBookingValue"), 1000);
        money(stats.get("amountCollected"), 600);
        money(stats.get("pendingPayments"), 400);
        money(stats.get("totalExpenses"), 300);
        money(stats.get("netIncome"), 300);

        for (String period : List.of("daily", "weekly", "monthly")) {
            JsonNode report = admin("GET", "/api/reports/" + period, null).body;
            assertThat(report.get("bookings").asInt()).as(period).isEqualTo(2);
            assertThat(report.get("cancellations").asInt()).isEqualTo(1);
            money(report.get("netIncome"), 300);
            Reply pdf = admin("GET", "/api/reports/" + period + "?format=pdf", null);
            assertThat(new String(pdf.bytes, 0, 4)).isEqualTo("%PDF");
            Reply excel = admin("GET", "/api/reports/" + period + "?format=xlsx", null);
            assertThat(new String(excel.bytes, 0, 2)).isEqualTo("PK");
        }
    }

    @Test
    void settingsChangeTheSlotGridAndPrices() throws Exception {
        Map<String, Object> settings = new HashMap<>(Map.of("turfName", "TURF-BALLERS", "openTime", "06:00",
                "closeTime", "23:00", "slotMinutes", 30, "weekdayRate", 800, "peakRate", 1200, "weekendRate", 1400,
                "peakStart", "17:00", "maxDaysAhead", 60));
        assertThat(admin("PUT", "/api/settings", settings).status).isEqualTo(200);
        assertThat(open("GET", "/api/public/availability?date=" + TODAY.plusDays(1), null).body).hasSize(34);
        settings.put("slotMinutes", 60);
        assertThat(admin("PUT", "/api/settings", settings).status).isEqualTo(200);
    }

    @Test
    void corsAllowsOnlyTheConfiguredOrigin() throws Exception {
        for (var entry : Map.of("http://localhost:3000", 200, "https://evil.example", 403).entrySet()) {
            MvcResult result = mvc.perform(request(HttpMethod.OPTIONS, "/api/members")
                    .header("Origin", entry.getKey())
                    .header("Access-Control-Request-Method", "GET")).andReturn();
            assertThat(result.getResponse().getStatus()).as(entry.getKey()).isEqualTo(entry.getValue());
        }
    }
}
