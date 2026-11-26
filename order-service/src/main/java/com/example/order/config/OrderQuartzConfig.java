package com.example.order.config;

import com.example.order.scheduler.job.PendingOrdersExpirationJob;
import org.quartz.CronScheduleBuilder;
import org.quartz.JobBuilder;
import org.quartz.JobDetail;
import org.quartz.JobKey;
import org.quartz.SimpleScheduleBuilder;
import org.quartz.Trigger;
import org.quartz.TriggerBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.TimeZone;

@Configuration
public class OrderQuartzConfig {

    public static final String GROUP_ORDERS = "orders-maintenance";
    public static final JobKey EXPIRATION_JOB_KEY = JobKey.jobKey("pendingOrdersExpirationJob", GROUP_ORDERS);

    @Bean
    public JobDetail pendingOrdersExpirationJobDetail() {
        return JobBuilder.newJob(PendingOrdersExpirationJob.class)
                .withIdentity(EXPIRATION_JOB_KEY)
                .withDescription("Скасування прострочених PENDING замовлень та повернення активів")
                .usingJobData(PendingOrdersExpirationJob.KEY_MAX_AGE_MINUTES, 60)
                .usingJobData(PendingOrdersExpirationJob.KEY_BATCH_LIMIT, 50)
                .storeDurably()
                .build();
    }

    @Bean
    public Trigger frequentOrderExpirationTrigger(JobDetail pendingOrdersExpirationJobDetail) {
        return TriggerBuilder.newTrigger()
                .forJob(pendingOrdersExpirationJobDetail)
                .withIdentity("frequentOrderExpirationTrigger", GROUP_ORDERS)
                .withDescription("Часта перевірка замовлень кожні 15 хвилин")
                .usingJobData(PendingOrdersExpirationJob.KEY_MAX_AGE_MINUTES, 30)
                .withSchedule(SimpleScheduleBuilder.simpleSchedule()
                        .withIntervalInMinutes(15)
                        .repeatForever()
                        .withMisfireHandlingInstructionNextWithRemainingCount())
                .build();
    }

    @Bean
    public Trigger nightlyDeepOrderCleanupTrigger(JobDetail pendingOrdersExpirationJobDetail) {
        return TriggerBuilder.newTrigger()
                .forJob(pendingOrdersExpirationJobDetail)
                .withIdentity("nightlyDeepOrderCleanupTrigger", GROUP_ORDERS)
                .withDescription("Нічне глибоке очищення замовлень о 03:00 за Києвом")
                .usingJobData(PendingOrdersExpirationJob.KEY_MAX_AGE_MINUTES, 1440)
                .usingJobData(PendingOrdersExpirationJob.KEY_BATCH_LIMIT, 500)
                .withSchedule(CronScheduleBuilder.cronSchedule("0 0 3 * * ?")
                        .inTimeZone(TimeZone.getTimeZone("Europe/Kyiv"))
                        .withMisfireHandlingInstructionDoNothing())
                .build();
    }
}