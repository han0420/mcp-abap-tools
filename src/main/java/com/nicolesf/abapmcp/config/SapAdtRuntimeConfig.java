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

package com.nicolesf.abapmcp.config;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

public record SapAdtRuntimeConfig(
        java.util.List<URI> candidateBaseUrls,
        AuthMode authMode,
        String username,
        String password,
        String bearerToken,
        String client,
        boolean verifySsl,
        String searchPathTemplate,
        String packageContentsPathTemplate,
        String whereUsedPathTemplate,
        String classSourcePathTemplate,
        String interfaceSourcePathTemplate,
        String programSourcePathTemplate,
        String classMetadataPathTemplate,
        String interfaceMetadataPathTemplate,
        String programMetadataPathTemplate,
        String functionGroupMetadataPathTemplate,
        String functionIncludeSourcePathTemplate,
        String tableSourcePathTemplate,
        String structureSourcePathTemplate,
        String tableTypeMetadataPathTemplate,
        String dataElementMetadataPathTemplate,
        String domainMetadataPathTemplate,
        String activationPathTemplate,
        String csrfPath,
        String exportDir,
        String stateDir
) {

    public enum AuthMode {
        NONE,
        BASIC,
        BEARER
    }

    public static SapAdtRuntimeConfig fromEnvironment(Map<String, String> environment) {
        Objects.requireNonNull(environment, "environment");
        var candidateBaseUrls = parseCandidateBaseUrls(environment);
        return new SapAdtRuntimeConfig(
                candidateBaseUrls,
                parseAuthMode(environment.get("SAP_AUTH_MODE")),
                trimToNull(environment.get("SAP_USER")),
                trimToNull(environment.get("SAP_PASSWORD")),
                trimToNull(environment.get("SAP_BEARER_TOKEN")),
                trimToNull(environment.get("SAP_CLIENT")),
                parseBoolean(environment.get("SAP_VERIFY_SSL"), true),
                defaultString(environment.get("SAP_SEARCH_PATH"), "/sap/bc/adt/repository/informationsystem/search?name={query}&maxResults={limit}"),
                defaultString(environment.get("SAP_PACKAGE_CONTENTS_PATH"), "/sap/bc/adt/packages/{packageName}/contents"),
                defaultString(environment.get("SAP_WHERE_USED_PATH"), "/sap/bc/adt/repository/informationsearch/usageReferences?uri={uri}"),
                defaultString(environment.get("SAP_CLASS_SOURCE_PATH"), "/sap/bc/adt/oo/classes/{objectName}/source/main"),
                defaultString(environment.get("SAP_INTERFACE_SOURCE_PATH"), "/sap/bc/adt/oo/interfaces/{objectName}/source/main"),
                defaultString(environment.get("SAP_PROGRAM_SOURCE_PATH"), "/sap/bc/adt/programs/programs/{objectName}/source/main"),
                defaultString(environment.get("SAP_CLASS_METADATA_PATH"), "/sap/bc/adt/oo/classes/{objectName}"),
                defaultString(environment.get("SAP_INTERFACE_METADATA_PATH"), "/sap/bc/adt/oo/interfaces/{objectName}"),
                defaultString(environment.get("SAP_PROGRAM_METADATA_PATH"), "/sap/bc/adt/programs/programs/{objectName}"),
                defaultString(environment.get("SAP_FUNCTION_GROUP_METADATA_PATH"), "/sap/bc/adt/functions/groups/{objectName}"),
                defaultString(environment.get("SAP_FUNCTION_INCLUDE_SOURCE_PATH"), "/sap/bc/adt/functions/groups/{functionGroup}/includes/{objectName}/source/main"),
                defaultString(environment.get("SAP_TABLE_SOURCE_PATH"), "/sap/bc/adt/ddic/tables/{objectName}/source/main"),
                defaultString(environment.get("SAP_STRUCTURE_SOURCE_PATH"), "/sap/bc/adt/ddic/structures/{objectName}/source/main"),
                defaultString(environment.get("SAP_TABLETYPE_METADATA_PATH"), "/sap/bc/adt/ddic/tabletypes/{objectName}"),
                defaultString(environment.get("SAP_DATAELEMENT_METADATA_PATH"), "/sap/bc/adt/ddic/dataelements/{objectName}"),
                defaultString(environment.get("SAP_DOMAIN_METADATA_PATH"), "/sap/bc/adt/ddic/domains/{objectName}"),
                defaultString(environment.get("SAP_ACTIVATION_PATH"), "/sap/bc/adt/activation"),
                defaultString(environment.get("SAP_CSRF_PATH"), "/sap/bc/adt/discovery"),
                defaultString(environment.get("SAP_EXPORT_DIR"), "sap/sap-code-repository/gm"),
                defaultString(environment.get("SAP_STATE_DIR"), ".sap-mcp-state")
        );
    }

    public boolean isConfigured() {
        if (candidateBaseUrls == null || candidateBaseUrls.isEmpty() || authMode == null) {
            return false;
        }
        return switch (authMode) {
            case NONE -> true;
            case BASIC -> hasText(username) && hasText(password);
            case BEARER -> hasText(bearerToken);
        };
    }

    public String initializationGuide() {
        return """
                SAP ADT connection is not configured yet.

                Add these environment variables to your .mcp.json under the sap-abap-mcp server:

                  "SAP_BASE_URL": "https://your-sap-host:443"
                  or
                  "SAP_BASE_URLS": "http://host:8000,https://host:44300,https://host:443"
                  or, if you prefer host + port:
                  "SAP_HOST": "your-sap-host",
                  "SAP_PORT": "44300"

                And also:

                  "SAP_AUTH_MODE": "basic",
                  "SAP_USER": "YOUR_USER",
                  "SAP_PASSWORD": "YOUR_PASSWORD",
                  "SAP_CLIENT": "200",
                  "SAP_VERIFY_SSL": "false",
                  "SAP_EXPORT_DIR": "sap/sap-code-repository/gm",
                  "SAP_STATE_DIR": ".sap-mcp-state"

                Optional overrides:
                  - SAP_BEARER_TOKEN for bearer auth
                  - SAP_VERIFY_SSL
                  - SAP_EXPORT_DIR
                  - SAP_STATE_DIR
                  - SAP_SYSTEM_ID
                  - SAP_SEARCH_PATH
                  - SAP_PACKAGE_CONTENTS_PATH
                  - SAP_WHERE_USED_PATH
                  - SAP_CLASS_SOURCE_PATH
                  - SAP_INTERFACE_SOURCE_PATH
                  - SAP_PROGRAM_SOURCE_PATH
                  - SAP_CLASS_METADATA_PATH
                  - SAP_INTERFACE_METADATA_PATH
                  - SAP_PROGRAM_METADATA_PATH
                  - SAP_FUNCTION_GROUP_METADATA_PATH
                  - SAP_FUNCTION_INCLUDE_SOURCE_PATH
                  - SAP_TABLE_SOURCE_PATH
                  - SAP_STRUCTURE_SOURCE_PATH
                  - SAP_TABLETYPE_METADATA_PATH
                  - SAP_DATAELEMENT_METADATA_PATH
                  - SAP_DOMAIN_METADATA_PATH
                  - SAP_ACTIVATION_PATH
                  - SAP_CSRF_PATH
                """.stripIndent();
    }

    public java.util.List<URI> baseUrls() {
        return candidateBaseUrls;
    }

    public URI resolveUri(URI baseUri, String pathOrTemplate) {
        var relative = URI.create(pathOrTemplate.startsWith("/") ? pathOrTemplate : "/" + pathOrTemplate);
        return baseUri.resolve(relative);
    }

    public String resolveTemplate(String template, Map<String, String> values) {
        var result = template;
        for (var entry : values.entrySet()) {
            result = result.replace("{" + entry.getKey() + "}", entry.getValue());
        }
        return result;
    }

    public String objectTypeFor(String objectName) {
        var normalized = objectName == null ? "" : objectName.trim().toUpperCase(Locale.ROOT);
        if (normalized.startsWith("ZIF_") || normalized.startsWith("YIF_")) {
            return "interface";
        }
        if (normalized.startsWith("ZCL_") || normalized.startsWith("YCL_")) {
            return "class";
        }
        if (normalized.startsWith("ZPROG_") || normalized.startsWith("YPROG_") || normalized.startsWith("SAPM") || normalized.startsWith("ZP") || normalized.startsWith("YP")) {
            return "program";
        }
        return "class";
    }

    public String sourcePathFor(String objectName) {
        return sourcePathFor(objectTypeFor(objectName), objectName);
    }

    public String sourcePathFor(String objectType, String objectName) {
        return switch (normalizeObjectType(objectType)) {
            case "interface" -> interfaceSourcePathTemplate;
            case "program" -> programSourcePathTemplate;
            case "table" -> tableSourcePathTemplate;
            case "structure" -> structureSourcePathTemplate;
            default -> classSourcePathTemplate;
        };
    }

    public String metadataPathFor(String objectName) {
        return metadataPathFor(objectTypeFor(objectName), objectName);
    }

    public String metadataPathFor(String objectType, String objectName) {
        return switch (normalizeObjectType(objectType)) {
            case "interface" -> interfaceMetadataPathTemplate;
            case "program" -> programMetadataPathTemplate;
            case "function_group" -> functionGroupMetadataPathTemplate;
            case "table_type" -> tableTypeMetadataPathTemplate;
            case "data_element" -> dataElementMetadataPathTemplate;
            case "domain" -> domainMetadataPathTemplate;
            default -> classMetadataPathTemplate;
        };
    }

    public URI searchUri(URI baseUri, String query, int limit) {
        var path = resolveTemplate(searchPathTemplate, Map.of(
                "query", urlEncode(query == null ? "" : query),
                "limit", Integer.toString(limit)
        ));
        return withClient(resolveUri(baseUri, path));
    }

    public URI packageContentsUri(URI baseUri, String packageName) {
        var path = resolveTemplate(packageContentsPathTemplate, Map.of(
                "packageName", urlEncode(packageName == null ? "" : packageName)
        ));
        return withClient(resolveUri(baseUri, path));
    }

    public URI whereUsedUri(URI baseUri, String objectType, String objectName) {
        var uri = metadataUri(baseUri, objectType, objectName);
        var path = resolveTemplate(whereUsedPathTemplate, Map.of(
                "uri", urlEncode(uri.toString())
        ));
        return withClient(resolveUri(baseUri, path));
    }

    public URI sourceUri(URI baseUri, String objectName) {
        return sourceUri(baseUri, objectTypeFor(objectName), objectName);
    }

    public URI sourceUri(URI baseUri, String objectType, String objectName) {
        return sourceUri(baseUri, objectType, objectName, null);
    }

    public URI sourceUri(URI baseUri, String objectType, String objectName, String functionGroup) {
        var normalizedType = normalizeObjectType(objectType);
        if ("function_include".equals(normalizedType)) {
            var path = resolveTemplate(functionIncludeSourcePathTemplate, Map.of(
                    "objectName", urlEncode(objectName),
                    "functionGroup", urlEncode(functionGroup == null ? "" : functionGroup)
            ));
            return withClient(resolveUri(baseUri, path));
        }
        return withClient(resolveUri(baseUri, resolveTemplate(sourcePathFor(objectType, objectName), Map.of("objectName", urlEncode(objectName)))));
    }

    public URI metadataUri(URI baseUri, String objectName) {
        return metadataUri(baseUri, objectTypeFor(objectName), objectName);
    }

    public URI metadataUri(URI baseUri, String objectType, String objectName) {
        return metadataUri(baseUri, objectType, objectName, null);
    }

    public URI metadataUri(URI baseUri, String objectType, String objectName, String functionGroup) {
        var normalizedType = normalizeObjectType(objectType);
        if ("function_group".equals(normalizedType)) {
            var path = resolveTemplate(functionGroupMetadataPathTemplate, Map.of("objectName", urlEncode(objectName)));
            return withClient(resolveUri(baseUri, path));
        }
        return withClient(resolveUri(baseUri, resolveTemplate(metadataPathFor(objectType, objectName), Map.of("objectName", urlEncode(objectName)))));
    }

    public URI activationUri(URI baseUri) {
        return withClient(resolveUri(baseUri, activationPathTemplate));
    }

    public URI csrfUri(URI baseUri) {
        return withClient(resolveUri(baseUri, csrfPath));
    }

    public String authHeaderValue() {
        return switch (authMode) {
            case BASIC -> "Basic " + java.util.Base64.getEncoder().encodeToString((username + ":" + password).getBytes(java.nio.charset.StandardCharsets.UTF_8));
            case BEARER -> "Bearer " + bearerToken;
            case NONE -> null;
        };
    }

    private static AuthMode parseAuthMode(String value) {
        var trimmed = trimToNull(value);
        if (trimmed == null) {
            return null;
        }
        return AuthMode.valueOf(trimmed.toUpperCase(Locale.ROOT));
    }

    private static String defaultString(String value, String defaultValue) {
        return trimToNull(value) == null ? defaultValue : value.trim();
    }

    private static boolean parseBoolean(String value, boolean defaultValue) {
        var trimmed = trimToNull(value);
        if (trimmed == null) {
            return defaultValue;
        }
        return Boolean.parseBoolean(trimmed);
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        var trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static boolean hasText(String value) {
        return trimToNull(value) != null;
    }

    private static String normalizeObjectType(String objectType) {
        return objectType == null ? "" : objectType.trim().toLowerCase(Locale.ROOT);
    }

    private static String urlEncode(String value) {
        return java.net.URLEncoder.encode(value == null ? "" : value, java.nio.charset.StandardCharsets.UTF_8);
    }

    private URI withClient(URI uri) {
        var trimmedClient = trimToNull(client);
        if (trimmedClient == null || uri == null) {
            return uri;
        }
        var existingQuery = uri.getQuery();
        var mergedQuery = existingQuery == null || existingQuery.isBlank()
                ? "sap-client=" + urlEncode(trimmedClient)
                : existingQuery + "&sap-client=" + urlEncode(trimmedClient);
        try {
            return new URI(
                    uri.getScheme(),
                    uri.getAuthority(),
                    uri.getPath(),
                    mergedQuery,
                    uri.getFragment()
            );
        } catch (URISyntaxException ex) {
            throw new IllegalStateException("Unable to append sap-client query parameter", ex);
        }
    }

    private static java.util.List<URI> parseCandidateBaseUrls(Map<String, String> environment) {
        var candidateValues = trimToNull(environment.get("SAP_BASE_URLS"));
        if (candidateValues != null) {
            return java.util.Arrays.stream(candidateValues.split(","))
                    .map(String::trim)
                    .filter(value -> !value.isEmpty())
                    .map(URI::create)
                    .toList();
        }
        var single = trimToNull(environment.get("SAP_BASE_URL"));
        if (single == null) {
            var host = trimToNull(environment.get("SAP_HOST"));
            if (host == null) {
                return java.util.List.of();
            }
            var port = trimToNull(environment.get("SAP_PORT"));
            var scheme = defaultString(environment.get("SAP_SCHEME"), "https");
            var hostWithPort = port == null ? host : host + ":" + port;
            return java.util.List.of(URI.create(scheme + "://" + hostWithPort));
        }
        return java.util.List.of(URI.create(single));
    }

    public String stateDir() {
        return stateDir;
    }
}
