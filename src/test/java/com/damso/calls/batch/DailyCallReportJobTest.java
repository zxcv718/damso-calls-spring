package com.damso.calls.batch;

import com.damso.calls.call.Call;
import com.damso.calls.call.CallRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.batch.core.job.parameters.JobParameters;
import org.springframework.batch.core.job.parameters.JobParametersBuilder;
import org.springframework.batch.test.JobLauncherTestUtils;
import org.springframework.batch.test.JobRepositoryTestUtils;
import org.springframework.batch.test.context.SpringBatchTest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBatchTest
@SpringBootTest
class DailyCallReportJobTest {

    private static final Instant DAY_START = Instant.parse("2026-07-22T00:00:00Z");
    private static final LocalDate REPORT_DATE = LocalDate.parse("2026-07-22");

    @Autowired
    JobLauncherTestUtils jobLauncherTestUtils;

    @Autowired
    CallRepository callRepository;

    @Autowired
    DailyCallReportRepository reportRepository;

    @Autowired
    JobRepositoryTestUtils jobRepositoryTestUtils;

    @AfterEach
    void tearDown() {
        jobRepositoryTestUtils.removeJobExecutions(); // Batch 메타데이터는 공유 컨텍스트 H2에 잔존 — 테스트 간 격리
        reportRepository.deleteAll();
        callRepository.deleteAll();
    }

    /** runAt은 실행마다 유일 — 같은 값 재사용 시 JobInstanceAlreadyCompleteException (런치 레벨 제약) */
    private JobParameters params(String reportDate) {
        return new JobParametersBuilder()
                .addString("reportDate", reportDate)
                .addString("runAt", java.util.UUID.randomUUID().toString())
                .toJobParameters();
    }

    private void seedCalls() {
        // ward-1은 3/2/1/90 — 프로세서의 동형 int 슬롯(total↔completed 등) 스왑이 값 퇴화로 숨지 않게
        Call done1 = Call.ring("g-1", "ward-1", null, null, "r1", DAY_START.plusSeconds(100));
        done1.answer(DAY_START.plusSeconds(103));
        done1.end(DAY_START.plusSeconds(163));
        callRepository.save(done1);
        Call done2 = Call.ring("g-1", "ward-1", null, null, "r2", DAY_START.plusSeconds(200));
        done2.answer(DAY_START.plusSeconds(205));
        done2.end(DAY_START.plusSeconds(235));
        callRepository.save(done2);
        Call missed1 = Call.ring("g-1", "ward-1", null, null, "r3", DAY_START.plusSeconds(300));
        missed1.end(DAY_START.plusSeconds(330));
        callRepository.save(missed1);
        Call missed2 = Call.ring("g-1", "ward-2", null, null, "r4", DAY_START.plusSeconds(400));
        missed2.end(DAY_START.plusSeconds(430));
        callRepository.save(missed2);
    }

    @Test
    void 전일_통화를_수신자별로_결산한다() throws Exception {
        seedCalls();

        var execution = jobLauncherTestUtils.launchJob(params("2026-07-22"));

        assertThat(execution.getExitStatus().getExitCode()).isEqualTo("COMPLETED");
        List<DailyCallReport> reports = reportRepository.findByReportDate(REPORT_DATE);
        assertThat(reports).hasSize(2);
        DailyCallReport ward1 = reports.stream()
                .filter(r -> r.getCalleeIdentity().equals("ward-1")).findFirst().orElseThrow();
        assertThat(ward1.getTotalCalls()).isEqualTo(3);
        assertThat(ward1.getCompletedCalls()).isEqualTo(2);
        assertThat(ward1.getMissedCalls()).isEqualTo(1);
        assertThat(ward1.getTotalDurationSeconds()).isEqualTo(90L);
        DailyCallReport ward2 = reports.stream()
                .filter(r -> r.getCalleeIdentity().equals("ward-2")).findFirst().orElseThrow();
        assertThat(ward2.getTotalCalls()).isEqualTo(1);
        assertThat(ward2.getCompletedCalls()).isZero();
        assertThat(ward2.getMissedCalls()).isEqualTo(1);
        assertThat(ward2.getTotalDurationSeconds()).isZero();
    }

    @Test
    void 같은_날짜를_재실행해도_리포트는_중복되지_않고_다른_날짜는_보존된다() throws Exception { // 멱등 + 삭제 스코프
        seedCalls();
        reportRepository.save(new DailyCallReport(REPORT_DATE.minusDays(1), "ward-1",
                5, 5, 0, 900L, DAY_START));

        var first = jobLauncherTestUtils.launchJob(params("2026-07-22"));
        var second = jobLauncherTestUtils.launchJob(params("2026-07-22"));

        assertThat(first.getExitStatus().getExitCode()).isEqualTo("COMPLETED"); // 1차 실패가 멱등 검증을 무의미하게 만들지 않게
        assertThat(second.getExitStatus().getExitCode()).isEqualTo("COMPLETED");
        assertThat(reportRepository.findByReportDate(REPORT_DATE)).hasSize(2);
        // 삭제 Step이 날짜 스코프를 지키는지 — deleteAll()로 바꾸면 이 어서션이 잡는다
        assertThat(reportRepository.findByReportDate(REPORT_DATE.minusDays(1))).hasSize(1);
    }

    @Test
    void 대상_콜이_없으면_빈_결산으로_완료된다() throws Exception {
        var execution = jobLauncherTestUtils.launchJob(params("2026-07-22"));

        assertThat(execution.getExitStatus().getExitCode()).isEqualTo("COMPLETED");
        assertThat(reportRepository.findByReportDate(REPORT_DATE)).isEmpty();
    }
}
