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

package com.nicolesf.abapmcp.tool;

import com.nicolesf.abapmcp.adt.SapAdtGateway;
import com.nicolesf.abapmcp.adt.PackageObjectSummary;
import com.nicolesf.abapmcp.adt.SapObjectSummary;
import com.nicolesf.abapmcp.service.ChangePreviewService;
import com.nicolesf.abapmcp.service.ConfirmationTokenService;
import com.nicolesf.abapmcp.service.SapDdicService;
import com.nicolesf.abapmcp.service.SapLearningService;
import com.nicolesf.abapmcp.service.SapSnapshotService;
import com.nicolesf.abapmcp.service.SapSyncJournalService;
import com.nicolesf.abapmcp.service.SapSourceSyncService;
import com.nicolesf.abapmcp.service.SapVersionService;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.modelcontextprotocol.server.McpServerFeatures;
import io.modelcontextprotocol.server.McpSyncServerExchange;
import io.modelcontextprotocol.spec.McpSchema;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Objects;

public class McpToolHandlers {

    private static final long UPDATE_CONFIRMATION_TTL_SECONDS = Duration.ofMinutes(5).toSeconds();

    private final SapAdtGateway gateway;
    private final ConfirmationTokenService confirmationTokenService;
    private final ChangePreviewService changePreviewService;
    private final SapSourceSyncService sourceSyncService;
    private final SapDdicService ddicService;
    private final SapVersionService versionService;
    private final SapLearningService learningService;
    private final SapSnapshotService snapshotService;
    private final SapSyncJournalService syncJournal;
    private final ObjectMapper objectMapper = new ObjectMapper();

    public McpToolHandlers(
            SapAdtGateway gateway,
            ConfirmationTokenService confirmationTokenService,
            SapSourceSyncService sourceSyncService,
            SapDdicService ddicService,
            SapVersionService versionService,
            SapLearningService learningService,
            SapSnapshotService snapshotService,
            SapSyncJournalService syncJournal
    ) {
        this.gateway = Objects.requireNonNull(gateway, "gateway");
        this.confirmationTokenService = Objects.requireNonNull(confirmationTokenService, "confirmationTokenService");
        this.sourceSyncService = Objects.requireNonNull(sourceSyncService, "sourceSyncService");
        this.ddicService = Objects.requireNonNull(ddicService, "ddicService");
        this.versionService = Objects.requireNonNull(versionService, "versionService");
        this.learningService = Objects.requireNonNull(learningService, "learningService");
        this.snapshotService = Objects.requireNonNull(snapshotService, "snapshotService");
        this.syncJournal = Objects.requireNonNull(syncJournal, "syncJournal");
        this.changePreviewService = new ChangePreviewService();
    }

    public List<McpServerFeatures.SyncToolSpecification> toolSpecifications() {
        return List.of(
                spec("sap_connect", schema(), this::connect),
                spec("sap_disconnect", schema(), this::disconnect),
                spec("sap_ping", schema(), this::ping),
                spec("sap_get_system_info", schema(), this::getSystemInfo),
                spec("sap_search_objects", searchSchema(), this::searchObjects),
                spec("sap_get_source", objectSchema(), this::getSource),
                spec("sap_get_class_source", objectSchema(), this::getClassSource),
                spec("sap_get_program_source", objectSchema(), this::getProgramSource),
                spec("sap_get_metadata", objectSchema(), this::getMetadata),
                spec("sap_get_package_objects", packageSchema(), this::getPackageObjects),
                spec("sap_get_ddic_object", objectSchema(), this::getDdicObject),
                spec("sap_where_used", whereUsedSchema(), this::whereUsed),
                spec("sap_resolve_scope", objectSchema(), this::resolveScope),
                spec("sap_get_sap_version", schema(), this::getSapVersion),
                spec("sap_check_source", sourceSchema(), this::checkSource),
                spec("sap_sync_scope", syncScopeSchema(), this::syncScope),
                spec("sap_sync_function_group", syncFunctionGroupSchema(), this::syncFunctionGroup),
                spec("sap_sync_object", syncObjectSchema(), this::syncObject),
                spec("sap_sync_package", packageSchema(), this::syncPackage),
                spec("sap_sync_repository", repositorySchema(), this::syncRepository),
                spec("sap_sync_status", schema(), this::syncStatus),
                spec("sap_sync_recent_changes", recentChangesSchema(), this::syncRecentChanges),
                spec("sap_learn_from_object", learnFromObjectSchema(), this::learnFromObject),
                spec("sap_learn_status", schema(), this::learnStatus),
                spec("sap_learn_recent_discoveries", learnRecentSchema(), this::learnRecentDiscoveries),
                spec("sap_skill_learn_insight", learnInsightSchema(), this::skillLearnInsight),
                spec("sap_skill_create_snapshot", createSnapshotSchema(), this::skillCreateSnapshot),
                spec("sap_skill_list_snapshots", listSnapshotsSchema(), this::skillListSnapshots),
                spec("sap_skill_changelog", changelogSchema(), this::skillChangelog),
                spec("sap_skill_rollback", rollbackSchema(), this::skillRollback),
                spec("sap_preview_update", updateSchema(), this::previewUpdate),
                spec("sap_update_and_activate", updateWithConfirmationSchema(), this::updateAndActivate)
        );
    }

    private McpServerFeatures.SyncToolSpecification spec(
            String name,
            Map<String, Object> schema,
            ToolHandler handler
    ) {
        return McpServerFeatures.SyncToolSpecification.builder()
                .tool(McpSchema.Tool.builder(name, schema)
                        .description(descriptionFor(name))
                        .build())
                .callHandler((exchange, request) -> handler.handle(exchange, request.arguments()))
                .build();
    }

    private String descriptionFor(String name) {
        return switch (name) {
            case "sap_connect" -> "Report connection readiness";
            case "sap_disconnect" -> "Close the current connection";
            case "sap_ping" -> "Check whether the backend is reachable";
            case "sap_get_system_info" -> "Return backend system information";
            case "sap_search_objects" -> "Search repository objects by name";
            case "sap_get_source" -> "Read source code for one object";
            case "sap_get_class_source" -> "Read class source code";
            case "sap_get_program_source" -> "Read program source code";
            case "sap_get_metadata" -> "Return object metadata";
            case "sap_get_package_objects" -> "List objects in a package";
            case "sap_get_ddic_object" -> "Resolve a DDIC object";
            case "sap_where_used" -> "Find where an object is used";
            case "sap_resolve_scope" -> "Probe how a name resolves before syncing";
            case "sap_get_sap_version" -> "Return SAP release / version info";
            case "sap_check_source" -> "Run a lightweight source check";
            case "sap_sync_scope" -> "Sync a class, program, interface, or function group to the local export directory";
            case "sap_sync_function_group" -> "Sync a function group to the local export directory";
            case "sap_sync_object" -> "Sync a specific ABAP object to the local export directory";
            case "sap_sync_package" -> "Sync all objects from a package";
            case "sap_sync_repository" -> "Sync packages that match a prefix";
            case "sap_sync_status" -> "Report local sync status and file counts";
            case "sap_sync_recent_changes" -> "List recent sync events";
            case "sap_learn_from_object" -> "Learn from a single ABAP object and persist a local knowledge card";
            case "sap_learn_status" -> "Report local learning statistics";
            case "sap_learn_recent_discoveries" -> "List recent learning discoveries";
            case "sap_skill_learn_insight" -> "Persist a reusable insight card and create a snapshot";
            case "sap_skill_create_snapshot" -> "Create a snapshot of local learning or sync state";
            case "sap_skill_list_snapshots" -> "List local snapshots";
            case "sap_skill_changelog" -> "Return the local changelog";
            case "sap_skill_rollback" -> "Rollback local learning or sync state from a snapshot";
            case "sap_preview_update" -> "Preview a source update and issue a confirmation token";
            case "sap_update_and_activate" -> "Apply a confirmed update and activate it";
            default -> "ABAP ADT tool";
        };
    }

    private Map<String, Object> schema() {
        return Map.of("type", "object", "properties", Map.of(), "additionalProperties", false);
    }

    private Map<String, Object> objectSchema() {
        return Map.of(
                "type", "object",
                "properties", Map.of(
                        "objectName", Map.of("type", "string")
                ),
                "required", List.of("objectName"),
                "additionalProperties", false
        );
    }

    private Map<String, Object> searchSchema() {
        return Map.of(
                "type", "object",
                "properties", Map.of(
                        "query", Map.of("type", "string"),
                        "limit", Map.of("type", "integer", "minimum", 1)
                ),
                "required", List.of("query"),
                "additionalProperties", false
        );
    }

    private Map<String, Object> sourceSchema() {
        return Map.of(
                "type", "object",
                "properties", Map.of(
                        "source", Map.of("type", "string")
                ),
                "required", List.of("source"),
                "additionalProperties", false
        );
    }

    private Map<String, Object> syncScopeSchema() {
        return Map.of(
                "type", "object",
                "properties", Map.of(
                        "name", Map.of("type", "string")
                ),
                "required", List.of("name"),
                "additionalProperties", false
        );
    }

    private Map<String, Object> syncObjectSchema() {
        return Map.of(
                "type", "object",
                "properties", Map.of(
                        "objectType", Map.of("type", "string"),
                        "objectName", Map.of("type", "string"),
                        "packageName", Map.of("type", "string")
                ),
                "required", List.of("objectType", "objectName"),
                "additionalProperties", false
        );
    }

    private Map<String, Object> syncFunctionGroupSchema() {
        return Map.of(
                "type", "object",
                "properties", Map.of(
                        "functionGroup", Map.of("type", "string")
                ),
                "required", List.of("functionGroup"),
                "additionalProperties", false
        );
    }

    private Map<String, Object> packageSchema() {
        return Map.of(
                "type", "object",
                "properties", Map.of(
                        "packageName", Map.of("type", "string")
                ),
                "required", List.of("packageName"),
                "additionalProperties", false
        );
    }

    private Map<String, Object> repositorySchema() {
        return Map.of(
                "type", "object",
                "properties", Map.of(
                        "packagePrefix", Map.of("type", "string")
                ),
                "additionalProperties", false
        );
    }

    private Map<String, Object> recentChangesSchema() {
        return Map.of(
                "type", "object",
                "properties", Map.of(
                        "since", Map.of("type", "string"),
                        "limit", Map.of("type", "integer", "minimum", 1)
                ),
                "additionalProperties", false
        );
    }

    private Map<String, Object> learnFromObjectSchema() {
        return Map.of(
                "type", "object",
                "properties", Map.of(
                        "objectType", Map.of("type", "string"),
                        "objectName", Map.of("type", "string")
                ),
                "required", List.of("objectType", "objectName"),
                "additionalProperties", false
        );
    }

    private Map<String, Object> learnInsightSchema() {
        return Map.ofEntries(
                Map.entry("type", "object"),
                Map.entry("properties", Map.ofEntries(
                        Map.entry("kind", Map.of("type", "string")),
                        Map.entry("name", Map.of("type", "string")),
                        Map.entry("source", Map.of("type", "string")),
                        Map.entry("purpose", Map.of("type", "string")),
                        Map.entry("workflow", Map.of("type", "string")),
                        Map.entry("guidelines", Map.of("type", "string")),
                        Map.entry("antiPatterns", Map.of("type", "string")),
                        Map.entry("exampleSnippet", Map.of("type", "string")),
                        Map.entry("relatedRefs", Map.of("type", "array", "items", Map.of("type", "string"))),
                        Map.entry("forceUpdate", Map.of("type", "boolean")),
                        Map.entry("confidence", Map.of("type", "number"))
                )),
                Map.entry("required", List.of("kind", "name", "source", "purpose")),
                Map.entry("additionalProperties", false)
        );
    }

    private Map<String, Object> learnRecentSchema() {
        return Map.of(
                "type", "object",
                "properties", Map.of(
                        "since", Map.of("type", "string"),
                        "limit", Map.of("type", "integer", "minimum", 1)
                ),
                "additionalProperties", false
        );
    }

    private Map<String, Object> createSnapshotSchema() {
        return Map.of(
                "type", "object",
                "properties", Map.of(
                        "scope", Map.of("type", "string", "enum", List.of("learned", "sync", "all")),
                        "label", Map.of("type", "string")
                ),
                "additionalProperties", false
        );
    }

    private Map<String, Object> listSnapshotsSchema() {
        return Map.of(
                "type", "object",
                "properties", Map.of(
                        "limit", Map.of("type", "integer", "minimum", 1)
                ),
                "additionalProperties", false
        );
    }

    private Map<String, Object> changelogSchema() {
        return Map.of(
                "type", "object",
                "properties", Map.of(
                        "limit", Map.of("type", "integer", "minimum", 1)
                ),
                "additionalProperties", false
        );
    }

    private Map<String, Object> rollbackSchema() {
        return Map.of(
                "type", "object",
                "properties", Map.of(
                        "snapshotId", Map.of("type", "string"),
                        "scope", Map.of("type", "string", "enum", List.of("learned", "sync", "all"))
                ),
                "required", List.of("snapshotId"),
                "additionalProperties", false
        );
    }

    private Map<String, Object> whereUsedSchema() {
        return Map.of(
                "type", "object",
                "properties", Map.of(
                        "objectType", Map.of("type", "string"),
                        "objectName", Map.of("type", "string")
                ),
                "required", List.of("objectType", "objectName"),
                "additionalProperties", false
        );
    }

    private Map<String, Object> updateSchema() {
        return Map.of(
                "type", "object",
                "properties", Map.of(
                        "objectName", Map.of("type", "string"),
                        "newSource", Map.of("type", "string")
                ),
                "required", List.of("objectName", "newSource"),
                "additionalProperties", false
        );
    }

    private Map<String, Object> updateWithConfirmationSchema() {
        return Map.of(
                "type", "object",
                "properties", Map.of(
                        "objectName", Map.of("type", "string"),
                        "newSource", Map.of("type", "string"),
                        "confirmationToken", Map.of("type", "string")
                ),
                "required", List.of("objectName", "newSource", "confirmationToken"),
                "additionalProperties", false
        );
    }

    private McpSchema.CallToolResult connect(McpSyncServerExchange exchange, Map<String, Object> args) {
        if (!gateway.isConfigured()) {
            return errorResult(gateway.initializationGuide());
        }
        return textResult(gateway.connectionSummary());
    }

    private McpSchema.CallToolResult disconnect(McpSyncServerExchange exchange, Map<String, Object> args) {
        return textResult("Disconnected.");
    }

    private McpSchema.CallToolResult ping(McpSyncServerExchange exchange, Map<String, Object> args) {
        if (!gateway.isConfigured()) {
            return errorResult(gateway.initializationGuide());
        }
        return textResult(gateway.ping());
    }

    private McpSchema.CallToolResult getSystemInfo(McpSyncServerExchange exchange, Map<String, Object> args) {
        if (!gateway.isConfigured()) {
            return errorResult(gateway.initializationGuide());
        }
        return textResult(gateway.getSystemInfo());
    }

    private McpSchema.CallToolResult searchObjects(McpSyncServerExchange exchange, Map<String, Object> args) {
        if (!gateway.isConfigured()) {
            return errorResult(gateway.initializationGuide());
        }
        var query = asString(args, "query");
        var limit = asInt(args, "limit", 20);
        var results = gateway.searchObjects(query, limit);
        var body = new StringBuilder();
        body.append("Found ").append(results.size()).append(" object(s)").append(System.lineSeparator());
        for (var result : results) {
            body.append("- ")
                    .append(result.name())
                    .append(" [")
                    .append(result.type())
                    .append("] ")
                    .append(result.packageName())
                    .append(" - ")
                    .append(result.description())
                    .append(System.lineSeparator());
        }
        return textResult(body.toString().stripTrailing());
    }

    private McpSchema.CallToolResult getSource(McpSyncServerExchange exchange, Map<String, Object> args) {
        if (!gateway.isConfigured()) {
            return errorResult(gateway.initializationGuide());
        }
        var objectName = asString(args, "objectName");
        return textResult(gateway.getSource(objectName));
    }

    private McpSchema.CallToolResult getClassSource(McpSyncServerExchange exchange, Map<String, Object> args) {
        if (!gateway.isConfigured()) {
            return errorResult(gateway.initializationGuide());
        }
        var objectName = asString(args, "objectName");
        return textResult(gateway.getSource("CLASS", objectName));
    }

    private McpSchema.CallToolResult getProgramSource(McpSyncServerExchange exchange, Map<String, Object> args) {
        if (!gateway.isConfigured()) {
            return errorResult(gateway.initializationGuide());
        }
        var objectName = asString(args, "objectName");
        return textResult(gateway.getSource("PROGRAM", objectName));
    }

    private McpSchema.CallToolResult getMetadata(McpSyncServerExchange exchange, Map<String, Object> args) {
        if (!gateway.isConfigured()) {
            return errorResult(gateway.initializationGuide());
        }
        var objectName = asString(args, "objectName");
        var object = gateway.getMetadata(objectName);
        return textResult("""
                {
                  "type": "%s",
                  "name": "%s",
                  "package": "%s",
                  "description": "%s"
                }
                """.formatted(object.type(), object.name(), object.packageName(), object.description()));
    }

    private McpSchema.CallToolResult getPackageObjects(McpSyncServerExchange exchange, Map<String, Object> args) {
        if (!gateway.isConfigured()) {
            return errorResult(gateway.initializationGuide());
        }
        var packageName = asString(args, "packageName");
        return textResult(packageObjectsJson(gateway.listPackageObjects(packageName)));
    }

    private McpSchema.CallToolResult getDdicObject(McpSyncServerExchange exchange, Map<String, Object> args) {
        if (!gateway.isConfigured()) {
            return errorResult(gateway.initializationGuide());
        }
        var objectName = asString(args, "objectName");
        return textResult(ddicService.toJson(ddicService.resolveDdIc(objectName)));
    }

    private McpSchema.CallToolResult whereUsed(McpSyncServerExchange exchange, Map<String, Object> args) {
        if (!gateway.isConfigured()) {
            return errorResult(gateway.initializationGuide());
        }
        var objectType = asString(args, "objectType");
        var objectName = asString(args, "objectName");
        var refs = gateway.whereUsed(objectType, objectName);
        return textResult(packageObjectsJson(refs.stream().map(this::asPackageObject).toList()));
    }

    private McpSchema.CallToolResult resolveScope(McpSyncServerExchange exchange, Map<String, Object> args) {
        if (!gateway.isConfigured()) {
            return errorResult(gateway.initializationGuide());
        }
        var name = asString(args, "objectName");
        var result = sourceSyncService.probeScope(name);
        return textResult("""
                {
                  "objectType": "%s",
                  "objectName": "%s",
                  "packageName": "%s"
                }
                """.formatted(result.objectType(), result.objectName(), result.packageName()));
    }

    private McpSchema.CallToolResult getSapVersion(McpSyncServerExchange exchange, Map<String, Object> args) {
        if (!gateway.isConfigured()) {
            return errorResult(gateway.initializationGuide());
        }
        return textResult(versionService.toJson(versionService.getVersionInfo()));
    }

    private McpSchema.CallToolResult checkSource(McpSyncServerExchange exchange, Map<String, Object> args) {
        var source = asString(args, "source");
        var ok = source.contains("CLASS") && source.contains("ENDCLASS.");
        if (!ok) {
            return errorResult("Lightweight check failed: source must contain CLASS and ENDCLASS.");
        }
        return textResult("Source check passed.");
    }

    private McpSchema.CallToolResult syncScope(McpSyncServerExchange exchange, Map<String, Object> args) {
        if (!gateway.isConfigured()) {
            return errorResult(gateway.initializationGuide());
        }
        var name = asString(args, "name");
        var result = sourceSyncService.syncScope(name);
        return textResult(syncResultJson(result));
    }

    private McpSchema.CallToolResult syncFunctionGroup(McpSyncServerExchange exchange, Map<String, Object> args) {
        if (!gateway.isConfigured()) {
            return errorResult(gateway.initializationGuide());
        }
        var functionGroup = asString(args, "functionGroup");
        var result = sourceSyncService.syncFunctionGroup(functionGroup);
        return textResult(syncResultJson(result));
    }

    private McpSchema.CallToolResult syncObject(McpSyncServerExchange exchange, Map<String, Object> args) {
        if (!gateway.isConfigured()) {
            return errorResult(gateway.initializationGuide());
        }
        var objectType = asString(args, "objectType");
        var objectName = asString(args, "objectName");
        var packageName = asOptionalString(args, "packageName");
        var result = sourceSyncService.syncObject(objectType, objectName, packageName);
        return textResult(syncResultJson(result));
    }

    private McpSchema.CallToolResult syncPackage(McpSyncServerExchange exchange, Map<String, Object> args) {
        if (!gateway.isConfigured()) {
            return errorResult(gateway.initializationGuide());
        }
        var packageName = asString(args, "packageName");
        var result = sourceSyncService.syncPackage(packageName);
        return textResult(syncSummaryJson(result));
    }

    private McpSchema.CallToolResult syncRepository(McpSyncServerExchange exchange, Map<String, Object> args) {
        if (!gateway.isConfigured()) {
            return errorResult(gateway.initializationGuide());
        }
        var packagePrefix = asOptionalString(args, "packagePrefix");
        var result = sourceSyncService.syncRepository(packagePrefix);
        return textResult(syncSummaryJson(result));
    }

    private McpSchema.CallToolResult syncStatus(McpSyncServerExchange exchange, Map<String, Object> args) {
        if (!gateway.isConfigured()) {
            return errorResult(gateway.initializationGuide());
        }
        return textResult(objectMapperWrite(syncStatusJson(sourceSyncService.syncStatus())));
    }

    private McpSchema.CallToolResult syncRecentChanges(McpSyncServerExchange exchange, Map<String, Object> args) {
        if (!gateway.isConfigured()) {
            return errorResult(gateway.initializationGuide());
        }
        var limit = asInt(args, "limit", 20);
        var since = asOptionalString(args, "since");
        return textResult(objectMapperWrite(syncEventsJson(sourceSyncService.recentChanges(limit, since))));
    }

    private McpSchema.CallToolResult learnFromObject(McpSyncServerExchange exchange, Map<String, Object> args) {
        if (!gateway.isConfigured()) {
            return errorResult(gateway.initializationGuide());
        }
        var objectType = asString(args, "objectType");
        var objectName = asString(args, "objectName");
        return textResult(objectMapperWrite(learningResultJson(learningService.learnFromObject(objectType, objectName))));
    }

    private McpSchema.CallToolResult learnStatus(McpSyncServerExchange exchange, Map<String, Object> args) {
        if (!gateway.isConfigured()) {
            return errorResult(gateway.initializationGuide());
        }
        return textResult(objectMapperWrite(learningStatusJson(learningService.status())));
    }

    private McpSchema.CallToolResult learnRecentDiscoveries(McpSyncServerExchange exchange, Map<String, Object> args) {
        if (!gateway.isConfigured()) {
            return errorResult(gateway.initializationGuide());
        }
        var limit = asInt(args, "limit", 20);
        var since = asOptionalString(args, "since");
        return textResult(objectMapperWrite(learningDiscoveriesJson(learningService.recentDiscoveries(limit, since))));
    }

    private McpSchema.CallToolResult skillLearnInsight(McpSyncServerExchange exchange, Map<String, Object> args) {
        if (!gateway.isConfigured()) {
            return errorResult(gateway.initializationGuide());
        }
        var kind = asString(args, "kind");
        var name = asString(args, "name");
        var source = asString(args, "source");
        var purpose = asString(args, "purpose");
        var workflow = asOptionalString(args, "workflow");
        var guidelines = asOptionalString(args, "guidelines");
        var antiPatterns = asOptionalString(args, "antiPatterns");
        var exampleSnippet = asOptionalString(args, "exampleSnippet");
        var relatedRefs = asStringList(args, "relatedRefs");
        var forceUpdate = asBoolean(args, "forceUpdate", true);
        var confidence = asDouble(args, "confidence", 0.95);
        return textResult(objectMapperWrite(learningResultJson(learningService.learnInsight(
                kind,
                name,
                source,
                purpose,
                workflow == null ? "" : workflow,
                guidelines == null ? "" : guidelines,
                antiPatterns == null ? "" : antiPatterns,
                exampleSnippet == null ? "" : exampleSnippet,
                relatedRefs,
                forceUpdate,
                confidence
        ))));
    }

    private McpSchema.CallToolResult skillCreateSnapshot(McpSyncServerExchange exchange, Map<String, Object> args) {
        if (!gateway.isConfigured()) {
            return errorResult(gateway.initializationGuide());
        }
        var scope = asOptionalString(args, "scope");
        var label = asOptionalString(args, "label");
        var snapshotId = snapshotService.createSnapshot(scope == null ? "all" : scope, "manual", label == null ? Map.of() : Map.of("label", label));
        return textResult("""
                {
                  "snapshotId": "%s",
                  "scope": "%s"
                }
                """.formatted(snapshotId, scope == null ? "all" : scope));
    }

    private McpSchema.CallToolResult skillListSnapshots(McpSyncServerExchange exchange, Map<String, Object> args) {
        if (!gateway.isConfigured()) {
            return errorResult(gateway.initializationGuide());
        }
        var limit = asInt(args, "limit", 20);
        return textResult(objectMapperWrite(snapshotListJson(snapshotService.listSnapshots(limit))));
    }

    private McpSchema.CallToolResult skillChangelog(McpSyncServerExchange exchange, Map<String, Object> args) {
        if (!gateway.isConfigured()) {
            return errorResult(gateway.initializationGuide());
        }
        var limit = asInt(args, "limit", 200);
        return textResult(snapshotService.readChangelog(limit));
    }

    private McpSchema.CallToolResult skillRollback(McpSyncServerExchange exchange, Map<String, Object> args) {
        if (!gateway.isConfigured()) {
            return errorResult(gateway.initializationGuide());
        }
        var snapshotId = asString(args, "snapshotId");
        var scope = asOptionalString(args, "scope");
        return textResult(objectMapperWrite(rollbackJson(snapshotService.rollback(snapshotId, scope == null ? "all" : scope))));
    }

    private McpSchema.CallToolResult previewUpdate(McpSyncServerExchange exchange, Map<String, Object> args) {
        if (!gateway.isConfigured()) {
            return errorResult(gateway.initializationGuide());
        }
        var objectName = asString(args, "objectName");
        var newSource = asString(args, "newSource");
        var preview = gateway.previewUpdate(objectName, newSource);
        var token = confirmationTokenService.issue(objectName, UPDATE_CONFIRMATION_TTL_SECONDS);
        return textResult("""
                {
                  "objectName": "%s",
                  "confirmationToken": "%s",
                  "expiresInSeconds": %d,
                  "diff": %s
                }
                """.formatted(
                objectName,
                token.value(),
                UPDATE_CONFIRMATION_TTL_SECONDS,
                jsonEscape(preview.diff())
        ));
    }

    private McpSchema.CallToolResult updateAndActivate(McpSyncServerExchange exchange, Map<String, Object> args) {
        if (!gateway.isConfigured()) {
            return errorResult(gateway.initializationGuide());
        }
        var objectName = asString(args, "objectName");
        var newSource = asString(args, "newSource");
        var confirmationToken = asString(args, "confirmationToken");
        confirmationTokenService.requireValid(confirmationToken, objectName);
        var result = gateway.updateAndActivate(objectName, newSource);
        return textResult("""
                {
                  "objectName": "%s",
                  "activated": %s,
                  "diff": %s
                }
                """.formatted(
                objectName,
                result.activated(),
                jsonEscape(result.diff())
        ));
    }

    private String jsonEscape(String value) {
        return "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
    }

    private String objectMapperWrite(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to serialize MCP response", ex);
        }
    }

    private Map<String, Object> learningResultJson(SapLearningService.LearningResult result) {
        return Map.of(
                "kind", result.kind(),
                "name", result.name(),
                "cardPath", result.cardPath().toString(),
                "snapshotId", result.snapshotId(),
                "updated", result.updated(),
                "learnedCount", result.learnedCount(),
                "recentDiscoveries", learningDiscoveriesJson(result.recentDiscoveries())
        );
    }

    private Map<String, Object> learningStatusJson(SapLearningService.LearningStatus status) {
        return Map.of(
                "learnedCount", status.learnedCount(),
                "byKind", status.byKind(),
                "recentDiscoveries", learningDiscoveriesJson(status.recentDiscoveries()),
                "changelogPath", status.changelogPath().toString()
        );
    }

    private List<Map<String, Object>> learningDiscoveriesJson(List<SapLearningService.Discovery> discoveries) {
        return discoveries.stream().map(discovery -> Map.<String, Object>of(
                "action", discovery.action(),
                "kind", discovery.kind(),
                "name", discovery.name(),
                "snapshotId", discovery.snapshotId(),
                "createdAt", discovery.createdAt(),
                "summary", discovery.summary(),
                "cardPath", discovery.cardPath(),
                "confidence", discovery.confidence()
        )).toList();
    }

    private Map<String, Object> snapshotListJson(List<SapSnapshotService.SnapshotRecord> snapshots) {
        return Map.of(
                "count", snapshots.size(),
                "snapshots", snapshots.stream().map(snapshot -> Map.<String, Object>of(
                        "snapshotId", snapshot.snapshotId(),
                        "createdAt", snapshot.createdAt(),
                        "scope", snapshot.scope(),
                        "trigger", snapshot.trigger(),
                        "label", snapshot.label(),
                        "stateFiles", snapshot.stateFiles(),
                        "exportFiles", snapshot.exportFiles(),
                        "manifestPath", snapshot.manifestPath().toString()
                )).toList()
        );
    }

    private Map<String, Object> rollbackJson(SapSnapshotService.RollbackResult result) {
        return Map.of(
                "snapshotId", result.snapshotId(),
                "scope", result.scope(),
                "restoredFiles", result.restoredFiles(),
                "removedFiles", result.removedFiles()
        );
    }

    private Map<String, Object> syncStatusJson(SapSourceSyncService.SyncStatus status) {
        return Map.of(
                "exportDir", status.exportDir().toString(),
                "fileCount", status.fileCount(),
                "totalBytes", status.totalBytes(),
                "eventCount", status.eventCount(),
                "lastSyncAt", status.lastSyncAt()
        );
    }

    private List<Map<String, Object>> syncEventsJson(List<SapSyncJournalService.SyncEvent> events) {
        return events.stream().map(event -> Map.<String, Object>of(
                "createdAt", event.createdAt(),
                "action", event.action(),
                "scope", event.scope(),
                "objectType", event.objectType(),
                "objectName", event.objectName(),
                "packageName", event.packageName(),
                "exportPath", event.exportPath(),
                "bytesWritten", event.bytesWritten(),
                "written", event.written()
        )).toList();
    }

    private String syncResultJson(SapSourceSyncService.SourceSyncResult result) {
        return """
                {
                  "objectType": "%s",
                  "objectName": "%s",
                  "packageName": "%s",
                  "exportPath": "%s",
                  "bytesWritten": %d,
                  "written": %s
                }
                """.formatted(
                result.objectType(),
                result.objectName(),
                result.packageName(),
                result.exportPath(),
                result.bytesWritten(),
                result.written()
        );
    }

    private String syncSummaryJson(SapSourceSyncService.SyncSummary result) {
        var rows = new StringBuilder();
        rows.append("[");
        for (var i = 0; i < result.objects().size(); i++) {
            if (i > 0) {
                rows.append(",");
            }
            rows.append(syncResultJson(result.objects().get(i)));
        }
        rows.append("]");
        return """
                {
                  "mode": "%s",
                  "scope": "%s",
                  "syncedCount": %d,
                  "bytesWritten": %d,
                  "objects": %s
                }
                """.formatted(result.mode(), result.scope(), result.syncedCount(), result.bytesWritten(), rows);
    }

    private String packageObjectsJson(List<?> objects) {
        var body = new StringBuilder("[");
        for (var i = 0; i < objects.size(); i++) {
            if (i > 0) {
                body.append(",");
            }
            body.append(objectJson(objects.get(i)));
        }
        body.append("]");
        return body.toString();
    }

    private String objectJson(Object object) {
        if (object instanceof PackageObjectSummary p) {
            return """
                    {
                      "name": "%s",
                      "objectType": "%s",
                      "uri": "%s",
                      "description": "%s"
                    }
                    """.formatted(p.name(), p.objectType(), p.uri(), p.description());
        }
        if (object instanceof SapObjectSummary s) {
            return """
                    {
                      "name": "%s",
                      "objectType": "%s",
                      "package": "%s",
                      "description": "%s"
                    }
                    """.formatted(s.name(), s.type(), s.packageName(), s.description());
        }
        return "\"\"";
    }

    private PackageObjectSummary asPackageObject(SapObjectSummary summary) {
        return new PackageObjectSummary(summary.name(), summary.type(), "", summary.description());
    }

    private String asString(Map<String, Object> args, String name) {
        var value = args.get(name);
        if (value == null) {
            throw new IllegalArgumentException("Missing required argument: " + name);
        }
        return value.toString();
    }

    private String asOptionalString(Map<String, Object> args, String name) {
        var value = args.get(name);
        return value == null ? null : value.toString();
    }

    private List<String> asStringList(Map<String, Object> args, String name) {
        var value = args.get(name);
        if (value == null) {
            return List.of();
        }
        if (value instanceof List<?> list) {
            return list.stream().map(Object::toString).toList();
        }
        return List.of(value.toString());
    }

    private boolean asBoolean(Map<String, Object> args, String name, boolean defaultValue) {
        var value = args.get(name);
        if (value == null) {
            return defaultValue;
        }
        if (value instanceof Boolean bool) {
            return bool;
        }
        return Boolean.parseBoolean(value.toString());
    }

    private double asDouble(Map<String, Object> args, String name, double defaultValue) {
        var value = args.get(name);
        if (value == null) {
            return defaultValue;
        }
        if (value instanceof Number number) {
            return number.doubleValue();
        }
        return Double.parseDouble(value.toString());
    }

    private int asInt(Map<String, Object> args, String name, int defaultValue) {
        var value = args.get(name);
        if (value == null) {
            return defaultValue;
        }
        if (value instanceof Number number) {
            return number.intValue();
        }
        return Integer.parseInt(value.toString());
    }

    private McpSchema.CallToolResult textResult(String text) {
        return McpSchema.CallToolResult.builder()
                .addTextContent(text)
                .build();
    }

    private McpSchema.CallToolResult errorResult(String message) {
        return McpSchema.CallToolResult.builder()
                .isError(true)
                .addTextContent(message)
                .build();
    }

    @FunctionalInterface
    private interface ToolHandler {
        McpSchema.CallToolResult handle(McpSyncServerExchange exchange, Map<String, Object> args);
    }
}
