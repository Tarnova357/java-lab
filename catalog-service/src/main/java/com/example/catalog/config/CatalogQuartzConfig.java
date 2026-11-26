package com.example.catalog.config;

import com.example.catalog.scheduler.job.StorageInventoryReportJob;
import org.quartz.CronScheduleBuilder;
import org.quartz.JobBuilder;
import org.quartz.JobDetail;
import org.quartz.JobKey;
import org.quartz.Trigger;
import org.quartz.TriggerBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.TimeZone;

@Configuration
public class CatalogQuartzConfig {

    public static final String GROUP_REPORTS = "inventory-reports";
    public static final JobKey REPORT_JOB_KEY = JobKey.jobKey("storageInventoryReportJob", GROUP_REPORTS);

    @Bean
    public JobDetail storageInventoryReportJobDetail() {
        return JobBuilder.newJob(StorageInventoryReportJob.class)
                .withIdentity(REPORT_JOB_KEY)
                .withDescription("Формування щоденного звіту залишків віртуальних активів")
                .usingJobData(StorageInventoryReportJob.KEY_LOW_STOCK_THRESHOLD, 5)
                .usingJobData(StorageInventoryReportJob.KEY_TIMEZONE, "Europe/Kyiv")
                .usingJobData(StorageInventoryReportJob.KEY_FORCE_OVERWRITE, false)
                .storeDurably()
                .build();
    }

    @Bean
    public Trigger dailyInventoryReportTrigger(JobDetail storageInventoryReportJobDetail) {
        return TriggerBuilder.newTrigger()
                .forJob(storageInventoryReportJobDetail)
                .withIdentity("dailyInventoryReportTrigger", GROUP_REPORTS)
                .withDescription("Щоденний запуск генерації звіту о 08:00 за Києвом")
                .usingJobData(StorageInventoryReportJob.KEY_LOW_STOCK_THRESHOLD, 10)
                .withSchedule(CronScheduleBuilder.cronSchedule("0 0 8 * * ?")
                        .inTimeZone(TimeZone.getTimeZone("Europe/Kyiv"))
                        .withMisfireHandlingInstructionFireAndProceed())
                .build();
    }
}