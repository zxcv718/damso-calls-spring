package com.damso.calls.batch;

import com.damso.calls.call.CallHistoryMapper;
import com.damso.calls.call.dto.DailyCallAggregateRow;
import org.springframework.batch.core.configuration.annotation.StepScope;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.batch.core.job.Job;
import org.springframework.batch.core.job.builder.JobBuilder;
import org.springframework.batch.core.job.parameters.DefaultJobParametersValidator;
import org.springframework.batch.core.repository.JobRepository;
import org.springframework.batch.core.step.Step;
import org.springframework.batch.core.step.builder.StepBuilder;
import org.springframework.batch.infrastructure.item.ItemProcessor;
import org.springframework.batch.infrastructure.item.ItemReader;
import org.springframework.batch.infrastructure.item.ItemWriter;
import org.springframework.batch.infrastructure.item.support.ListItemReader;
import org.springframework.batch.infrastructure.repeat.RepeatStatus;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.transaction.PlatformTransactionManager;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;

/**
 * 일별 통화 결산 Job — 삭제 Step(멱등의 절반) → 집계 Step(청크).
 * JobParameters: reportDate(식별) + runAt(식별) — 매 실행 새 JobInstance,
 * 같은 날짜 재실행의 멱등은 삭제-후-삽입이 보장한다.
 */
@Configuration
public class DailyCallReportJobConfig {

    private static final Logger log = LoggerFactory.getLogger(DailyCallReportJobConfig.class);

    @Bean
    public Job dailyCallReportJob(JobRepository jobRepository, Step deleteReportStep, Step aggregateReportStep) {
        return new JobBuilder("dailyCallReportJob", jobRepository)
                .validator(new DefaultJobParametersValidator(
                        new String[]{"reportDate", "runAt"}, new String[]{}))
                .start(deleteReportStep)
                .next(aggregateReportStep)
                .build();
    }

    @Bean
    public Step deleteReportStep(JobRepository jobRepository, PlatformTransactionManager transactionManager,
                                 DailyCallReportRepository reportRepository) {
        return new StepBuilder("deleteReportStep", jobRepository)
                .tasklet((contribution, chunkContext) -> {
                    String reportDate = (String) chunkContext.getStepContext()
                            .getJobParameters().get("reportDate");
                    long deleted = reportRepository.deleteByReportDate(LocalDate.parse(reportDate));
                    log.info("daily report delete step reportDate={} deleted={}", reportDate, deleted);
                    return RepeatStatus.FINISHED;
                }, transactionManager)
                .build();
    }

    @Bean
    public Step aggregateReportStep(JobRepository jobRepository, PlatformTransactionManager transactionManager,
                                    ItemReader<DailyCallAggregateRow> dailyAggregateReader,
                                    ItemProcessor<DailyCallAggregateRow, DailyCallReport> dailyReportProcessor,
                                    ItemWriter<DailyCallReport> dailyReportWriter) {
        return new StepBuilder("aggregateReportStep", jobRepository)
                .<DailyCallAggregateRow, DailyCallReport>chunk(100)
                .reader(dailyAggregateReader)
                .processor(dailyReportProcessor)
                .writer(dailyReportWriter)
                .transactionManager(transactionManager)
                .build();
    }

    @Bean
    @StepScope
    public ItemReader<DailyCallAggregateRow> dailyAggregateReader(
            CallHistoryMapper callHistoryMapper,
            @Value("#{jobParameters['reportDate']}") String reportDate) {
        LocalDate date = LocalDate.parse(reportDate);
        Instant from = date.atStartOfDay(ZoneOffset.UTC).toInstant();
        Instant to = date.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant();
        return new ListItemReader<>(callHistoryMapper.aggregateDaily(from, to));
    }

    @Bean
    @StepScope
    public ItemProcessor<DailyCallAggregateRow, DailyCallReport> dailyReportProcessor(
            Clock clock,
            @Value("#{jobParameters['reportDate']}") String reportDate) {
        LocalDate date = LocalDate.parse(reportDate);
        return row -> new DailyCallReport(date, row.calleeIdentity(), row.totalCalls(),
                row.completedCalls(), row.missedCalls(), row.totalDurationSeconds(), clock.instant());
    }

    @Bean
    public ItemWriter<DailyCallReport> dailyReportWriter(DailyCallReportRepository reportRepository) {
        return chunk -> reportRepository.saveAll(chunk.getItems());
    }
}
