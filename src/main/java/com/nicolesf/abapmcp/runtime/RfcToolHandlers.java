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

package com.nicolesf.abapmcp.runtime;

import com.nicolesf.abapmcp.rfc.SapRfcGateway;
import io.modelcontextprotocol.server.McpServerFeatures;
import io.modelcontextprotocol.server.McpSyncServerExchange;
import io.modelcontextprotocol.spec.McpSchema;

import java.util.List;
import java.util.Map;
import java.util.Objects;

public class RfcToolHandlers {

    private final SapRfcGateway gateway;

    public RfcToolHandlers(SapRfcGateway gateway) {
        this.gateway = Objects.requireNonNull(gateway, "gateway");
    }

    public List<McpServerFeatures.SyncToolSpecification> toolSpecifications() {
        return List.of(
                spec("sap_call_rfc", callSchema(), this::callRfc),
                spec("sap_read_table", readTableSchema(), this::readTable),
                spec("sap_system_info", schema(), this::systemInfo),
                spec("sap_switch_system", switchSchema(), this::switchSystem),
                spec("sap_get_cost_center", costCenterSchema(), this::getCostCenter),
                spec("sap_get_profit_center", profitCenterSchema(), this::getProfitCenter),
                spec("sap_get_employee", employeeSchema(), this::getEmployee),
                spec("sap_get_org_units", orgUnitSchema(), this::getOrgUnits)
        );
    }

    private McpServerFeatures.SyncToolSpecification spec(String name, Map<String, Object> schema, ToolHandler handler) {
        return McpServerFeatures.SyncToolSpecification.builder()
                .tool(McpSchema.Tool.builder(name, schema)
                        .description(descriptionFor(name))
                        .build())
                .callHandler((exchange, request) -> handler.handle(exchange, request.arguments()))
                .build();
    }

    private String descriptionFor(String name) {
        return switch (name) {
            case "sap_call_rfc" -> "调用任意 SAP RFC 函数模块或 BAPI";
            case "sap_read_table" -> "读取 SAP 数据库表内容";
            case "sap_system_info" -> "获取当前连接的 SAP 系统信息";
            case "sap_switch_system" -> "切换 SAP 连接系统";
            case "sap_get_cost_center" -> "查询成本中心信息";
            case "sap_get_profit_center" -> "查询利润中心信息";
            case "sap_get_employee" -> "查询员工基本信息";
            case "sap_get_org_units" -> "查询组织单元信息";
            default -> "SAP RFC tool";
        };
    }

    private Map<String, Object> schema() {
        return Map.of("type", "object", "properties", Map.of(), "additionalProperties", false);
    }

    private Map<String, Object> callSchema() {
        return Map.of(
                "type", "object",
                "properties", Map.of(
                        "function_name", Map.of("type", "string"),
                        "params", Map.of("type", "object")
                ),
                "required", List.of("function_name"),
                "additionalProperties", false
        );
    }

    private Map<String, Object> readTableSchema() {
        return Map.of(
                "type", "object",
                "properties", Map.of(
                        "table_name", Map.of("type", "string"),
                        "fields", Map.of("type", "array", "items", Map.of("type", "string")),
                        "where_clause", Map.of("type", "string"),
                        "max_rows", Map.of("type", "integer")
                ),
                "required", List.of("table_name"),
                "additionalProperties", false
        );
    }

    private Map<String, Object> switchSchema() {
        return Map.of(
                "type", "object",
                "properties", Map.of(
                        "system_id", Map.of("type", "string")
                ),
                "required", List.of("system_id"),
                "additionalProperties", false
        );
    }

    private Map<String, Object> costCenterSchema() {
        return Map.of(
                "type", "object",
                "properties", Map.of(
                        "controlling_area", Map.of("type", "string"),
                        "cost_center", Map.of("type", "string")
                ),
                "additionalProperties", false
        );
    }

    private Map<String, Object> profitCenterSchema() {
        return Map.of(
                "type", "object",
                "properties", Map.of(
                        "controlling_area", Map.of("type", "string"),
                        "profit_center", Map.of("type", "string")
                ),
                "additionalProperties", false
        );
    }

    private Map<String, Object> employeeSchema() {
        return Map.of(
                "type", "object",
                "properties", Map.of(
                        "employee_number", Map.of("type", "string")
                ),
                "additionalProperties", false
        );
    }

    private Map<String, Object> orgUnitSchema() {
        return Map.of(
                "type", "object",
                "properties", Map.of(
                        "org_unit", Map.of("type", "string")
                ),
                "additionalProperties", false
        );
    }

    private McpSchema.CallToolResult callRfc(McpSyncServerExchange exchange, Map<String, Object> args) {
        if (!gateway.isConfigured()) {
            return errorResult(gateway.initializationGuide());
        }
        var functionName = asString(args, "function_name");
        var params = asMap(args, "params");
        return textResult(toJson(gateway.callRfc(functionName, params)));
    }

    private McpSchema.CallToolResult readTable(McpSyncServerExchange exchange, Map<String, Object> args) {
        if (!gateway.isConfigured()) {
            return errorResult(gateway.initializationGuide());
        }
        var tableName = asString(args, "table_name");
        var fields = asStringList(args, "fields");
        var whereClause = asOptionalString(args, "where_clause");
        var maxRows = asInt(args, "max_rows", 100);
        return textResult(toJson(gateway.readTable(tableName, fields, whereClause == null ? "" : whereClause, maxRows)));
    }

    private McpSchema.CallToolResult systemInfo(McpSyncServerExchange exchange, Map<String, Object> args) {
        if (!gateway.isConfigured()) {
            return errorResult(gateway.initializationGuide());
        }
        return textResult(gateway.systemInfo());
    }

    private McpSchema.CallToolResult switchSystem(McpSyncServerExchange exchange, Map<String, Object> args) {
        if (!gateway.isConfigured()) {
            return errorResult(gateway.initializationGuide());
        }
        var systemId = asString(args, "system_id");
        return textResult(gateway.switchSystem(systemId));
    }

    private McpSchema.CallToolResult getCostCenter(McpSyncServerExchange exchange, Map<String, Object> args) {
        if (!gateway.isConfigured()) {
            return errorResult(gateway.initializationGuide());
        }
        var area = asOptionalString(args, "controlling_area");
        var costCenter = asOptionalString(args, "cost_center");
        return textResult(toJson(gateway.getCostCenter(area == null ? "1000" : area, costCenter == null ? "" : costCenter)));
    }

    private McpSchema.CallToolResult getProfitCenter(McpSyncServerExchange exchange, Map<String, Object> args) {
        if (!gateway.isConfigured()) {
            return errorResult(gateway.initializationGuide());
        }
        var area = asOptionalString(args, "controlling_area");
        var profitCenter = asOptionalString(args, "profit_center");
        return textResult(toJson(gateway.getProfitCenter(area == null ? "1000" : area, profitCenter == null ? "" : profitCenter)));
    }

    private McpSchema.CallToolResult getEmployee(McpSyncServerExchange exchange, Map<String, Object> args) {
        if (!gateway.isConfigured()) {
            return errorResult(gateway.initializationGuide());
        }
        var employeeNumber = asOptionalString(args, "employee_number");
        return textResult(toJson(gateway.getEmployee(employeeNumber == null ? "" : employeeNumber)));
    }

    private McpSchema.CallToolResult getOrgUnits(McpSyncServerExchange exchange, Map<String, Object> args) {
        if (!gateway.isConfigured()) {
            return errorResult(gateway.initializationGuide());
        }
        var orgUnit = asOptionalString(args, "org_unit");
        return textResult(toJson(gateway.getOrgUnits(orgUnit == null ? "" : orgUnit)));
    }

    private String toJson(Object value) {
        try {
            return new com.fasterxml.jackson.databind.ObjectMapper().writeValueAsString(value);
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to serialize RFC response", ex);
        }
    }

    private McpSchema.CallToolResult textResult(String text) {
        return McpSchema.CallToolResult.builder().addTextContent(text).build();
    }

    private McpSchema.CallToolResult errorResult(String message) {
        return McpSchema.CallToolResult.builder().isError(true).addTextContent(message).build();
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

    @SuppressWarnings("unchecked")
    private Map<String, Object> asMap(Map<String, Object> args, String name) {
        var value = args.get(name);
        if (value == null) {
            return Map.of();
        }
        if (value instanceof Map<?, ?> map) {
            return (Map<String, Object>) map;
        }
        throw new IllegalArgumentException("Argument '" + name + "' must be an object");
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

    @FunctionalInterface
    private interface ToolHandler {
        McpSchema.CallToolResult handle(McpSyncServerExchange exchange, Map<String, Object> args);
    }
}
