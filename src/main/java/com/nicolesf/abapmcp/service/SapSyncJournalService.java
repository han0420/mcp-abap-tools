/*
 * Copyright 2026 吴德涵, 汪晓丰, 汪刚
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.nicolesf.abapmcp.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

public class SapSyncJournalService {

    private final Path stateDir;
    private final Path exportDir;
    private final Path journalPath;
    private final ObjectMapper objectMapper = new ObjectMapper();

    public SapSyncJournalService(Path stateDir, Path exportDir) {
        this.stateDir = Objects.requireNonNull(stateDir, "stateDir").toAbsolutePath().normalize();
        this.exportDir = Objects.requireNonNull(exportDir, "exportDir").toAbsolutePath().normalize();
        this.journalPath = this.stateDir.resolve("sync.jsonl");
    }

    public void recordResult(String action, String scope, SapSourceSyncService.SourceSyncResult result) {
        var entry = new LinkedHashMap<String, Object>();
        entry.put("created_at", Instant.now().toString());
        entry.put("action", action);
        entry.put("scope", scope);
        entry.put("object_type", result.objectType());
        entry.put("object_name", result.objectName());
        entry.put("package_name", result.packageName());
        entry.put("export_path", result.exportPath().toString());
        entry.put("bytes_written", result.bytesWritten());
        entry.put("written", result.written());
        append(entry);
    }

    public void recordSummary(String mode, String scope, List<SapSourceSyncService.SourceSyncResult> results) {
        var entry = new LinkedHashMap<String, Object>();
        entry.put("created_at", Instant.now().toString());
        entry.put("action", mode.toLowerCase(Locale.ROOT));
        entry.put("scope", scope);
        entry.put("count", results.size());
        entry.put("bytes_written", results.stream().mapToInt(SapSourceSyncService.SourceSyncResult::bytesWritten).sum());
        entry.put("objects", results.stream().map(result -> {
            var row = new LinkedHashMap<String, Object>();
            row.put("object_type", result.objectType());
            row.put("object_name", result.objectName());
            row.put("package_name", result.packageName());
            row.put("export_path", result.exportPath().toString());
            row.put("bytes_written", result.bytesWritten());
            return row;
        }).toList());
        append(entry);
    }

    public void recordObject(String action, String objectType, String objectName, String packageName, Path exportPath, int bytesWritten, boolean written) {
        recordResult(action, objectType, new SapSourceSyncService.SourceSyncResult(
                objectType,
                objectName,
                packageName,
                exportPath,
                bytesWritten,
                written
        ));
    }

    public List<SyncEvent> recentChanges(int limit, String since) {
        if (limit <= 0 || !Files.exists(journalPath)) {
            return List.of();
        }
        try {
            var lines = Files.readAllLines(journalPath, StandardCharsets.UTF_8);
            var items = new ArrayList<SyncEvent>();
            for (var i = lines.size() - 1; i >= 0; i--) {
                var line = lines.get(i);
                if (line.isBlank()) {
                    continue;
                }
                var entry = objectMapper.readValue(line, new TypeReference<Map<String, Object>>() {});
                var createdAt = stringValue(entry, "created_at", "");
                if (since != null && !since.isBlank() && !createdAt.isBlank() && createdAt.compareTo(since) < 0) {
                    continue;
                }
                items.add(new SyncEvent(
                        createdAt,
                        stringValue(entry, "action", ""),
                        stringValue(entry, "scope", ""),
                        stringValue(entry, "object_type", ""),
                        stringValue(entry, "object_name", ""),
                        stringValue(entry, "package_name", ""),
                        stringValue(entry, "export_path", ""),
                        longValue(entry, "bytes_written"),
                        booleanValue(entry, "written")
                ));
                if (items.size() >= limit) {
                    break;
                }
            }
            items.sort(Comparator.comparing(SyncEvent::createdAt).reversed());
            return items;
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to read sync journal", ex);
        }
    }

    public SyncStatus status() {
        return new SyncStatus(
                exportDir,
                countFiles(exportDir),
                totalBytes(exportDir),
                Files.exists(journalPath) ? countLines(journalPath) : 0L,
                lastSyncAt()
        );
    }

    private String lastSyncAt() {
        var recent = recentChanges(1, null);
        return recent.isEmpty() ? "" : recent.get(0).createdAt();
    }

    private void append(Map<String, Object> entry) {
        try {
            Files.createDirectories(stateDir);
            Files.writeString(
                    journalPath,
                    objectMapper.writeValueAsString(entry) + System.lineSeparator(),
                    StandardCharsets.UTF_8,
                    Files.exists(journalPath) ? java.nio.file.StandardOpenOption.APPEND : java.nio.file.StandardOpenOption.CREATE
            );
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to write sync journal", ex);
        }
    }

    private long countLines(Path path) {
        try (var stream = Files.lines(path, StandardCharsets.UTF_8)) {
            return stream.filter(line -> !line.isBlank()).count();
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to count sync journal lines", ex);
        }
    }

    private long countFiles(Path path) {
        if (!Files.exists(path)) {
            return 0L;
        }
        try (var stream = Files.walk(path)) {
            return stream.filter(Files::isRegularFile).count();
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to count synced files", ex);
        }
    }

    private long totalBytes(Path path) {
        if (!Files.exists(path)) {
            return 0L;
        }
        try (var stream = Files.walk(path)) {
            return stream.filter(Files::isRegularFile)
                    .mapToLong(file -> {
                        try {
                            return Files.size(file);
                        } catch (IOException ex) {
                            throw new IllegalStateException(ex);
                        }
                    })
                    .sum();
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to total synced file bytes", ex);
        }
    }

    private String stringValue(Map<String, Object> entry, String key, String fallback) {
        var value = entry.get(key);
        return value == null ? fallback : value.toString();
    }

    private long longValue(Map<String, Object> entry, String key) {
        var value = entry.get(key);
        if (value instanceof Number number) {
            return number.longValue();
        }
        if (value == null) {
            return 0L;
        }
        try {
            return Long.parseLong(value.toString());
        } catch (NumberFormatException ex) {
            return 0L;
        }
    }

    private boolean booleanValue(Map<String, Object> entry, String key) {
        var value = entry.get(key);
        if (value instanceof Boolean bool) {
            return bool;
        }
        return value != null && Boolean.parseBoolean(value.toString());
    }

    public record SyncEvent(
            String createdAt,
            String action,
            String scope,
            String objectType,
            String objectName,
            String packageName,
            String exportPath,
            long bytesWritten,
            boolean written
    ) {
    }

    public record SyncStatus(
            Path exportDir,
            long fileCount,
            long totalBytes,
            long eventCount,
            String lastSyncAt
    ) {
    }
}
