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

package com.nicolesf.abapmcp.rfc;

import com.nicolesf.abapmcp.runtime.RfcProxyConfig;
import com.sap.conn.jco.JCoDestination;
import com.sap.conn.jco.JCoDestinationManager;
import com.sap.conn.jco.JCoException;
import com.sap.conn.jco.JCoFunction;
import com.sap.conn.jco.JCoParameterList;
import com.sap.conn.jco.JCoRecord;
import com.sap.conn.jco.JCoTable;
import com.sap.conn.jco.ext.DestinationDataEventListener;
import com.sap.conn.jco.ext.DestinationDataProvider;
import com.sap.conn.jco.ext.Environment;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Properties;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;

public class JcoSapRfcGateway implements SapRfcGateway {

    private static final java.util.concurrent.atomic.AtomicBoolean LIBRARY_LOADED = new java.util.concurrent.atomic.AtomicBoolean(false);
    private static final RfcReadTableParser TABLE_PARSER = new RfcReadTableParser();

    private final RfcProxyConfig config;
    private final AtomicReference<String> currentSystemId;
    private final Map<String, Properties> destinations = new ConcurrentHashMap<>();

    public JcoSapRfcGateway(RfcProxyConfig config) {
        this.config = Objects.requireNonNull(config, "config");
        this.currentSystemId = new AtomicReference<>(config.defaultSystemId());
        loadNativeLibraryIfPresent(config.jcoLibraryDir());
        registerProvider();
        for (var systemId : config.systems().keySet()) {
            destinations.put(systemId, config.destinationProperties(systemId));
        }
    }

    @Override
    public boolean isConfigured() {
        return config.isConfigured();
    }

    @Override
    public String initializationGuide() {
        return config.initializationGuide();
    }

    @Override
    public String systemInfo() {
        var destination = destination();
        try {
            destination.ping();
            var attrs = destination.getAttributes();
            var info = callRfc("RFC_SYSTEM_INFO", Map.of());
            return toJson(Map.of(
                    "system_id", attrs.getSystemID(),
                    "hostname", attrs.getHost(),
                    "client", attrs.getClient(),
                    "user", attrs.getUser(),
                    "language", attrs.getLanguage(),
                    "current_config", currentSystemId.get(),
                    "available_systems", new ArrayList<>(config.systems().keySet()),
                    "rfc_system_info", info
            ));
        } catch (Exception ex) {
            return toJson(Map.of(
                    "system_id", currentSystemId.get(),
                    "error", ex.getMessage(),
                    "available_systems", new ArrayList<>(config.systems().keySet())
            ));
        }
    }

    @Override
    public String switchSystem(String systemId) {
        var normalized = normalizeSystemId(systemId);
        if (!config.systems().containsKey(normalized)) {
            return "系统 " + normalized + " 不存在。可用系统: " + String.join(", ", config.systems().keySet());
        }
        currentSystemId.set(normalized);
        try {
            var attrs = destination().getAttributes();
            return "已切换到 " + normalized + " (主机: " + attrs.getHost() + ", 客户端: " + attrs.getClient() + ", 语言: " + attrs.getLanguage() + ")";
        } catch (Exception ex) {
            return "切换到 " + normalized + " 失败: " + ex.getMessage();
        }
    }

    @Override
    public Map<String, Object> callRfc(String functionName, Map<String, Object> params) {
        try {
            var function = function(functionName);
            applyParams(function, params);
            function.execute(destination());
            return serializeFunction(function);
        } catch (JCoException ex) {
            throw new IllegalStateException("RFC 调用失败: " + functionName + " - " + ex.getMessage(), ex);
        }
    }

    @Override
    public List<Map<String, Object>> readTable(String tableName, List<String> fields, String whereClause, int maxRows) {
        try {
            var function = function("RFC_READ_TABLE");
            function.getImportParameterList().setValue("QUERY_TABLE", tableName);
            function.getImportParameterList().setValue("ROWCOUNT", maxRows);
            function.getImportParameterList().setValue("DELIMITER", "|");
            if (fields != null && !fields.isEmpty()) {
                var fieldsTable = function.getTableParameterList().getTable("FIELDS");
                for (var field : fields) {
                    fieldsTable.appendRow();
                    fieldsTable.setValue("FIELDNAME", field);
                }
            }
            if (whereClause != null && !whereClause.isBlank()) {
                var optionsTable = function.getTableParameterList().getTable("OPTIONS");
                for (var segment : splitWhereClause(whereClause)) {
                    optionsTable.appendRow();
                    optionsTable.setValue("TEXT", segment);
                }
            }
            function.execute(destination());
            var rows = function.getTableParameterList().getTable("DATA");
            var fieldInfo = function.getTableParameterList().getTable("FIELDS");
            return parseTable(rows, fieldInfo);
        } catch (JCoException ex) {
            throw new IllegalStateException("读取 SAP 表失败: " + tableName + " - " + ex.getMessage(), ex);
        }
    }

    @Override
    public List<Map<String, Object>> getCostCenter(String controllingArea, String costCenter) {
        var where = "KOKRS = '" + controllingArea + "'";
        if (costCenter != null && !costCenter.isBlank()) {
            where += " AND KOSTL = '" + costCenter + "'";
        }
        return readTable("CSKS", List.of("KOSTL", "DATBI", "DATAB", "BUKRS", "KOSAR"), where, 50);
    }

    @Override
    public List<Map<String, Object>> getProfitCenter(String controllingArea, String profitCenter) {
        var where = "KOKRS = '" + controllingArea + "'";
        if (profitCenter != null && !profitCenter.isBlank()) {
            where += " AND PRCTR = '" + profitCenter + "'";
        }
        return readTable("CEPC", List.of("PRCTR", "DATBI", "DATAB", "BUKRS"), where, 50);
    }

    @Override
    public List<Map<String, Object>> getEmployee(String employeeNumber) {
        var where = "ENDDA = '99991231'";
        if (employeeNumber != null && !employeeNumber.isBlank()) {
            where += " AND PERNR = '" + leftPad(employeeNumber, 8) + "'";
        }
        return readTable("PA0001", List.of("PERNR", "BUKRS", "WERKS", "ORGEH", "PLANS", "STELL"), where, 100);
    }

    @Override
    public List<Map<String, Object>> getOrgUnits(String orgUnit) {
        var where = "ENDDA = '99991231'";
        if (orgUnit != null && !orgUnit.isBlank()) {
            where += " AND OBJID = '" + leftPad(orgUnit, 8) + "'";
        }
        return readTable("HRP1000", List.of("OBJID", "SHORT", "STEXT", "BEGDA", "ENDDA"), where, 100);
    }

    private void registerProvider() {
        if (Environment.isDestinationDataProviderRegistered()) {
            return;
        }
        Environment.registerDestinationDataProvider(new DestinationDataProvider() {
            @Override
            public Properties getDestinationProperties(String destinationName) {
                return destinations.get(destinationName == null ? "" : destinationName.toUpperCase(Locale.ROOT));
            }

            @Override
            public boolean supportsEvents() {
                return false;
            }

            @Override
            public void setDestinationDataEventListener(DestinationDataEventListener eventListener) {
                // no-op
            }
        });
    }

    private void loadNativeLibraryIfPresent(Path libraryDir) {
        if (libraryDir == null || !Files.isDirectory(libraryDir) || !LIBRARY_LOADED.compareAndSet(false, true)) {
            return;
        }
        var libraryName = System.mapLibraryName("sapjco3");
        var candidates = List.of(
                libraryDir.resolve(libraryName),
                libraryDir.resolve("libsapjco3.dylib"),
                libraryDir.resolve("libsapjco3.so"),
                libraryDir.resolve("sapjco3.dll")
        );
        for (var candidate : candidates) {
            if (Files.exists(candidate)) {
                System.load(candidate.toAbsolutePath().normalize().toString());
                return;
            }
        }
    }

    private JCoDestination destination() {
        try {
            return JCoDestinationManager.getDestination(currentSystemId.get());
        } catch (JCoException ex) {
            throw new IllegalStateException("Unable to open RFC destination " + currentSystemId.get() + ": " + ex.getMessage(), ex);
        }
    }

    private JCoFunction function(String functionName) throws JCoException {
        var repository = destination().getRepository();
        var function = repository.getFunction(functionName);
        if (function == null) {
            throw new IllegalArgumentException("RFC function not found: " + functionName);
        }
        return function;
    }

    private void applyParams(JCoFunction function, Map<String, Object> params) {
        if (params == null || params.isEmpty()) {
            return;
        }
        var importList = function.getImportParameterList();
        var changingList = function.getChangingParameterList();
        var tableList = function.getTableParameterList();
        for (var entry : params.entrySet()) {
            var key = entry.getKey();
            var value = entry.getValue();
            if (importList != null && importList.isActive(key)) {
                importList.setValue(key, value == null ? "" : value.toString());
                continue;
            }
            if (changingList != null && changingList.isActive(key)) {
                changingList.setValue(key, value == null ? "" : value.toString());
                continue;
            }
            if (tableList != null && tableList.isActive(key) && value instanceof List<?> list) {
                var table = tableList.getTable(key);
                table.clear();
                for (var row : list) {
                    if (row instanceof Map<?, ?> map) {
                        table.appendRow();
                        for (var cell : map.entrySet()) {
                            table.setValue(cell.getKey().toString(), cell.getValue() == null ? "" : cell.getValue().toString());
                        }
                    }
                }
            }
        }
    }

    private Map<String, Object> serializeFunction(JCoFunction function) {
        var result = new LinkedHashMap<String, Object>();
        result.put("function_name", function.getName());
        result.put("import", serializeRecord(function.getImportParameterList()));
        result.put("export", serializeRecord(function.getExportParameterList()));
        result.put("changing", serializeRecord(function.getChangingParameterList()));
        result.put("tables", serializeRecord(function.getTableParameterList()));
        return result;
    }

    private Map<String, Object> serializeRecord(JCoRecord record) {
        if (record == null) {
            return Map.of();
        }
        var result = new LinkedHashMap<String, Object>();
        for (var field : record) {
            result.put(field.getName(), serializeValue(field.getValue()));
        }
        return result;
    }

    private Object serializeValue(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof JCoRecord record) {
            return serializeRecord(record);
        }
        if (value instanceof JCoTable table) {
            return serializeTable(table);
        }
        if (value instanceof Map<?, ?> map) {
            var result = new LinkedHashMap<String, Object>();
            map.forEach((k, v) -> result.put(String.valueOf(k), serializeValue(v)));
            return result;
        }
        if (value instanceof List<?> list) {
            return list.stream().map(this::serializeValue).toList();
        }
        return value;
    }

    private List<Map<String, Object>> serializeTable(JCoTable table) {
        var rows = new ArrayList<Map<String, Object>>();
        if (table == null || table.isEmpty()) {
            return rows;
        }
        table.firstRow();
        for (;;) {
            rows.add(serializeRecord(table));
            if (!table.nextRow()) {
                break;
            }
        }
        return rows;
    }

    private List<Map<String, Object>> parseTable(JCoTable dataRows, JCoTable fieldInfo) {
        var fieldNames = new ArrayList<String>();
        if (fieldInfo != null && !fieldInfo.isEmpty()) {
            fieldInfo.firstRow();
            for (;;) {
                var fieldName = fieldInfo.getString("FIELDNAME");
                if (fieldName != null && !fieldName.isBlank()) {
                    fieldNames.add(fieldName);
                }
                if (!fieldInfo.nextRow()) {
                    break;
                }
            }
        }
        var rawRows = new ArrayList<String>();
        if (dataRows != null && !dataRows.isEmpty()) {
            dataRows.firstRow();
            for (;;) {
                rawRows.add(dataRows.getString("WA"));
                if (!dataRows.nextRow()) {
                    break;
                }
            }
        }
        return TABLE_PARSER.parseRows(fieldNames, rawRows, "|");
    }

    private List<String> splitWhereClause(String whereClause) {
        var parts = new ArrayList<String>();
        var remaining = whereClause;
        while (remaining.length() > 72) {
            parts.add(remaining.substring(0, 72));
            remaining = remaining.substring(72);
        }
        if (!remaining.isBlank()) {
            parts.add(remaining);
        }
        return parts;
    }

    private String normalizeSystemId(String value) {
        return value == null ? "" : value.trim().toUpperCase(Locale.ROOT);
    }

    private String leftPad(String value, int size) {
        var normalized = value == null ? "" : value.trim();
        while (normalized.length() < size) {
            normalized = "0" + normalized;
        }
        return normalized;
    }

    private String toJson(Object value) {
        try {
            return new com.fasterxml.jackson.databind.ObjectMapper().writeValueAsString(value);
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to serialize RFC JSON", ex);
        }
    }
}
