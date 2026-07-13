/*
 * Copyright 2026 吴德涵, 汪晓峰, 汪刚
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
import com.nicolesf.abapmcp.adt.SapAdtGateway;
import com.nicolesf.abapmcp.adt.SapObjectSummary;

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

public class SapLearningService {

    private final SapAdtGateway gateway;
    private final SapSnapshotService snapshotService;
    private final Path stateDir;
    private final Path learnedDir;
    private final Path auditPath;
    private final Path changelogPath;
    private final ObjectMapper objectMapper = new ObjectMapper();

    public SapLearningService(SapAdtGateway gateway, SapSnapshotService snapshotService, Path stateDir) {
        this.gateway = Objects.requireNonNull(gateway, "gateway");
        this.snapshotService = Objects.requireNonNull(snapshotService, "snapshotService");
        this.stateDir = Objects.requireNonNull(stateDir, "stateDir").toAbsolutePath().normalize();
        this.learnedDir = this.stateDir.resolve("learned");
        this.auditPath = this.stateDir.resolve("audit.jsonl");
        this.changelogPath = this.stateDir.resolve("CHANGELOG.md");
    }

    public LearningResult learnFromObject(String objectType, String objectName) {
        var normalizedType = normalizeKind(objectType);
        var summary = gateway.getMetadata(normalizedType, objectName);
        var source = gateway.getSource(normalizedType, objectName);
        return learnInsight(
                normalizedType,
                summary.name(),
                "sap_object:" + normalizedType,
                summary.description().isBlank() ? "Learn from ABAP object" : summary.description(),
                "Read source, inspect metadata, and persist reusable patterns.",
                "Prefer package-local conventions and keep examples short.",
                "",
                source,
                List.of("package:" + summary.packageName(), "object:" + summary.name()),
                true,
                0.95
        );
    }

    public LearningResult learnInsight(
            String kind,
            String name,
            String source,
            String purpose,
            String workflow,
            String guidelines,
            String antiPatterns,
            String exampleSnippet,
            List<String> relatedRefs
    ) {
        return learnInsight(kind, name, source, purpose, workflow, guidelines, antiPatterns, exampleSnippet, relatedRefs, true, 0.95);
    }

    public LearningResult learnInsight(
            String kind,
            String name,
            String source,
            String purpose,
            String workflow,
            String guidelines,
            String antiPatterns,
            String exampleSnippet,
            List<String> relatedRefs,
            boolean forceUpdate,
            double confidence
    ) {
        var normalizedKind = normalizeKind(kind);
        var normalizedName = normalizeName(name);
        var cardPath = learnedDir.resolve(normalizedKind.toLowerCase(Locale.ROOT)).resolve(safeFileName(normalizedName) + ".md");
        try {
            if (!forceUpdate && Files.exists(cardPath)) {
                return new LearningResult(normalizedKind, normalizedName, cardPath, "", false, countLearnedCards(), recentDiscoveries(10, null));
            }
            Files.createDirectories(cardPath.getParent());
            Files.writeString(cardPath, buildCard(normalizedKind, normalizedName, source, purpose, workflow, guidelines, antiPatterns, exampleSnippet, relatedRefs, confidence), StandardCharsets.UTF_8);
            var snapshotId = snapshotService.createSnapshot("learned", "learn_insight", Map.of(
                    "kind", normalizedKind,
                    "name", normalizedName,
                    "source", source,
                    "purpose", purpose
            ));
            appendAudit(Map.of(
                    "action", "learn_insight",
                    "created_at", Instant.now().toString(),
                    "kind", normalizedKind,
                    "name", normalizedName,
                    "source", source,
                    "purpose", purpose,
                    "confidence", confidence,
                    "snapshot_id", snapshotId,
                    "card_path", cardPath.toString()
            ));
            appendChangelog(normalizedKind, normalizedName, purpose, snapshotId);
            return new LearningResult(normalizedKind, normalizedName, cardPath, snapshotId, true, countLearnedCards(), recentDiscoveries(10, null));
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to persist learning card for " + normalizedName, ex);
        }
    }

    public LearningStatus status() {
        var count = countLearnedCards();
        var byKind = countByKind();
        var recent = recentDiscoveries(10, null);
        return new LearningStatus(count, byKind, recent, changelogPath);
    }

    public List<Discovery> recentDiscoveries(int limit, String since) {
        if (limit <= 0 || !Files.exists(auditPath)) {
            return List.of();
        }
        try {
            var lines = Files.readAllLines(auditPath, StandardCharsets.UTF_8);
            var results = new ArrayList<Discovery>();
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
                results.add(new Discovery(
                        stringValue(entry, "action", ""),
                        stringValue(entry, "kind", ""),
                        stringValue(entry, "name", ""),
                        stringValue(entry, "snapshot_id", ""),
                        createdAt,
                        stringValue(entry, "purpose", ""),
                        stringValue(entry, "card_path", ""),
                        doubleValue(entry, "confidence")
                ));
                if (results.size() >= limit) {
                    break;
                }
            }
            results.sort(Comparator.comparing(Discovery::createdAt).reversed());
            return results;
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to read audit trail", ex);
        }
    }

    public String changelog(int limit) {
        return snapshotService.readChangelog(limit);
    }

    private void appendAudit(Map<String, Object> entry) throws IOException {
        Files.createDirectories(stateDir);
        Files.createDirectories(auditPath.getParent());
        Files.writeString(auditPath, objectMapper.writeValueAsString(entry) + System.lineSeparator(), StandardCharsets.UTF_8,
                Files.exists(auditPath) ? java.nio.file.StandardOpenOption.APPEND : java.nio.file.StandardOpenOption.CREATE);
    }

    private void appendChangelog(String kind, String name, String purpose, String snapshotId) throws IOException {
        Files.createDirectories(stateDir);
        var header = "## " + Instant.now() + System.lineSeparator();
        var body = "- [" + kind + "] " + name + " — " + purpose + System.lineSeparator()
                + "  snapshot_id: " + snapshotId + System.lineSeparator()
                + "  rollback: sap_skill_rollback snapshotId=" + snapshotId + " scope=learned" + System.lineSeparator();
        Files.writeString(changelogPath, header + body + System.lineSeparator(), StandardCharsets.UTF_8,
                Files.exists(changelogPath) ? java.nio.file.StandardOpenOption.APPEND : java.nio.file.StandardOpenOption.CREATE);
    }

    private String buildCard(
            String kind,
            String name,
            String source,
            String purpose,
            String workflow,
            String guidelines,
            String antiPatterns,
            String exampleSnippet,
            List<String> relatedRefs,
            double confidence
    ) {
        var refs = relatedRefs == null || relatedRefs.isEmpty()
                ? "- （无）"
                : relatedRefs.stream().map(ref -> "- " + ref).collect(java.util.stream.Collectors.joining(System.lineSeparator()));
        return """
                ---
                kind: %s
                name: %s
                source: %s
                confidence: %.2f
                updated_at: %s
                ---

                # %s

                Purpose:
                %s

                Workflow:
                %s

                Guidelines:
                %s

                Anti-patterns:
                %s

                Example:
                ```abap
                %s
                ```

                Related refs:
                %s
                """.formatted(
                kind,
                name,
                source,
                confidence,
                Instant.now(),
                name,
                emptyToPlaceholder(purpose),
                emptyToPlaceholder(workflow),
                emptyToPlaceholder(guidelines),
                emptyToPlaceholder(antiPatterns),
                trimSnippet(exampleSnippet),
                refs
        );
    }

    private long countLearnedCards() {
        if (!Files.exists(learnedDir)) {
            return 0L;
        }
        try (var stream = Files.walk(learnedDir)) {
            return stream.filter(path -> Files.isRegularFile(path) && path.toString().endsWith(".md")).count();
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to count learned cards", ex);
        }
    }

    private Map<String, Long> countByKind() {
        var counts = new LinkedHashMap<String, Long>();
        if (!Files.exists(learnedDir)) {
            return counts;
        }
        try (var stream = Files.list(learnedDir)) {
            for (var kindDir : stream.filter(Files::isDirectory).toList()) {
                try (var files = Files.walk(kindDir)) {
                    var count = files.filter(path -> Files.isRegularFile(path) && path.toString().endsWith(".md")).count();
                    counts.put(kindDir.getFileName().toString().toUpperCase(Locale.ROOT), count);
                }
            }
            return counts;
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to count learned cards by kind", ex);
        }
    }

    private String trimSnippet(String snippet) {
        var text = snippet == null ? "" : snippet.strip();
        if (text.length() > 4000) {
            return text.substring(0, 4000) + System.lineSeparator() + "...";
        }
        return text;
    }

    private String emptyToPlaceholder(String value) {
        var text = value == null ? "" : value.strip();
        return text.isEmpty() ? "（无）" : text;
    }

    private String normalizeKind(String kind) {
        var normalized = kind == null ? "CLASS" : kind.trim().toUpperCase(Locale.ROOT);
        return normalized.isBlank() ? "CLASS" : normalized;
    }

    private String normalizeName(String name) {
        var normalized = name == null ? "" : name.trim().toUpperCase(Locale.ROOT);
        if (normalized.isBlank()) {
            throw new IllegalArgumentException("Name must not be blank");
        }
        return normalized;
    }

    private String safeFileName(String name) {
        return name.replaceAll("[^A-Z0-9_./-]", "_").replace('/', '_');
    }

    private String stringValue(Map<String, Object> manifest, String key, String fallback) {
        var value = manifest.get(key);
        return value == null ? fallback : value.toString();
    }

    private double doubleValue(Map<String, Object> manifest, String key) {
        var value = manifest.get(key);
        if (value instanceof Number number) {
            return number.doubleValue();
        }
        if (value == null) {
            return 0.0;
        }
        try {
            return Double.parseDouble(value.toString());
        } catch (NumberFormatException ex) {
            return 0.0;
        }
    }

    public record LearningResult(
            String kind,
            String name,
            Path cardPath,
            String snapshotId,
            boolean updated,
            long learnedCount,
            List<Discovery> recentDiscoveries
    ) {
    }

    public record LearningStatus(
            long learnedCount,
            Map<String, Long> byKind,
            List<Discovery> recentDiscoveries,
            Path changelogPath
    ) {
    }

    public record Discovery(
            String action,
            String kind,
            String name,
            String snapshotId,
            String createdAt,
            String summary,
            String cardPath,
            double confidence
    ) {
    }
}
