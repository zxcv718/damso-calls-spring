package com.damso.calls.batch;

import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.batch.core.job.Job;
import org.springframework.batch.core.job.parameters.JobParametersBuilder;
import org.springframework.batch.core.launch.JobOperator;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneOffset;

@Component
public class DailyCallReportScheduler {

    private static final Logger log = LoggerFactory.getLogger(DailyCallReportScheduler.class);

    private final JobOperator jobOperator;
    private final Job dailyCallReportJob;
    private final Clock clock;

    public DailyCallReportScheduler(JobOperator jobOperator, Job dailyCallReportJob, Clock clock) {
        this.jobOperator = jobOperator;
        this.dailyCallReportJob = dailyCallReportJob;
        this.clock = clock;
    }

    /**
     * 매일 01:00 UTC — 전일 결산. lockAtMostFor는 원본 Redis EX TTL 대응.
     * cron은 프로퍼티로 외부화 — 테스트에서는 "-"로 비활성 (하드코딩 시 01:00 정각에 뜬 테스트 컨텍스트가 실발화).
     * 주의: 락은 Spring 프록시 경유 호출에만 걸린다 — 직접 new/자기 호출은 락 우회이고,
     * 락 획득 실패(lockAtLeastFor 창 포함)는 조용한 no-op이다 (수동 트리거를 붙일 땐 이 두 가지를 감안할 것).
     */
    @Scheduled(cron = "${damso.calls.report-cron:0 0 1 * * *}", zone = "UTC")
    @SchedulerLock(name = "dailyCallReportJob", lockAtMostFor = "30m", lockAtLeastFor = "1m")
    public void runDailyReport() throws Exception {
        LocalDate reportDate = LocalDate.ofInstant(clock.instant(), ZoneOffset.UTC).minusDays(1);
        log.info("daily call report triggered reportDate={}", reportDate);
        var execution = jobOperator.start(dailyCallReportJob, new JobParametersBuilder()
                .addString("reportDate", reportDate.toString())
                .addString("runAt", clock.instant().toString())
                .toJobParameters());
        log.info("daily call report finished reportDate={} exitStatus={}",
                reportDate, execution.getExitStatus().getExitCode());
    }
}
