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
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.Collectors;

public class SapSnapshotService {

    private static final DateTimeFormatter SNAPSHOT_TIMESTAMP = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'")
            .withZone(ZoneOffset.UTC);

    private final Path stateDir;
    private final Path exportDir;
    private final Path snapshotRoot;
    private final ObjectMapper objectMapper = new ObjectMapper();

    public SapSnapshotService(Path stateDir, Path exportDir) {
        this.stateDir = Objects.requireNonNull(stateDir, "stateDir").toAbsolutePath().normalize();
        this.exportDir = Objects.requireNonNull(exportDir, "exportDir").toAbsolutePath().normalize();
        this.snapshotRoot = this.stateDir.resolve("snapshots");
    }

    public String createSnapshot(String scope, String trigger, Map<String, Object> metadata) {
        var normalizedScope = normalizeScope(scope);
        var snapshotId = nowId();
        var snapshotDir = snapshotRoot.resolve(snapshotId);
        var manifest = new LinkedHashMap<String, Object>();
        manifest.put("snapshot_id", snapshotId);
        manifest.put("created_at", Instant.now().toString());
        manifest.put("scope", normalizedScope);
        manifest.put("trigger", trigger == null ? "manual" : trigger);
        manifest.put("label", metadata == null ? null : metadata.get("label"));
        manifest.put("metadata", metadata == null ? Map.of() : metadata);

        try {
            Files.createDirectories(snapshotDir);
            var stateCount = 0L;
            var exportCount = 0L;

            if (capturesState(normalizedScope)) {
                var target = snapshotDir.resolve("state");
                copyDirectory(stateDir, target, path -> isSnapshotPath(path));
                stateCount = countFiles(target);
            }

            if (capturesExport(normalizedScope)) {
                var target = snapshotDir.resolve("export");
                copyDirectory(exportDir, target, path -> false);
                exportCount = countFiles(target);
            }

            manifest.put("state_files", stateCount);
            manifest.put("export_files", exportCount);
            manifest.put("rollback_hint", "sap_skill_rollback snapshotId=" + snapshotId + " scope=" + normalizedScope);

            Files.writeString(snapshotDir.resolve("manifest.json"), objectMapper.writerWithDefaultPrettyPrinter().writeValueAsString(manifest), StandardCharsets.UTF_8);
            return snapshotId;
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to create snapshot " + snapshotId, ex);
        }
    }

    public List<SnapshotRecord> listSnapshots(int limit) {
        if (limit <= 0) {
            return List.of();
        }
        if (!Files.exists(snapshotRoot)) {
            return List.of();
        }
        try (var stream = Files.list(snapshotRoot)) {
            return stream
                    .filter(Files::isDirectory)
                    .sorted(Comparator.comparing(Path::getFileName).reversed())
                    .map(this::readSnapshotRecord)
                    .filter(Objects::nonNull)
                    .limit(limit)
                    .collect(Collectors.toList());
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to list snapshots", ex);
        }
    }

    public String readChangelog(int limit) {
        var changelogPath = stateDir.resolve("CHANGELOG.md");
        if (!Files.exists(changelogPath)) {
            return "";
        }
        try {
            var lines = Files.readAllLines(changelogPath, StandardCharsets.UTF_8);
            if (limit > 0 && lines.size() > limit) {
                lines = lines.subList(lines.size() - limit, lines.size());
            }
            return String.join(System.lineSeparator(), lines);
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to read changelog", ex);
        }
    }

    public RollbackResult rollback(String snapshotId, String scope) {
        var normalizedScope = normalizeScope(scope);
        var snapshotDir = snapshotRoot.resolve(snapshotId);
        if (!Files.exists(snapshotDir)) {
            throw new IllegalArgumentException("Snapshot not found: " + snapshotId);
        }
        var restored = new ArrayList<String>();
        var removed = new ArrayList<String>();
        try {
            if (capturesState(normalizedScope)) {
                restoreState(snapshotDir.resolve("state"), restored, removed);
            }
            if (capturesExport(normalizedScope)) {
                restoreExport(snapshotDir.resolve("export"), restored, removed);
            }
            return new RollbackResult(snapshotId, normalizedScope, restored, removed);
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to rollback snapshot " + snapshotId, ex);
        }
    }

    public Path stateDir() {
        return stateDir;
    }

    public Path exportDir() {
        return exportDir;
    }

    private SnapshotRecord readSnapshotRecord(Path snapshotDir) {
        var manifestPath = snapshotDir.resolve("manifest.json");
        if (!Files.exists(manifestPath)) {
            return null;
        }
        try {
            var manifest = objectMapper.readValue(manifestPath.toFile(), new TypeReference<Map<String, Object>>() {});
            return new SnapshotRecord(
                    stringValue(manifest, "snapshot_id", snapshotDir.getFileName().toString()),
                    stringValue(manifest, "created_at", ""),
                    stringValue(manifest, "scope", ""),
                    stringValue(manifest, "trigger", ""),
                    stringValue(manifest, "label", ""),
                    longValue(manifest, "state_files"),
                    longValue(manifest, "export_files"),
                    manifestPath
            );
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to read snapshot manifest from " + manifestPath, ex);
        }
    }

    private void restoreState(Path snapshotStateDir, List<String> restored, List<String> removed) throws IOException {
        if (!Files.exists(snapshotStateDir)) {
            return;
        }
        Files.createDirectories(stateDir);
        deleteChildrenExcept(stateDir, "snapshots");
        copyDirectory(snapshotStateDir, stateDir, path -> isSnapshotPath(path));
            collectPaths(snapshotStateDir, stateDir, restored, "state");
    }

    private void restoreExport(Path snapshotExportDir, List<String> restored, List<String> removed) throws IOException {
        if (!Files.exists(snapshotExportDir)) {
            return;
        }
        deleteRecursively(exportDir);
        copyDirectory(snapshotExportDir, exportDir, path -> false);
        collectPaths(snapshotExportDir, exportDir, restored, "export");
    }

    private void collectPaths(Path sourceRoot, Path targetRoot, List<String> restored, String prefix) throws IOException {
        if (!Files.exists(targetRoot)) {
            return;
        }
        try (var stream = Files.walk(targetRoot)) {
            stream.filter(Files::isRegularFile)
                    .forEach(path -> restored.add(prefix + "/" + targetRoot.relativize(path)));
        }
    }

    private void deleteChildrenExcept(Path dir, String preserveChildName) throws IOException {
        if (!Files.exists(dir)) {
            return;
        }
        try (var stream = Files.list(dir)) {
            for (var child : stream.toList()) {
                if (child.getFileName().toString().equals(preserveChildName)) {
                    continue;
                }
                deleteRecursively(child);
            }
        }
    }

    private void deleteRecursively(Path path) throws IOException {
        if (!Files.exists(path)) {
            return;
        }
        try (var stream = Files.walk(path)) {
            var sorted = stream.sorted(Comparator.reverseOrder()).toList();
            for (var current : sorted) {
                Files.deleteIfExists(current);
            }
        }
    }

    private void copyDirectory(Path sourceRoot, Path targetRoot, java.util.function.Predicate<Path> skip) throws IOException {
        if (!Files.exists(sourceRoot)) {
            return;
        }
        Files.walkFileTree(sourceRoot, new SimpleFileVisitor<>() {
            @Override
            public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes attrs) throws IOException {
                if (!dir.equals(sourceRoot) && skip.test(dir)) {
                    return FileVisitResult.SKIP_SUBTREE;
                }
                var relative = sourceRoot.relativize(dir);
                var destination = targetRoot.resolve(relative.toString());
                Files.createDirectories(destination);
                return FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) throws IOException {
                if (skip.test(file)) {
                    return FileVisitResult.CONTINUE;
                }
                var relative = sourceRoot.relativize(file);
                var destination = targetRoot.resolve(relative.toString());
                Files.createDirectories(destination.getParent());
                Files.copy(file, destination, java.nio.file.StandardCopyOption.REPLACE_EXISTING, java.nio.file.StandardCopyOption.COPY_ATTRIBUTES);
                return FileVisitResult.CONTINUE;
            }
        });
    }

    private long countFiles(Path root) {
        if (!Files.exists(root)) {
            return 0L;
        }
        try (var stream = Files.walk(root)) {
            return stream.filter(Files::isRegularFile).count();
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to count files under " + root, ex);
        }
    }

    private boolean capturesState(String scope) {
        return "all".equals(scope) || "learned".equals(scope);
    }

    private boolean capturesExport(String scope) {
        return "all".equals(scope) || "sync".equals(scope);
    }

    private boolean isSnapshotPath(Path path) {
        return path.getFileName() != null && path.getFileName().toString().equals("snapshots");
    }

    private String normalizeScope(String scope) {
        var normalized = scope == null ? "all" : scope.trim().toLowerCase(Locale.ROOT);
        return switch (normalized) {
            case "learned", "sync", "all" -> normalized;
            default -> "all";
        };
    }

    private String nowId() {
        return SNAPSHOT_TIMESTAMP.format(Instant.now()) + "_" + UUID.randomUUID().toString().replace("-", "").substring(0, 6);
    }

    private String stringValue(Map<String, Object> manifest, String key, String fallback) {
        var value = manifest.get(key);
        return value == null ? fallback : value.toString();
    }

    private long longValue(Map<String, Object> manifest, String key) {
        var value = manifest.get(key);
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

    public record SnapshotRecord(
            String snapshotId,
            String createdAt,
            String scope,
            String trigger,
            String label,
            long stateFiles,
            long exportFiles,
            Path manifestPath
    ) {
    }

    public record RollbackResult(
            String snapshotId,
            String scope,
            List<String> restoredFiles,
            List<String> removedFiles
    ) {
    }
}
