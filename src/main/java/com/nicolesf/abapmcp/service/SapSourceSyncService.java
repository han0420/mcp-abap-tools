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

import com.nicolesf.abapmcp.adt.SapAdtGateway;
import com.nicolesf.abapmcp.adt.PackageObjectSummary;
import com.nicolesf.abapmcp.adt.SapObjectSummary;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class SapSourceSyncService {

    private static final Pattern FUNCTION_BLOCK = Pattern.compile(
            "(?ims)^\\s*FUNCTION\\s+([A-Z0-9_/]+)\\s*\\.?\\s*$.*?^\\s*ENDFUNCTION\\s*\\.?\\s*$"
    );

    private final SapAdtGateway gateway;
    private final Path exportDir;
    private final SapSyncJournalService syncJournal;

    public SapSourceSyncService(SapAdtGateway gateway, Path exportDir) {
        this(gateway, exportDir, null);
    }

    public SapSourceSyncService(SapAdtGateway gateway, Path exportDir, SapSyncJournalService syncJournal) {
        this.gateway = Objects.requireNonNull(gateway, "gateway");
        this.exportDir = Objects.requireNonNull(exportDir, "exportDir").toAbsolutePath().normalize();
        this.syncJournal = syncJournal;
    }

    public SourceSyncResult syncScope(String name) {
        var resolved = probeScope(name);
        var result = switch (resolved.objectType()) {
            case "FUNCTION_GROUP" -> syncFunctionGroup(resolved.objectName());
            default -> syncObject(resolved.objectType(), resolved.objectName(), resolved.packageName());
        };
        recordScopeResult("scope", result);
        return result;
    }

    public ScopeResolutionResult probeScope(String name) {
        var resolved = resolveScope(name);
        return new ScopeResolutionResult(resolved.objectType(), resolved.objectName(), resolved.packageName());
    }

    public SourceSyncResult syncObject(String objectType, String objectName) {
        return syncObject(objectType, objectName, "");
    }

    public SourceSyncResult syncObject(String objectType, String objectName, String packageName) {
        return syncObject(objectType, objectName, packageName, null);
    }

    public SourceSyncResult syncObject(String objectType, String objectName, String packageName, String functionGroup) {
        var normalizedType = normalizeType(objectType);
        var normalizedName = normalizeName(objectName);
        var source = gateway.getSource(normalizedType, normalizedName, functionGroup);
        var metadata = gateway.getMetadata(normalizedType, normalizedName, functionGroup);
        var effectivePackage = firstNonBlank(packageName, metadata.packageName(), inferPackageName(normalizedType, normalizedName, functionGroup));
        var exportPath = resolveExportPath(normalizedType, normalizedName, effectivePackage, functionGroup);
        writeSource(exportPath, source);
        var result = new SourceSyncResult(
                normalizedType.toUpperCase(Locale.ROOT),
                normalizedName,
                effectivePackage,
                exportPath,
                normalizeSource(source).getBytes(StandardCharsets.UTF_8).length,
                true
        );
        recordScopeResult("object", result);
        return result;
    }

    public SyncSummary syncPackage(String packageName) {
        var pkg = normalizeName(packageName);
        var objects = gateway.listPackageObjects(pkg);
        var results = new ArrayList<SourceSyncResult>();
        for (var object : objects) {
            var mappedType = mapPackageObjectType(object.objectType());
            if (mappedType == null) {
                continue;
            }
            if ("FUNCTION_GROUP".equals(mappedType)) {
                results.add(syncScope(object.name()));
            } else {
                results.add(syncObject(mappedType, object.name(), pkg));
            }
        }
        var summary = summarize("PACKAGE", pkg, results);
        recordSummary(summary);
        return summary;
    }

    public SyncSummary syncRepository(String packagePrefix) {
        var prefix = packagePrefix == null || packagePrefix.isBlank() ? "ZDTD" : packagePrefix.trim().toUpperCase(Locale.ROOT);
        var packages = gateway.searchObjects(prefix, 100);
        var all = new ArrayList<SourceSyncResult>();
        for (var pkg : packages) {
            if (!pkg.name().toUpperCase(Locale.ROOT).startsWith(prefix)) {
                continue;
            }
            all.addAll(syncPackage(pkg.name()).objects());
        }
        var summary = summarize("REPOSITORY", prefix, all);
        recordSummary(summary);
        return summary;
    }

    public SourceSyncResult syncFunctionGroup(String functionGroup) {
        var fg = normalizeName(functionGroup);
        var folder = fg;
        var prefix = includePrefix(fg);
        var writtenFiles = new ArrayList<Path>();
        var discoveredIncludes = new ArrayList<String>();
        var bytesWritten = 0;

        // TOP include
        var topInclude = fetchIncludeIfPresent(fg, prefix + "TOP");
        if (topInclude.isPresent()) {
            var include = topInclude.get();
            discoveredIncludes.add(include.includeName());
            writtenFiles.add(writeInclude(folder, include.includeName(), include.source()));
            bytesWritten += normalizeSource(include.source()).getBytes(StandardCharsets.UTF_8).length;
        }

        // F / U / I / O / S include scan
        for (var kind : List.of("F", "U", "I", "O", "S")) {
            var miss = 0;
            for (var i = 1; i < 100; i++) {
                var candidates = candidateIncludeNames(prefix, kind, i);
                var found = false;
                for (var includeName : candidates) {
                    if (discoveredIncludes.contains(includeName)) {
                        found = true;
                        continue;
                    }
                    var include = fetchIncludeIfPresent(fg, includeName);
                    if (include.isEmpty()) {
                        continue;
                    }
                    found = true;
                    discoveredIncludes.add(include.get().includeName());
                    var resolved = include.get();
                    if (isFullIncludeName(resolved.includeName())) {
                        writtenFiles.add(writeInclude(folder, resolved.includeName(), resolved.source()));
                        bytesWritten += normalizeSource(resolved.source()).getBytes(StandardCharsets.UTF_8).length;
                    }
                    for (var block : extractFunctionBlocks(resolved.source())) {
                        var blockPath = writeFunctionModule(folder, block.functionName(), block.block());
                        writtenFiles.add(blockPath);
                        bytesWritten += block.block().getBytes(StandardCharsets.UTF_8).length;
                    }
                }
                if (found) {
                    miss = 0;
                } else {
                    miss++;
                    if (miss >= 8) {
                        break;
                    }
                }
            }
        }

        if (writtenFiles.isEmpty()) {
            throw new IllegalArgumentException("Cannot sync function group '" + fg + "': no include sources were found");
        }

        var result = new SourceSyncResult(
                "FUNCTION_GROUP",
                fg,
                fg,
                exportDir.resolve(folder),
                bytesWritten,
                true
        );
        recordScopeResult("function_group", result);
        return result;
    }

    public SyncStatus syncStatus() {
        if (syncJournal != null) {
            var status = syncJournal.status();
            return new SyncStatus(
                    status.exportDir(),
                    status.fileCount(),
                    status.totalBytes(),
                    status.eventCount(),
                    status.lastSyncAt()
            );
        }
        return new SyncStatus(exportDir, countFiles(exportDir), totalBytes(exportDir), 0L, "");
    }

    public List<SapSyncJournalService.SyncEvent> recentChanges(int limit, String since) {
        if (syncJournal == null) {
            return List.of();
        }
        return syncJournal.recentChanges(limit, since);
    }

    private List<FunctionBlock> extractFunctionBlocks(String source) {
        var text = normalizeSource(source);
        var matcher = FUNCTION_BLOCK.matcher(text);
        var blocks = new ArrayList<FunctionBlock>();
        while (matcher.find()) {
            var functionName = matcher.group(1).toUpperCase(Locale.ROOT);
            var block = matcher.group().trim();
            if (!block.endsWith("\n")) {
                block = block + "\n";
            }
            blocks.add(new FunctionBlock(functionName, block));
        }
        return blocks;
    }

    private Path writeInclude(String folder, String includeName, String source) {
        return writeFile(exportDir.resolve(folder).resolve("se80").resolve("includes").resolve(normalizeName(includeName) + ".abap"), source);
    }

    private Path writeFunctionModule(String folder, String functionName, String source) {
        return writeFile(exportDir.resolve(folder).resolve("se80").resolve("function_modules").resolve(normalizeName(functionName) + ".abap"), source);
    }

    private Path writeFile(Path path, String source) {
        try {
            Files.createDirectories(path.getParent());
            Files.writeString(path, normalizeSource(source), StandardCharsets.UTF_8);
            return path;
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to write ABAP source to " + path, ex);
        }
    }

    private void writeSource(Path exportPath, String source) {
        writeFile(exportPath, source);
    }

    private java.util.Optional<IncludeSource> fetchIncludeIfPresent(String functionGroup, String includeName) {
        try {
            var source = gateway.getSource("FUNCTION_INCLUDE", includeName, functionGroup);
            if (source == null || source.isBlank()) {
                return java.util.Optional.empty();
            }
            return java.util.Optional.of(new IncludeSource(normalizeName(includeName), source));
        } catch (RuntimeException ex) {
            return java.util.Optional.empty();
        }
    }

    private ResolvedScope resolveScope(String name) {
        var candidates = List.of("FUNCTION_GROUP", "CLASS", "INTERFACE", "PROGRAM");
        RuntimeException lastFailure = null;
        for (var candidate : candidates) {
            try {
                var metadata = gateway.getMetadata(candidate, name);
                if (!"FUNCTION_GROUP".equals(candidate)) {
                    gateway.getSource(candidate, name);
                    return new ResolvedScope(candidate, normalizeName(metadata.name()), metadata.packageName());
                }
                return new ResolvedScope(candidate, normalizeName(name), normalizeName(name));
            } catch (RuntimeException ex) {
                lastFailure = ex;
            }
        }
        throw new IllegalArgumentException("Cannot resolve scope for '" + name + "': " + (lastFailure == null ? "unknown error" : lastFailure.getMessage()), lastFailure);
    }

    private Path resolveExportPath(String objectType, String objectName, String packageName, String functionGroup) {
        var normalizedType = normalizeType(objectType);
        var upperName = normalizeName(objectName);
        var folder = firstNonBlank(packageName, inferPackageName(normalizedType, upperName, functionGroup));
        return switch (normalizedType) {
            case "interface", "class" -> exportDir.resolve(folder).resolve("se24").resolve(upperName + ".abap");
            case "program" -> exportDir.resolve(folder).resolve("se80").resolve("programs").resolve(upperName + ".abap");
            case "function_include" -> exportDir.resolve(folder).resolve("se80").resolve("includes").resolve(upperName + ".abap");
            case "function_module" -> exportDir.resolve(folder).resolve("se80").resolve("function_modules").resolve(upperName + ".abap");
            default -> exportDir.resolve(folder).resolve("se24").resolve(upperName + ".abap");
        };
    }

    private SyncSummary summarize(String mode, String scope, List<SourceSyncResult> results) {
        var bytes = results.stream().mapToInt(SourceSyncResult::bytesWritten).sum();
        return new SyncSummary(mode, scope, results.size(), bytes, results);
    }

    private void recordScopeResult(String action, SourceSyncResult result) {
        if (syncJournal == null || result == null) {
            return;
        }
        syncJournal.recordResult(action, result.objectType(), result);
    }

    private void recordSummary(SyncSummary summary) {
        if (syncJournal == null || summary == null) {
            return;
        }
        syncJournal.recordSummary(summary.mode(), summary.scope(), summary.objects());
    }

    private String mapPackageObjectType(String objectType) {
        var normalized = normalizeType(objectType);
        if (normalized.startsWith("clas") || normalized.equals("class")) {
            return "CLASS";
        }
        if (normalized.startsWith("intf") || normalized.equals("interface")) {
            return "INTERFACE";
        }
        if (normalized.startsWith("prog") || normalized.equals("program")) {
            return "PROGRAM";
        }
        if (normalized.startsWith("fugr") || normalized.equals("function_group")) {
            return "FUNCTION_GROUP";
        }
        if (normalized.startsWith("func") || normalized.equals("function_module")) {
            return "FUNCTION_MODULE";
        }
        if (normalized.startsWith("tabl") || normalized.equals("table")) {
            return "TABLE";
        }
        if (normalized.startsWith("ddls") || normalized.startsWith("cds")) {
            return "CDS_VIEW";
        }
        if (normalized.startsWith("doma")) {
            return "DOMAIN";
        }
        if (normalized.startsWith("dtel")) {
            return "DATA_ELEMENT";
        }
        return null;
    }

    private String inferPackageName(String objectType, String objectName, String functionGroup) {
        var upper = normalizeName(objectName);
        if (functionGroup != null && !functionGroup.isBlank()) {
            return normalizeName(functionGroup);
        }
        if (upper.contains("_")) {
            return upper.substring(0, upper.indexOf('_'));
        }
        return switch (normalizeType(objectType)) {
            case "program" -> upper;
            case "interface", "class" -> upper;
            default -> upper;
        };
    }

    private String normalizeSource(String source) {
        return source == null ? "" : source.replace("\r\n", "\n").replace("\r", "\n");
    }

    private String normalizeType(String objectType) {
        return objectType == null ? "" : objectType.trim().toLowerCase(Locale.ROOT);
    }

    private String normalizeName(String objectName) {
        return objectName == null ? "" : objectName.trim().toUpperCase(Locale.ROOT);
    }

    private String firstNonBlank(String... values) {
        if (values == null) {
            return "";
        }
        for (var value : values) {
            if (value != null && !value.isBlank()) {
                return value.trim().toUpperCase(Locale.ROOT);
            }
        }
        return "";
    }

    private long countFiles(Path root) {
        if (!Files.exists(root)) {
            return 0L;
        }
        try (var stream = Files.walk(root)) {
            return stream.filter(Files::isRegularFile).count();
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to count export files under " + root, ex);
        }
    }

    private long totalBytes(Path root) {
        if (!Files.exists(root)) {
            return 0L;
        }
        try (var stream = Files.walk(root)) {
            return stream.filter(Files::isRegularFile).mapToLong(path -> {
                try {
                    return Files.size(path);
                } catch (IOException ex) {
                    throw new IllegalStateException(ex);
                }
            }).sum();
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to total export bytes under " + root, ex);
        }
    }

    private String includePrefix(String functionGroup) {
        var fg = normalizeName(functionGroup);
        if (fg.startsWith("ZFM_")) {
            return "LZ" + fg.substring(4);
        }
        if (fg.startsWith("SAPL")) {
            return "LZ" + fg.substring(4);
        }
        if (fg.startsWith("LZ")) {
            return fg;
        }
        if (fg.startsWith("Z") && fg.length() > 1) {
            return "LZ" + fg.substring(1);
        }
        return "LZ" + fg;
    }

    private List<String> candidateIncludeNames(String prefix, String kind, int index) {
        var names = new ArrayList<String>();
        names.add(prefix + kind + String.format("%02d", index));
        if (index < 10) {
            names.add(prefix + kind + index);
        }
        return names;
    }

    private boolean isFullIncludeName(String includeName) {
        var upper = normalizeName(includeName);
        if (upper.endsWith("TOP")) {
            return true;
        }
        return upper.matches(".*F\\d+$");
    }

    private record ResolvedScope(String objectType, String objectName, String packageName) {
    }

    private record IncludeSource(String includeName, String source) {
    }

    private record FunctionBlock(String functionName, String block) {
    }

    public record SourceSyncResult(
            String objectType,
            String objectName,
            String packageName,
            Path exportPath,
            int bytesWritten,
            boolean written
    ) {
    }

    public record SyncSummary(
            String mode,
            String scope,
            int syncedCount,
            int bytesWritten,
            List<SourceSyncResult> objects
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

    public record ScopeResolutionResult(
            String objectType,
            String objectName,
            String packageName
    ) {
    }
}
