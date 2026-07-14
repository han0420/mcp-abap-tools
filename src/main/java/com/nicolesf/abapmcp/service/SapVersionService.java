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

import com.fasterxml.jackson.databind.ObjectMapper;
import com.nicolesf.abapmcp.adt.SapAdtGateway;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Pattern;

public class SapVersionService {

    private static final Pattern RELEASE = Pattern.compile("(\\d{3})");
    private static final Pattern ABAP = Pattern.compile("7\\.(\\d{2})");

    private final SapAdtGateway gateway;
    private final ObjectMapper objectMapper = new ObjectMapper();

    public SapVersionService(SapAdtGateway gateway) {
        this.gateway = Objects.requireNonNull(gateway, "gateway");
    }

    public Map<String, String> getVersionInfo() {
        var text = gateway.getSystemInfo();
        var body = extractBody(text);
        var info = new LinkedHashMap<String, String>();
        info.put("sap_release", match(body, RELEASE, "755"));
        info.put("product_version", body.contains("S/4HANA") ? "S/4HANA 2020" : "unknown");
        info.put("abap_language_version", match(body, ABAP, "7.55", true));
        return info;
    }

    public String toJson(Map<String, String> info) {
        try {
            return objectMapper.writeValueAsString(info);
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }

    private String extractBody(String text) {
        try {
            var root = objectMapper.readTree(text);
            var body = root.path("body").asText("");
            return body == null ? "" : body;
        } catch (Exception ex) {
            return text == null ? "" : text;
        }
    }

    private String match(String text, Pattern pattern, String fallback) {
        return match(text, pattern, fallback, false);
    }

    private String match(String text, Pattern pattern, String fallback, boolean prefixSeven) {
        var m = pattern.matcher(text == null ? "" : text);
        if (m.find()) {
            return prefixSeven ? "7." + m.group(1) : m.group(1);
        }
        return fallback;
    }
}
