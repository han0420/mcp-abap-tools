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

import com.fasterxml.jackson.databind.ObjectMapper;
import com.nicolesf.abapmcp.adt.SapAdtGateway;
import com.nicolesf.abapmcp.adt.SapObjectSummary;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

public class SapDdicService {

    private final SapAdtGateway gateway;
    private final ObjectMapper objectMapper = new ObjectMapper();

    public SapDdicService(SapAdtGateway gateway) {
        this.gateway = Objects.requireNonNull(gateway, "gateway");
    }

    public Map<String, Object> resolveDdIc(String name) {
        var upper = name == null ? "" : name.trim().toUpperCase();
        for (var type : new String[] {"TABLE", "STRUCTURE"}) {
            try {
                var source = gateway.getSource(type, upper);
                var meta = gateway.getMetadata(type, upper);
                return buildResult(upper, type.toLowerCase(), source, meta);
            } catch (RuntimeException ignored) {
            }
        }
        for (var type : new String[] {"TABLE_TYPE", "DATA_ELEMENT", "DOMAIN"}) {
            try {
                var meta = gateway.getMetadata(type, upper);
                return buildResult(upper, type.toLowerCase(), "", meta);
            } catch (RuntimeException ignored) {
            }
        }
        throw new IllegalArgumentException("DDIC object not found: " + upper);
    }

    private Map<String, Object> buildResult(String name, String kind, String source, SapObjectSummary meta) {
        var result = new LinkedHashMap<String, Object>();
        result.put("name", name);
        result.put("kind", kind);
        result.put("source", source);
        result.put("metadata", Map.of(
                "name", meta.name(),
                "type", meta.type(),
                "package", meta.packageName(),
                "description", meta.description()
        ));
        return result;
    }

    public String toJson(Map<String, Object> value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }
}
