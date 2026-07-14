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

import com.nicolesf.abapmcp.service.ChangePreviewService;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class InMemorySapAdtGateway implements SapAdtGateway {

    private final Map<String, SapObjectState> objects = new LinkedHashMap<>();
    private final ChangePreviewService changePreviewService = new ChangePreviewService();

    @Override
    public boolean isConfigured() {
        return true;
    }

    @Override
    public String initializationGuide() {
        return "In-memory demo backend does not require configuration.";
    }

    @Override
    public String ping() {
        return "pong";
    }

    @Override
    public String connectionSummary() {
        return "Connected to the ABAP ADT demo backend.";
    }

    @Override
    public String getSystemInfo() {
        return """
                {
                  "system": "in-memory-demo",
                  "objects": %d
                }
                """.formatted(searchObjects("", 10_000).size());
    }

    public static InMemorySapAdtGateway withDemoData() {
        var gateway = new InMemorySapAdtGateway();
        gateway.objects.put("ZCL_HELLO", new SapObjectState(
                new SapObjectSummary("Class", "ZCL_HELLO", "Z_DEMO", "Hello world class"),
                """
                CLASS zcl_hello DEFINITION PUBLIC CREATE PUBLIC.
                ENDCLASS.
                """,
                true
        ));
        return gateway;
    }

    @Override
    public List<SapObjectSummary> searchObjects(String query, int limit) {
        var results = new ArrayList<SapObjectSummary>();
        var needle = query == null ? "" : query.toUpperCase();
        for (var entry : objects.values()) {
            if (entry.summary().name().toUpperCase().contains(needle)) {
                results.add(entry.summary());
            }
            if (results.size() >= limit) {
                break;
            }
        }
        return results;
    }

    @Override
    public List<PackageObjectSummary> listPackageObjects(String packageName) {
        return objects.values().stream()
                .map(state -> new PackageObjectSummary(
                        state.summary().name(),
                        state.summary().type(),
                        "",
                        state.summary().description()))
                .toList();
    }

    @Override
    public String getSource(String objectName) {
        return requireObject(objectName).source();
    }

    @Override
    public String getSource(String objectType, String objectName) {
        return getSource(objectName);
    }

    @Override
    public String getSource(String objectType, String objectName, String functionGroup) {
        return getSource(objectName);
    }

    @Override
    public SapObjectSummary getMetadata(String objectName) {
        return requireObject(objectName).summary();
    }

    @Override
    public SapObjectSummary getMetadata(String objectType, String objectName) {
        return getMetadata(objectName);
    }

    @Override
    public SapObjectSummary getMetadata(String objectType, String objectName, String functionGroup) {
        return getMetadata(objectName);
    }

    @Override
    public List<SapObjectSummary> whereUsed(String objectType, String objectName) {
        return List.of();
    }

    @Override
    public UpdatePreview previewUpdate(String objectName, String newSource) {
        var current = requireObject(objectName);
        var preview = changePreviewService.preview(current.source(), newSource);
        return new UpdatePreview(objectName, preview.diff());
    }

    @Override
    public UpdateResult updateAndActivate(String objectName, String newSource) {
        var current = requireObject(objectName);
        var preview = changePreviewService.preview(current.source(), newSource);
        objects.put(objectName, current.withSource(newSource, true));
        return new UpdateResult(true, newSource, preview.diff());
    }

    private SapObjectState requireObject(String objectName) {
        var state = objects.get(objectName);
        if (state == null) {
            throw new IllegalArgumentException("Unknown object: " + objectName);
        }
        return state;
    }

    private record SapObjectState(SapObjectSummary summary, String source, boolean active) {
        private SapObjectState withSource(String newSource, boolean active) {
            return new SapObjectState(summary, newSource, active);
        }
    }
}
