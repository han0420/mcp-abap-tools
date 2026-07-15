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

package com.nicolesf.abapmcp.adt;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nicolesf.abapmcp.config.SapAdtRuntimeConfig;
import com.nicolesf.abapmcp.service.ChangePreviewService;

import javax.xml.parsers.DocumentBuilderFactory;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

import org.w3c.dom.Element;

public class RemoteSapAdtGateway implements SapAdtGateway {

    private static final String DISCOVERY_ACCEPT = "application/atomsvc+xml";

    private final SapAdtRuntimeConfig config;
    private final SapAdtTransport transport;
    private final ObjectMapper objectMapper = new ObjectMapper();
    private final ChangePreviewService changePreviewService = new ChangePreviewService();
    private java.net.URI activeBaseUri;

    public RemoteSapAdtGateway(SapAdtRuntimeConfig config) {
        this(config, new JdkSapAdtTransport(config));
    }

    RemoteSapAdtGateway(SapAdtRuntimeConfig config, SapAdtTransport transport) {
        this.config = Objects.requireNonNull(config, "config");
        this.transport = Objects.requireNonNull(transport, "transport");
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
    public String ping() {
        ensureConfigured();
        var response = send(discoveryRequest(activeBaseUri()));
        return "pong (" + response.statusCode() + ")";
    }

    @Override
    public String connectionSummary() {
        ensureConfigured();
        return """
                Connected to SAP ADT:
                  baseUrl: %s
                  authMode: %s
                """.formatted(activeBaseUri(), config.authMode());
    }

    @Override
    public String getSystemInfo() {
        ensureConfigured();
        var response = send(discoveryRequest(activeBaseUri()));
        return """
                {
                  "baseUrl": "%s",
                  "status": %d,
                  "body": %s
                }
                """.formatted(activeBaseUri(), response.statusCode(), quoteAsJson(response.body()));
    }

    @Override
    public List<SapObjectSummary> searchObjects(String query, int limit) {
        ensureConfigured();
        var response = send(request("GET", config.searchUri(activeBaseUri(), query, limit), null, null));
        return parseSearchResults(response.body(), limit);
    }

    @Override
    public List<PackageObjectSummary> listPackageObjects(String packageName) {
        ensureConfigured();
        try {
            var response = send(request("GET", config.packageContentsUri(activeBaseUri(), packageName), null, null));
            return parsePackageObjects(response.body());
        } catch (IllegalStateException ex) {
            var fallback = send(request("GET",
                    activeBaseUri().resolve("/sap/bc/adt/packages/" + packageName + "/objectstructure"),
                    null,
                    null));
            return parsePackageObjects(fallback.body());
        }
    }

    @Override
    public String getSource(String objectName) {
        return getSource(config.objectTypeFor(objectName), objectName);
    }

    @Override
    public String getSource(String objectType, String objectName) {
        return getSource(objectType, objectName, null);
    }

    @Override
    public String getSource(String objectType, String objectName, String functionGroup) {
        ensureConfigured();
        var response = send(request("GET", config.sourceUri(activeBaseUri(), objectType, objectName, functionGroup), null, null));
        return extractPayload(response.body()).orElse(response.body()).trim();
    }

    @Override
    public SapObjectSummary getMetadata(String objectName) {
        return getMetadata(config.objectTypeFor(objectName), objectName);
    }

    @Override
    public SapObjectSummary getMetadata(String objectType, String objectName) {
        return getMetadata(objectType, objectName, null);
    }

    @Override
    public SapObjectSummary getMetadata(String objectType, String objectName, String functionGroup) {
        ensureConfigured();
        var response = send(request("GET", config.metadataUri(activeBaseUri(), objectType, objectName, functionGroup), null, null));
        return parseMetadata(response.body(), objectName);
    }

    @Override
    public List<SapObjectSummary> whereUsed(String objectType, String objectName) {
        ensureConfigured();
        var uri = config.whereUsedUri(activeBaseUri(), objectType, objectName);
        var response = send(request("GET", uri, null, null));
        return parseSearchResults(response.body(), 50);
    }

    @Override
    public UpdatePreview previewUpdate(String objectName, String newSource) {
        var currentSource = getSource(objectName);
        var preview = changePreviewService.preview(currentSource, newSource);
        return new UpdatePreview(objectName, preview.diff());
    }

    @Override
    public UpdateResult updateAndActivate(String objectName, String newSource) {
        ensureConfigured();
        var currentSource = getSource(objectName);
        var preview = changePreviewService.preview(currentSource, newSource);
        sendWithCsrf("PUT", config.sourceUri(activeBaseUri(), objectName), "text/plain; charset=utf-8", newSource);

        var activationPayload = """
                {
                  "objectName": "%s"
                }
                """.formatted(objectName);
        var activationResponse = sendWithCsrf("POST", config.activationUri(activeBaseUri()), "application/json; charset=utf-8", activationPayload);

        return new UpdateResult(activationResponse.statusCode() >= 200 && activationResponse.statusCode() < 300, newSource, preview.diff());
    }

    private SapAdtResponse send(SapAdtRequest request) {
        var response = transport.send(request);
        if (response.statusCode() >= 400) {
            throw new IllegalStateException("SAP ADT request failed: " + request.method() + " " + request.uri() + " -> " + response.statusCode() + " " + response.body());
        }
        return response;
    }

    private SapAdtResponse sendWithCsrf(String method, java.net.URI uri, String contentType, String body) {
        var csrf = fetchCsrfSession();
        var headers = new LinkedHashMap<String, List<String>>();
        headers.put("Accept", List.of("application/json, application/xml, text/plain, */*"));
        if (contentType != null) {
            headers.put("Content-Type", List.of(contentType));
        }
        var authHeader = config.authHeaderValue();
        if (authHeader != null) {
            headers.put("Authorization", List.of(authHeader));
        }
        if (csrf.token() != null) {
            headers.put("x-csrf-token", List.of(csrf.token()));
        }
        if (csrf.cookieHeader() != null) {
            headers.put("Cookie", List.of(csrf.cookieHeader()));
        }
        return send(new SapAdtRequest(method, uri, headers, body));
    }

    private CsrfSession fetchCsrfSession() {
        var headers = new LinkedHashMap<String, List<String>>();
        headers.put("Accept", List.of(DISCOVERY_ACCEPT));
        headers.put("x-csrf-token", List.of("Fetch"));
        var authHeader = config.authHeaderValue();
        if (authHeader != null) {
            headers.put("Authorization", List.of(authHeader));
        }
        var response = transport.send(new SapAdtRequest("GET", config.csrfUri(activeBaseUri), headers, null));
        var token = response.firstHeader("x-csrf-token");
        var cookieHeader = response.allHeaders("set-cookie").stream()
                .map(this::cookiePair)
                .filter(value -> value != null && !value.isBlank())
                .reduce((left, right) -> left + "; " + right)
                .orElse(null);
        return new CsrfSession(token, cookieHeader);
    }

    private String cookiePair(String headerValue) {
        if (headerValue == null || headerValue.isBlank()) {
            return null;
        }
        var pair = headerValue.split(";", 2)[0].trim();
        return pair.isBlank() ? null : pair;
    }

    private List<SapObjectSummary> parseSearchResults(String body, int limit) {
        var results = new LinkedHashMap<String, SapObjectSummary>();
        parseJsonResults(body).forEach(summary -> results.putIfAbsent(summary.name(), summary));
        if (results.isEmpty()) {
            parseXmlResults(body).forEach(summary -> results.putIfAbsent(summary.name(), summary));
        }
        return new ArrayList<>(results.values()).stream().limit(limit).toList();
    }

    private List<PackageObjectSummary> parsePackageObjects(String body) {
        var results = new ArrayList<PackageObjectSummary>();
        try {
            var factory = DocumentBuilderFactory.newInstance();
            factory.setNamespaceAware(false);
            var builder = factory.newDocumentBuilder();
            var document = builder.parse(new java.io.ByteArrayInputStream(body.getBytes(StandardCharsets.UTF_8)));
            collectPackageCandidates(document.getDocumentElement(), results);
        } catch (Exception ignored) {
        }
        return results;
    }

    private void collectPackageCandidates(Element element, List<PackageObjectSummary> results) {
        if (element == null) {
            return;
        }
        if ("entry".equalsIgnoreCase(element.getTagName()) || element.getTagName().endsWith(":entry")) {
            var title = textOf(element, "title");
            if (title != null) {
                var category = childAttribute(element, "category", "term");
                var link = childAttribute(element, "link", "href");
                var summary = textOf(element, "summary");
                results.add(new PackageObjectSummary(title, category == null ? "" : category, link == null ? "" : link, summary == null ? "" : summary));
            }
        }
        var children = element.getChildNodes();
        for (int i = 0; i < children.getLength(); i++) {
            var child = children.item(i);
            if (child instanceof Element childElement) {
                collectPackageCandidates(childElement, results);
            }
        }
    }

    private List<SapObjectSummary> parseJsonResults(String body) {
        try {
            var root = objectMapper.readTree(body);
            var results = new ArrayList<SapObjectSummary>();
            collectJsonCandidates(root, results);
            return results;
        } catch (Exception ex) {
            return List.of();
        }
    }

    private void collectJsonCandidates(JsonNode node, List<SapObjectSummary> results) {
        if (node == null) {
            return;
        }
        if (node.isArray()) {
            node.forEach(child -> collectJsonCandidates(child, results));
            return;
        }
        if (node.isObject()) {
            var name = firstText(node, "name", "objectName", "title");
            if (name != null) {
                var type = firstText(node, "type", "objectType", "kind", "category");
                var pkg = firstText(node, "package", "packageName", "devclass");
                var description = firstText(node, "description", "summary", "text", "title");
                results.add(new SapObjectSummary(
                        type == null ? "Unknown" : type,
                        name,
                        pkg == null ? "" : pkg,
                        description == null ? "" : description
                ));
            }
            node.fields().forEachRemaining(entry -> collectJsonCandidates(entry.getValue(), results));
        }
    }

    private List<SapObjectSummary> parseXmlResults(String body) {
        try {
            var factory = DocumentBuilderFactory.newInstance();
            factory.setNamespaceAware(false);
            var builder = factory.newDocumentBuilder();
            var document = builder.parse(new java.io.ByteArrayInputStream(body.getBytes(StandardCharsets.UTF_8)));
            var results = new ArrayList<SapObjectSummary>();
            collectXmlCandidates(document.getDocumentElement(), results);
            return results;
        } catch (Exception ex) {
            return List.of();
        }
    }

    private void collectXmlCandidates(Element element, List<SapObjectSummary> results) {
        if (element == null) {
            return;
        }
        var name = textOf(element, "name", "objectName", "title");
        if (name != null) {
            var type = textOf(element, "type", "objectType", "kind", "category");
            var pkg = textOf(element, "package", "packageName", "devclass");
            var description = textOf(element, "description", "summary", "text", "title");
            results.add(new SapObjectSummary(
                    type == null ? "Unknown" : type,
                    name,
                    pkg == null ? "" : pkg,
                    description == null ? "" : description
            ));
        }
        var children = element.getChildNodes();
        for (int i = 0; i < children.getLength(); i++) {
            var child = children.item(i);
            if (child instanceof Element childElement) {
                collectXmlCandidates(childElement, results);
            }
        }
    }

    private SapObjectSummary parseMetadata(String body, String fallbackName) {
        var name = firstTextSafely(body, "name", "objectName", "title");
        var type = firstTextSafely(body, "type", "objectType", "kind", "category");
        var pkg = firstTextSafely(body, "package", "packageName", "devclass");
        var description = firstTextSafely(body, "description", "summary", "text", "title");
        return new SapObjectSummary(
                type == null ? "Unknown" : type,
                name == null ? fallbackName : name,
                pkg == null ? "" : pkg,
                description == null ? "" : description
        );
    }

    private Optional<String> extractPayload(String body) {
        if (body == null || body.isBlank()) {
            return Optional.empty();
        }
        var trimmed = body.trim();
        if (trimmed.startsWith("{") || trimmed.startsWith("[")) {
            try {
                var root = objectMapper.readTree(trimmed);
                var value = firstText(root, "source", "content", "code", "text", "value");
                if (value != null) {
                    return Optional.of(value);
                }
            } catch (Exception ignored) {
            }
        }
        if (trimmed.startsWith("<")) {
            try {
                var factory = DocumentBuilderFactory.newInstance();
                factory.setNamespaceAware(false);
                var builder = factory.newDocumentBuilder();
                var document = builder.parse(new java.io.ByteArrayInputStream(trimmed.getBytes(StandardCharsets.UTF_8)));
                var value = textOf(document.getDocumentElement(), "source", "content", "code", "text", "value");
                if (value != null) {
                    return Optional.of(value);
                }
                var textContent = document.getDocumentElement().getTextContent();
                if (textContent != null && !textContent.isBlank()) {
                    return Optional.of(textContent.trim());
                }
            } catch (Exception ignored) {
            }
        }
        return Optional.empty();
    }

    private String firstTextSafely(String body, String... keys) {
        if (body == null || body.isBlank()) {
            return null;
        }
        var trimmed = body.trim();
        if (trimmed.startsWith("{") || trimmed.startsWith("[")) {
            try {
                return firstText(objectMapper.readTree(trimmed), keys);
            } catch (Exception ignored) {
            }
        }
        if (trimmed.startsWith("<")) {
            try {
                var factory = DocumentBuilderFactory.newInstance();
                factory.setNamespaceAware(false);
                var builder = factory.newDocumentBuilder();
                var document = builder.parse(new java.io.ByteArrayInputStream(trimmed.getBytes(StandardCharsets.UTF_8)));
                return textOf(document.getDocumentElement(), keys);
            } catch (Exception ignored) {
            }
        }
        return null;
    }

    private String firstText(JsonNode node, String... keys) {
        if (node == null || keys == null) {
            return null;
        }
        for (var key : keys) {
            if (node.has(key) && !node.get(key).isNull()) {
                var value = node.get(key);
                if (value.isTextual() || value.isNumber() || value.isBoolean()) {
                    return value.asText();
                }
                var nested = firstText(value, keys);
                if (nested != null) {
                    return nested;
                }
            }
        }
        if (node.isObject()) {
            var iterator = node.fields();
            while (iterator.hasNext()) {
                var entry = iterator.next();
                var nested = firstText(entry.getValue(), keys);
                if (nested != null) {
                    return nested;
                }
            }
        } else if (node.isArray()) {
            for (var child : node) {
                var nested = firstText(child, keys);
                if (nested != null) {
                    return nested;
                }
            }
        }
        return null;
    }

    private String textOf(Element element, String... names) {
        if (element == null || names == null) {
            return null;
        }
        for (var name : names) {
            var direct = childText(element, name);
            if (direct != null) {
                return direct;
            }
            var attribute = element.hasAttribute(name) ? element.getAttribute(name) : null;
            if (attribute != null && !attribute.isBlank()) {
                return attribute.trim();
            }
        }
        var children = element.getChildNodes();
        for (int i = 0; i < children.getLength(); i++) {
            var child = children.item(i);
            if (child instanceof Element childElement) {
                var nested = textOf(childElement, names);
                if (nested != null) {
                    return nested;
                }
            }
        }
        return null;
    }

    private String childAttribute(Element element, String childName, String attrName) {
        var nodeList = element.getElementsByTagName(childName);
        if (nodeList.getLength() == 0) {
            return null;
        }
        var node = nodeList.item(0);
        if (node instanceof Element childElement && childElement.hasAttribute(attrName)) {
            var value = childElement.getAttribute(attrName);
            return value == null || value.isBlank() ? null : value.trim();
        }
        return null;
    }

    private String childText(Element element, String childName) {
        var nodeList = element.getElementsByTagName(childName);
        if (nodeList.getLength() == 0) {
            return null;
        }
        var node = nodeList.item(0);
        var value = node == null ? null : node.getTextContent();
        return value == null || value.isBlank() ? null : value.trim();
    }

    private SapAdtRequest request(String method, java.net.URI uri, Map<String, List<String>> extraHeaders, String body) {
        var headers = new LinkedHashMap<String, List<String>>();
        headers.put("Accept", List.of("application/json, application/xml, text/plain, */*"));
        if (extraHeaders != null) {
            headers.putAll(extraHeaders);
        }
        var authHeader = config.authHeaderValue();
        if (authHeader != null) {
            headers.put("Authorization", List.of(authHeader));
        }
        return new SapAdtRequest(method, uri, headers, body);
    }

    private SapAdtRequest discoveryRequest(java.net.URI baseUri) {
        var headers = new LinkedHashMap<String, List<String>>();
        headers.put("Accept", List.of(DISCOVERY_ACCEPT));
        var authHeader = config.authHeaderValue();
        if (authHeader != null) {
            headers.put("Authorization", List.of(authHeader));
        }
        return new SapAdtRequest("GET", config.csrfUri(baseUri), headers, null);
    }

    private void ensureConfigured() {
        if (!isConfigured()) {
            throw new IllegalStateException(initializationGuide());
        }
    }

    private java.net.URI selectActiveBaseUri() {
        if (!config.isConfigured()) {
            return null;
        }
        RuntimeException lastFailure = null;
        for (var candidate : config.baseUrls()) {
            try {
                var response = transport.send(request("GET", config.csrfUri(candidate), null, null));
                if (response.statusCode() < 500) {
                    return candidate;
                }
            } catch (RuntimeException ex) {
                lastFailure = ex;
            }
        }
        throw new IllegalStateException("""
                SAP ADT connection failed for all candidate base URLs.
                Please verify SAP_BASE_URL or SAP_BASE_URLS, or SAP_HOST and SAP_PORT.
                Last error: %s

                """.stripIndent().formatted(lastFailure == null ? "unknown" : lastFailure.getMessage()) + initializationGuide());
    }

    private java.net.URI activeBaseUri() {
        if (activeBaseUri == null) {
            activeBaseUri = selectActiveBaseUri();
        }
        return activeBaseUri;
    }

    private String quoteAsJson(String value) {
        return "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n").replace("\r", "\\r") + "\"";
    }

    private record CsrfSession(String token, String cookieHeader) {
    }
}
