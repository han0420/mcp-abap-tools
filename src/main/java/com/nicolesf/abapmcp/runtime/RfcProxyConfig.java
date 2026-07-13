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

package com.nicolesf.abapmcp.runtime;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Properties;

public record RfcProxyConfig(
        Map<String, RfcSystemConfig> systems,
        String defaultSystemId,
        Path jcoLibraryDir
) {

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    public static RfcProxyConfig fromEnvironment(Map<String, String> environment) {
        Objects.requireNonNull(environment, "environment");
        var systems = parseSystems(environment);
        var defaultSystemId = defaultString(environment.get("SAP_DEFAULT_SYSTEM"), defaultString(environment.get("SAP_SYSTEM_ID"), "HRD")).toUpperCase(Locale.ROOT);
        if (!systems.containsKey(defaultSystemId) && !systems.isEmpty()) {
            defaultSystemId = systems.keySet().iterator().next();
        }
        var jcoLibraryDir = Path.of(defaultString(environment.get("SAP_JCO_LIBRARY_DIR"), "lib")).toAbsolutePath().normalize();
        return new RfcProxyConfig(systems, defaultSystemId, jcoLibraryDir);
    }

    public boolean isConfigured() {
        return !systems.isEmpty() && systems.containsKey(defaultSystemId);
    }

    public String initializationGuide() {
        return """
                SAP RFC connection is not configured yet.

                Add these environment variables to your .mcp.json under the sap-abap-mcp server:

                  "SAP_MCP_MODE": "rfc",
                  "SAP_SYSTEM_ID": "HRD",
                  "SAP_HOST": "10.249.22.11",
                  "SAP_SYSNR": "00",
                  "SAP_CLIENT": "200",
                  "SAP_USER": "YOUR_USER",
                  "SAP_PASSWORD": "YOUR_PASSWORD",
                  "SAP_LANG": "ZH",
                  "SAP_JCO_LIBRARY_DIR": "/absolute/path/to/mcp-abap-tools/lib"

                Optional multi-system override:
                  "SAP_SYSTEMS_JSON": "{\\"HRD\\":{\\"ashost\\":\\"10.249.22.11\\",\\"sysnr\\":\\"00\\",\\"client\\":\\"200\\",\\"user\\":\\"...\\",\\"passwd\\":\\"...\\",\\"lang\\":\\"ZH\\"}}"
                """.stripIndent();
    }

    public RfcSystemConfig currentSystem() {
        return systems.get(defaultSystemId);
    }

    public Properties destinationProperties(String systemId) {
        var config = systems.get(systemId.toUpperCase(Locale.ROOT));
        if (config == null) {
            throw new IllegalArgumentException("Unknown RFC system: " + systemId);
        }
        return config.toProperties(systemId.toUpperCase(Locale.ROOT));
    }

    private static Map<String, RfcSystemConfig> parseSystems(Map<String, String> environment) {
        var json = environment.get("SAP_SYSTEMS_JSON");
        if (json != null && !json.isBlank()) {
            try {
                var raw = OBJECT_MAPPER.readValue(json, new TypeReference<Map<String, Map<String, String>>>() {});
                var systems = new LinkedHashMap<String, RfcSystemConfig>();
                for (var entry : raw.entrySet()) {
                    systems.put(entry.getKey().toUpperCase(Locale.ROOT), RfcSystemConfig.fromMap(entry.getValue()));
                }
                return systems;
            } catch (Exception ex) {
                throw new IllegalArgumentException("Invalid SAP_SYSTEMS_JSON: " + ex.getMessage(), ex);
            }
        }

        var hasSingleOverride = hasAny(environment,
                "SAP_HOST",
                "SAP_SYSNR",
                "SAP_CLIENT",
                "SAP_USER",
                "SAP_PASSWORD",
                "SAP_LANG",
                "SAP_SAPROUTER");
        if (!hasSingleOverride) {
            return Map.of();
        }
        var systemId = defaultString(environment.get("SAP_SYSTEM_ID"), "HRD").toUpperCase(Locale.ROOT);
        var single = RfcSystemConfig.fromEnvironment(environment);
        return Map.of(systemId, single);
    }

    private static boolean hasAny(Map<String, String> environment, String... names) {
        for (var name : names) {
            var value = environment.get(name);
            if (value != null && !value.isBlank()) {
                return true;
            }
        }
        return false;
    }

    private static String defaultString(String value, String defaultValue) {
        return value == null || value.isBlank() ? defaultValue : value.trim();
    }

    public record RfcSystemConfig(
            String ashost,
            String sysnr,
            String client,
            String user,
            String password,
            String lang,
            String saprouter
    ) {
        public static RfcSystemConfig fromEnvironment(Map<String, String> environment) {
            return new RfcSystemConfig(
                    defaultString(environment.get("SAP_HOST"), ""),
                    defaultString(environment.get("SAP_SYSNR"), "00"),
                    defaultString(environment.get("SAP_CLIENT"), "200"),
                    defaultString(environment.get("SAP_USER"), ""),
                    defaultString(environment.get("SAP_PASSWORD"), ""),
                    defaultString(environment.get("SAP_LANG"), "ZH"),
                    defaultString(environment.get("SAP_SAPROUTER"), "")
            );
        }

        public static RfcSystemConfig fromMap(Map<String, String> values) {
            return new RfcSystemConfig(
                    defaultString(values.get("ashost"), ""),
                    defaultString(values.get("sysnr"), "00"),
                    defaultString(values.get("client"), "200"),
                    defaultString(values.get("user"), ""),
                    defaultString(values.get("passwd"), ""),
                    defaultString(values.get("lang"), "ZH"),
                    defaultString(values.get("saprouter"), "")
            );
        }

        public Properties toProperties(String systemId) {
            var props = new Properties();
            props.setProperty(com.sap.conn.jco.ext.DestinationDataProvider.JCO_DEST, systemId);
            props.setProperty(com.sap.conn.jco.ext.DestinationDataProvider.JCO_ASHOST, ashost);
            props.setProperty(com.sap.conn.jco.ext.DestinationDataProvider.JCO_SYSNR, sysnr);
            props.setProperty(com.sap.conn.jco.ext.DestinationDataProvider.JCO_CLIENT, client);
            props.setProperty(com.sap.conn.jco.ext.DestinationDataProvider.JCO_USER, user);
            props.setProperty(com.sap.conn.jco.ext.DestinationDataProvider.JCO_PASSWD, password);
            props.setProperty(com.sap.conn.jco.ext.DestinationDataProvider.JCO_LANG, lang);
            if (saprouter != null && !saprouter.isBlank()) {
                props.setProperty(com.sap.conn.jco.ext.DestinationDataProvider.JCO_SAPROUTER, saprouter);
            }
            props.setProperty(com.sap.conn.jco.ext.DestinationDataProvider.JCO_LCHECK, "0");
            return props;
        }
    }
}
