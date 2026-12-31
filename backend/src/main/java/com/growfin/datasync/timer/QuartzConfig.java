package com.growfin.datasync.timer;

import org.quartz.JobBuilder;
import org.quartz.JobDetail;
import org.quartz.SimpleScheduleBuilder;
import org.quartz.Trigger;
import org.quartz.TriggerBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Tells Quartz what to run, and how often. */
@Configuration
public class QuartzConfig {

    /** What to run. */
    // Run SyncTimerJob
    @Bean
    public JobDetail syncTimerDetail() {
        return JobBuilder.newJob(SyncTimerJob.class)
                .withIdentity("sync-timer")
                .storeDurably()
                .build();
    }

    /** When to run it: every minute. */
    // input si teh JobDetial created above
    @Bean
    public Trigger syncTimerTrigger(JobDetail syncTimerDetail) {
        return TriggerBuilder.newTrigger()
                .forJob(syncTimerDetail)
                .withSchedule(SimpleScheduleBuilder.repeatMinutelyForever())
                .build();
    }
}

/*
 * App starts
 * ▼
 * Spring calls syncTimerDetail() → JobDetail
 * ▼
 * Spring calls syncTimerTrigger(detail) → Trigger
 * ▼
 * Spring Boot gives both to the Quartz scheduler
 * ▼
 * Quartz starts the clock
 * ▼
 * Every minute: Quartz creates a SyncTimerJob and calls execute()
 * ▼
 * startDueSyncs() and resendStuckJobs()
 */