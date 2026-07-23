package com.damso.calls.batch;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.batch.core.job.Job;
import org.springframework.batch.core.job.parameters.JobParameters;
import org.springframework.batch.core.launch.JobOperator;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class DailyCallReportSchedulerTest {

    @Test
    void 전일_날짜로_결산_잡을_기동한다() throws Exception {
        JobOperator jobOperator = mock(JobOperator.class);
        Job job = mock(Job.class);
        when(jobOperator.start(eq(job), any()))
                .thenReturn(mock(org.springframework.batch.core.job.JobExecution.class, RETURNS_DEEP_STUBS));
        Clock fixed = Clock.fixed(Instant.parse("2026-07-23T01:00:00Z"), ZoneOffset.UTC);
        DailyCallReportScheduler scheduler = new DailyCallReportScheduler(jobOperator, job, fixed);

        scheduler.runDailyReport();

        ArgumentCaptor<JobParameters> captor = ArgumentCaptor.forClass(JobParameters.class);
        verify(jobOperator).start(eq(job), captor.capture());
        assertThat(captor.getValue().getString("reportDate")).isEqualTo("2026-07-22"); // 전일
        assertThat(captor.getValue().getString("runAt")).isEqualTo("2026-07-23T01:00:00Z"); // 주입 Clock 사용 고정
    }
}
