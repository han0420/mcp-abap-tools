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

import com.nicolesf.abapmcp.config.SapAdtRuntimeConfig;
import org.junit.jupiter.api.Test;

import java.net.URI;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RemoteSapAdtGatewayTest {

    @Test
    void constructorDoesNotProbeSapUntilFirstCall() {
        var transport = new FakeTransport();
        transport.enqueue("GET /sap/bc/adt/discovery", new SapAdtResponse(200, "", Map.of()));
        transport.enqueue("GET /sap/bc/adt/discovery", new SapAdtResponse(200, "", Map.of()));

        var config = SapAdtRuntimeConfig.fromEnvironment(Map.of(
                "SAP_BASE_URL", "https://sap.example.com",
                "SAP_AUTH_MODE", "basic",
                "SAP_USER", "DEVELOPER",
                "SAP_PASSWORD", "secret"
        ));

        var gateway = new RemoteSapAdtGateway(config, transport);

        assertTrue(transport.requestLog().isEmpty());
        assertEquals("pong (200)", gateway.ping());
        assertEquals(List.of("GET /sap/bc/adt/discovery", "GET /sap/bc/adt/discovery"), transport.requestLog());
    }

    @Test
    void searchObjectsParsesRemoteJsonResults() {
        var transport = new FakeTransport();
        transport.enqueue("GET /sap/bc/adt/discovery", new SapAdtResponse(200, "", Map.of()));
        transport.enqueue("GET /sap/bc/adt/repository/informationsystem/search", new SapAdtResponse(200, """
                {
                  "objects": [
                    {
                      "type": "Class",
                      "name": "ZCL_HELLO",
                      "package": "Z_DEMO",
                      "description": "Hello world class"
                    }
                  ]
                }
                """, Map.of()));

        var config = SapAdtRuntimeConfig.fromEnvironment(Map.of(
                "SAP_BASE_URL", "https://sap.example.com",
                "SAP_AUTH_MODE", "basic",
                "SAP_USER", "DEVELOPER",
                "SAP_PASSWORD", "secret"
        ));
        var gateway = new RemoteSapAdtGateway(config, transport);

        var results = gateway.searchObjects("ZCL", 10);

        assertEquals("Basic REVWRUxPUEVSOnNlY3JldA==", transport.firstRequestHeader("Authorization"));
        assertEquals(1, results.size());
        assertEquals("ZCL_HELLO", results.get(0).name());
        assertEquals("Z_DEMO", results.get(0).packageName());
        assertEquals("Hello world class", results.get(0).description());
    }

    @Test
    void updateAndActivateFetchesCsrfTokenAndUsesConfiguredEndpoints() {
        var transport = new FakeTransport();
        transport.enqueue("GET /sap/bc/adt/discovery", new SapAdtResponse(200, "", Map.of(
                "x-csrf-token", List.of("TOKEN-123"),
                "set-cookie", List.of("sap-session=abc; Path=/; HttpOnly")
        )));
        transport.enqueue("GET /sap/bc/adt/discovery", new SapAdtResponse(200, "", Map.of(
                "x-csrf-token", List.of("TOKEN-123"),
                "set-cookie", List.of("sap-session=abc; Path=/; HttpOnly")
        )));
        transport.enqueue("GET /sap/bc/adt/oo/classes/ZCL_HELLO/source/main", new SapAdtResponse(200, """
                CLASS zcl_hello DEFINITION PUBLIC CREATE PUBLIC.
                ENDCLASS.
                """, Map.of()));
        transport.enqueue("PUT /sap/bc/adt/oo/classes/ZCL_HELLO/source/main", new SapAdtResponse(200, "", Map.of()));
        transport.enqueue("GET /sap/bc/adt/discovery", new SapAdtResponse(200, "", Map.of(
                "x-csrf-token", List.of("TOKEN-123"),
                "set-cookie", List.of("sap-session=abc; Path=/; HttpOnly")
        )));
        transport.enqueue("POST /sap/bc/adt/activation", new SapAdtResponse(200, "{\"activated\":true}", Map.of()));
        transport.enqueue("GET /sap/bc/adt/oo/classes/ZCL_HELLO/source/main", new SapAdtResponse(200, """
                CLASS zcl_hello DEFINITION PUBLIC CREATE PUBLIC.
                ENDCLASS.
                """, Map.of()));

        var config = SapAdtRuntimeConfig.fromEnvironment(Map.of(
                "SAP_BASE_URL", "https://sap.example.com",
                "SAP_AUTH_MODE", "basic",
                "SAP_USER", "DEVELOPER",
                "SAP_PASSWORD", "secret"
        ));
        var gateway = new RemoteSapAdtGateway(config, transport);

        var result = gateway.updateAndActivate("ZCL_HELLO", """
                CLASS zcl_hello DEFINITION PUBLIC CREATE PUBLIC.
                ENDCLASS.
                """);

        assertTrue(result.activated());
        assertEquals(List.of(
                "GET /sap/bc/adt/discovery",
                "GET /sap/bc/adt/oo/classes/ZCL_HELLO/source/main",
                "GET /sap/bc/adt/discovery",
                "PUT /sap/bc/adt/oo/classes/ZCL_HELLO/source/main",
                "GET /sap/bc/adt/discovery",
                "POST /sap/bc/adt/activation"
        ), transport.requestLog());
        assertEquals("TOKEN-123", transport.headerValuesFor("PUT /sap/bc/adt/oo/classes/ZCL_HELLO/source/main", "x-csrf-token").get(0));
        assertTrue(transport.headerValuesFor("PUT /sap/bc/adt/oo/classes/ZCL_HELLO/source/main", "Cookie").get(0).contains("sap-session=abc"));
    }

    private static final class FakeTransport implements SapAdtTransport {
        private final Map<String, ArrayDeque<SapAdtResponse>> responses = new LinkedHashMap<>();
        private final List<String> requestLog = new ArrayList<>();
        private final Map<String, Map<String, List<String>>> headersByRequest = new LinkedHashMap<>();

        void enqueue(String key, SapAdtResponse response) {
            responses.computeIfAbsent(key, ignored -> new ArrayDeque<>()).add(response);
        }

        List<String> requestLog() {
            return requestLog;
        }

        List<String> headerValuesFor(String key, String headerName) {
            return headersByRequest.getOrDefault(key, Map.of()).getOrDefault(headerName.toLowerCase(), List.of());
        }

        String firstRequestHeader(String headerName) {
            return headersByRequest.values().stream()
                    .map(map -> map.get(headerName.toLowerCase()))
                    .filter(values -> values != null && !values.isEmpty())
                    .map(values -> values.get(0))
                    .findFirst()
                    .orElse(null);
        }

        @Override
        public SapAdtResponse send(SapAdtRequest request) {
            var key = request.method() + " " + request.uri().getPath();
            requestLog.add(key);
            headersByRequest.put(key, normalize(request.headers()));
            var queue = responses.get(key);
            if (queue == null || queue.isEmpty()) {
                throw new IllegalStateException("No fake response for " + key);
            }
            return queue.removeFirst();
        }

        private Map<String, List<String>> normalize(Map<String, List<String>> headers) {
            var normalized = new LinkedHashMap<String, List<String>>();
            headers.forEach((name, values) -> normalized.put(name.toLowerCase(), values));
            return normalized;
        }
    }
}
