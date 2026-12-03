package com.example.catalog.config;

import com.example.catalog.batch.AssetCsvItemProcessor;
import com.example.catalog.batch.AssetCsvRow;
import com.example.catalog.batch.AssetImportSkipListener;
import com.example.catalog.batch.CsvRowValidationException;
import com.example.catalog.entity.VirtualAsset;
import com.example.catalog.repository.VirtualAssetRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.batch.core.ExitStatus;
import org.springframework.batch.core.configuration.annotation.StepScope;
import org.springframework.batch.core.job.Job;
import org.springframework.batch.core.job.builder.JobBuilder;
import org.springframework.batch.core.launch.JobOperator;
import org.springframework.batch.core.launch.support.TaskExecutorJobOperator;
import org.springframework.batch.core.listener.StepExecutionListener;
import org.springframework.batch.core.repository.JobRepository;
import org.springframework.batch.core.step.Step;
import org.springframework.batch.core.step.StepExecution;
import org.springframework.batch.core.step.builder.StepBuilder;
import org.springframework.batch.infrastructure.item.ExecutionContext;
import org.springframework.batch.infrastructure.item.ItemStreamReader;
import org.springframework.batch.infrastructure.item.data.RepositoryItemWriter;
import org.springframework.batch.infrastructure.item.data.builder.RepositoryItemWriterBuilder;
import org.springframework.batch.infrastructure.item.file.FlatFileItemReader;
import org.springframework.batch.infrastructure.item.file.FlatFileParseException;
import org.springframework.batch.infrastructure.item.file.builder.FlatFileItemReaderBuilder;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.task.SimpleAsyncTaskExecutor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.PlatformTransactionManager;

import java.util.List;

@Configuration
@RequiredArgsConstructor
public class AssetBatchConfig {

    public static final String BATCH_IDENTITY = "BATCH_IMPORT";
    public static final String JOB_NAME = "importVirtualAssetsJob";

    @Value("${app.batch.chunk-size:3}")
    private int chunkSize;

    @Value("${app.batch.skip-limit:5}")
    private int skipLimit;

    @Bean(name = "asyncJobOperator")
    @Primary
    public JobOperator asyncJobOperator(JobRepository jobRepository) throws Exception {
        TaskExecutorJobOperator operator = new TaskExecutorJobOperator();
        operator.setJobRepository(jobRepository);
        operator.setTaskExecutor(new SimpleAsyncTaskExecutor("batch-import-"));
        operator.afterPropertiesSet();
        return operator;
    }

    @Bean
    @StepScope
    public ItemStreamReader<AssetCsvRow> assetCsvItemReader(
            @Value("#{jobParameters['filePath']}") String filePath) {
        FlatFileItemReader<AssetCsvRow> delegate = new FlatFileItemReaderBuilder<AssetCsvRow>()
                .name("assetCsvItemReader")
                .resource(new FileSystemResource(filePath))
                .linesToSkip(1)
                .delimited()
                .names("name", "assetType", "amount", "platform", "unitPrice", "storageAccountId")
                .fieldSetMapper(fieldSet -> {
                    AssetCsvRow row = new AssetCsvRow();
                    row.setName(fieldSet.readString("name"));
                    row.setAssetType(fieldSet.readString("assetType"));
                    row.setAmount(fieldSet.readString("amount"));
                    row.setPlatform(fieldSet.readString("platform"));
                    row.setUnitPrice(fieldSet.readString("unitPrice"));
                    row.setStorageAccountId(fieldSet.readString("storageAccountId"));
                    return row;
                })
                .build();

        return new ItemStreamReader<>() {
            private long currentLine = 1L;

            @Override
            public AssetCsvRow read() throws Exception {
                currentLine++;
                AssetCsvRow row = delegate.read();
                if (row != null) {
                    row.setLineNumber(currentLine);
                }
                return row;
            }

            @Override
            public void open(ExecutionContext executionContext) {
                delegate.open(executionContext);
            }

            @Override
            public void update(ExecutionContext executionContext) {
                delegate.update(executionContext);
            }

            @Override
            public void close() {
                delegate.close();
            }
        };
    }

    @Bean
    public RepositoryItemWriter<VirtualAsset> assetRepositoryWriter(VirtualAssetRepository assetRepository) {
        return new RepositoryItemWriterBuilder<VirtualAsset>()
                .repository(assetRepository)
                .methodName("save")
                .build();
    }

    @Bean
    public StepExecutionListener batchIdentityStepListener() {
        return new StepExecutionListener() {
            @Override
            public void beforeStep(StepExecution stepExecution) {
                var auth = new UsernamePasswordAuthenticationToken(
                        BATCH_IDENTITY,
                        null,
                        List.of(new SimpleGrantedAuthority("ROLE_BATCH"))
                );
                SecurityContextHolder.getContext().setAuthentication(auth);
            }

            @Override
            public ExitStatus afterStep(StepExecution stepExecution) {
                SecurityContextHolder.clearContext();
                return stepExecution.getExitStatus();
            }
        };
    }

    @Bean
    public Step importAssetsStep(JobRepository jobRepository,
                                 PlatformTransactionManager transactionManager,
                                 ItemStreamReader<AssetCsvRow> assetCsvItemReader,
                                 AssetCsvItemProcessor processor,
                                 RepositoryItemWriter<VirtualAsset> assetRepositoryWriter,
                                 AssetImportSkipListener skipListener,
                                 StepExecutionListener batchIdentityStepListener) {
        return new StepBuilder("importAssetsStep", jobRepository)
                .<AssetCsvRow, VirtualAsset>chunk(chunkSize)
                .transactionManager(transactionManager)
                .reader(assetCsvItemReader)
                .processor(processor)
                .writer(assetRepositoryWriter)
                .faultTolerant()
                .skip(CsvRowValidationException.class)
                .skip(FlatFileParseException.class)
                .skipLimit(skipLimit)
                .listener(skipListener)
                .listener(batchIdentityStepListener)
                .build();
    }

    @Bean
    public Job importVirtualAssetsJob(JobRepository jobRepository, Step importAssetsStep) {
        return new JobBuilder(JOB_NAME, jobRepository)
                .start(importAssetsStep)
                .build();
    }
}