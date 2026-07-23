package com.damso.calls.batch;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.dao.DataIntegrityViolationException;

import java.time.Instant;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DataJpaTest
class DailyCallReportRepositoryTest {

    private static final LocalDate DATE = LocalDate.parse("2026-07-22");
    private static final Instant NOW = Instant.parse("2026-07-23T01:00:00Z");

    @Autowired
    DailyCallReportRepository repository;

    @Test
    void 날짜별_조회와_삭제가_동작한다() {
        repository.save(new DailyCallReport(DATE, "ward-1", 3, 2, 1, 120L, NOW));
        repository.save(new DailyCallReport(DATE, "ward-2", 1, 0, 1, 0L, NOW));
        repository.save(new DailyCallReport(DATE.minusDays(1), "ward-1", 5, 5, 0, 900L, NOW));

        assertThat(repository.findByReportDate(DATE)).hasSize(2);

        long deleted = repository.deleteByReportDate(DATE);

        assertThat(deleted).isEqualTo(2);
        assertThat(repository.findByReportDate(DATE)).isEmpty();
        assertThat(repository.findByReportDate(DATE.minusDays(1))).hasSize(1);
    }

    @Test
    void 같은_날짜_같은_수신자는_중복_저장할_수_없다() {
        repository.saveAndFlush(new DailyCallReport(DATE, "ward-1", 3, 2, 1, 120L, NOW));

        repository.save(new DailyCallReport(DATE, "ward-1", 9, 9, 0, 999L, NOW));

        assertThatThrownBy(repository::flush)
                .isInstanceOf(DataIntegrityViolationException.class);
    }
}
