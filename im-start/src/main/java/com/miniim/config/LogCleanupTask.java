package com.miniim.config;

import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.stream.Stream;

@Slf4j
@Component
public class LogCleanupTask {

    private final Path logPath;

    public LogCleanupTask(@Value("${logging.file.path:logs}") String logPath) {
        this.logPath = Path.of(logPath);
    }

    @PostConstruct
    public void cleanOldLogs() {
        if (!Files.isDirectory(logPath)) {
            log.info("Log directory does not exist, skip cleanup: {}", logPath.toAbsolutePath());
            return;
        }

        Instant cutoff = Instant.now().minus(7, ChronoUnit.DAYS);
        int deleted = 0;

        try (Stream<Path> files = Files.walk(logPath)) {
            var toDelete = files
                    .filter(Files::isRegularFile)
                    .filter(f -> f.getFileName().toString().endsWith(".log"))
                    .filter(f -> isOlderThan(f, cutoff))
                    .toList();

            for (Path file : toDelete) {
                try {
                    Files.delete(file);
                    deleted++;
                    log.debug("Deleted old log: {}", file);
                } catch (IOException e) {
                    log.warn("Failed to delete old log: {}", file, e);
                }
            }
        } catch (IOException e) {
            log.warn("Log cleanup walk failed: {}", e.getMessage());
        }

        if (deleted > 0) {
            log.info("Log cleanup completed: {} files deleted (older than 7 days)", deleted);
        } else {
            log.debug("Log cleanup: no expired files found");
        }
    }

    private boolean isOlderThan(Path file, Instant cutoff) {
        try {
            BasicFileAttributes attr = Files.readAttributes(file, BasicFileAttributes.class);
            return attr.lastModifiedTime().toInstant().isBefore(cutoff);
        } catch (IOException e) {
            return false;
        }
    }
}