package com.example.catalog.controller;

import com.example.catalog.config.AssetBatchConfig;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.batch.core.BatchStatus;
import org.springframework.batch.core.job.Job;
import org.springframework.batch.core.job.JobExecution;
import org.springframework.batch.core.job.JobInstance;
import org.springframework.batch.core.job.parameters.JobParameters;
import org.springframework.batch.core.job.parameters.JobParametersBuilder;
import org.springframework.batch.core.launch.JobOperator;
import org.springframework.batch.core.repository.JobRepository;
import org.springframework.batch.core.step.StepExecution;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;

@Slf4j
@RestController
@RequestMapping("/api/admin/assets/import")
@RequiredArgsConstructor
public class AssetBatchImportController {

    private final JobOperator asyncJobOperator;
    private final Job importVirtualAssetsJob;
    private final JobRepository jobRepository;

    @Value("${app.batch.import-dir:imports}")
    private String importDirectory;

    public record ImportStartResponse(
            Long executionId,
            String status,
            String fileName,
            String fileHash
    ) {
    }

    public record ImportStatusResponse(
            Long executionId,
            String jobName,
            String status,
            String exitCode,
            LocalDateTime startTime,
            LocalDateTime endTime,
            long readCount,
            long writeCount,
            long filterCount,
            long skipCount
    ) {
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ImportStartResponse> importCsv(
            @RequestParam("file") MultipartFile file,
            @RequestParam(name = "force", defaultValue = "false") boolean force) throws Exception {

        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("CSV файл не може бути порожнім");
        }

        String sanitizedFilename = sanitizeAndValidateFilename(file.getOriginalFilename());
        byte[] fileBytes = file.getBytes();
        String fileHash = computeSha256(fileBytes);

        if (!force && isFileAlreadyImported(fileHash)) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Файл '" + sanitizedFilename + "' (sha256=" + fileHash.substring(0, 12) + "...) уже був імпортований. Передайте force=true для повторного запуску."
            );
        }

        Path baseDir = Path.of(importDirectory).toAbsolutePath().normalize();
        Files.createDirectories(baseDir);

        String storedFileName = System.currentTimeMillis() + "_" + sanitizedFilename;
        Path targetPath = baseDir.resolve(storedFileName).normalize();
        if (!targetPath.startsWith(baseDir)) {
            throw new IllegalArgumentException("Небезпечний шлях до файлу (виявлено спробу path traversal)");
        }
        Files.write(targetPath, fileBytes);

        JobParametersBuilder paramsBuilder = new JobParametersBuilder()
                .addString("fileHash", fileHash, true)
                .addString("fileName", sanitizedFilename, false)
                .addString("filePath", targetPath.toString(), false);

        if (force) {
            paramsBuilder.addString("forceRunId", UUID.randomUUID().toString(), true);
        }

        JobParameters jobParameters = paramsBuilder.toJobParameters();
        JobExecution execution = asyncJobOperator.start(importVirtualAssetsJob, jobParameters);

        log.info("[Spring Batch REST] Запущено імпорт файлу '{}' (executionId={}, force={})",
                sanitizedFilename, execution.getId(), force);

        ImportStartResponse body = new ImportStartResponse(
                execution.getId(),
                execution.getStatus().name(),
                sanitizedFilename,
                fileHash
        );
        return ResponseEntity.status(HttpStatus.ACCEPTED).body(body);
    }

    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping("/{executionId}")
    public ResponseEntity<ImportStatusResponse> getImportStatus(@PathVariable Long executionId) {
        JobExecution execution = jobRepository.getJobExecution(executionId);
        if (execution == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Batch execution not found: " + executionId);
        }

        long readCount = 0;
        long writeCount = 0;
        long filterCount = 0;
        long skipCount = 0;

        for (StepExecution step : execution.getStepExecutions()) {
            readCount += step.getReadCount();
            writeCount += step.getWriteCount();
            filterCount += step.getFilterCount();
            skipCount += step.getSkipCount();
        }

        ImportStatusResponse body = new ImportStatusResponse(
                execution.getId(),
                execution.getJobInstance().getJobName(),
                execution.getStatus().name(),
                execution.getExitStatus().getExitCode(),
                execution.getStartTime(),
                execution.getEndTime(),
                readCount,
                writeCount,
                filterCount,
                skipCount
        );
        return ResponseEntity.ok(body);
    }

    public static String sanitizeAndValidateFilename(String originalFilename) {
        if (!StringUtils.hasText(originalFilename)) {
            throw new IllegalArgumentException("Ім'я файлу не вказане");
        }
        if (originalFilename.contains("..") || originalFilename.contains("/") || originalFilename.contains("\\") || originalFilename.contains("\0")) {
            throw new IllegalArgumentException("Некоректне ім'я файлу: заборонені символи шляху (path traversal)");
        }
        String cleaned = Path.of(originalFilename).getFileName().toString();
        if (!cleaned.toLowerCase().endsWith(".csv")) {
            throw new IllegalArgumentException("Дозволені лише файли формату .csv");
        }
        return cleaned;
    }

    private boolean isFileAlreadyImported(String fileHash) {
        List<JobInstance> instances = jobRepository.getJobInstances(AssetBatchConfig.JOB_NAME, 0, 100);
        for (JobInstance instance : instances) {
            List<JobExecution> executions = jobRepository.getJobExecutions(instance);
            for (JobExecution exec : executions) {
                String existingHash = exec.getJobParameters().getString("fileHash");
                if (fileHash.equals(existingHash) && exec.getStatus() != BatchStatus.FAILED) {
                    return true;
                }
            }
        }
        return false;
    }

    private String computeSha256(byte[] content) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(content));
        } catch (Exception e) {
            throw new IllegalStateException("Не вдалося обчислити SHA-256 хеш файлу", e);
        }
    }
}