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

import java.util.LinkedHashMap;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RemoteSapAdtGatewayDiscoveryTest {

    @Test
    void choosesFirstReachableCandidateBaseUrl() {
        var transport = new FakeTransport();
        transport.enqueue("GET http://10.249.22.11:8000/sap/bc/adt/discovery", new SapAdtResponse(503, "unavailable", Map.of()));
        transport.enqueue("GET https://10.249.22.11:443/sap/bc/adt/discovery", new SapAdtResponse(200, "", Map.of()));

        var config = SapAdtRuntimeConfig.fromEnvironment(Map.of(
                "SAP_BASE_URLS", "http://10.249.22.11:8000, https://10.249.22.11:443",
                "SAP_AUTH_MODE", "basic",
                "SAP_USER", "DTT_WANGG",
                "SAP_PASSWORD", "secret"
        ));
        var gateway = new RemoteSapAdtGateway(config, transport);

        assertEquals("pong (200)", gateway.ping());
        assertEquals(List.of(
                "GET http://10.249.22.11:8000/sap/bc/adt/discovery",
                "GET https://10.249.22.11:443/sap/bc/adt/discovery",
                "GET https://10.249.22.11:443/sap/bc/adt/discovery"
        ), transport.requestLog());
    }

    @Test
    void exposesLastFailureWhenAllCandidatesFail() {
        var transport = new FakeTransport();
        transport.enqueueFailure("GET https://sap.example.com/sap/bc/adt/discovery", new RuntimeException("TLS handshake failed"));

        var config = SapAdtRuntimeConfig.fromEnvironment(Map.of(
                "SAP_BASE_URL", "https://sap.example.com",
                "SAP_AUTH_MODE", "basic",
                "SAP_USER", "DTT_WANGXF",
                "SAP_PASSWORD", "secret"
        ));

        var gateway = new RemoteSapAdtGateway(config, transport);
        var error = org.junit.jupiter.api.Assertions.assertThrows(IllegalStateException.class, gateway::ping);
        assertTrue(error.getMessage().contains("TLS handshake failed"));
        assertEquals(List.of("GET https://sap.example.com/sap/bc/adt/discovery"), transport.requestLog());
    }

    private static final class FakeTransport implements SapAdtTransport {
        private final Map<String, SapAdtResponse> responses = new LinkedHashMap<>();
        private final Map<String, RuntimeException> failures = new LinkedHashMap<>();
        private final List<String> requestLog = new ArrayList<>();

        void enqueue(String key, SapAdtResponse response) {
            responses.put(key, response);
        }

        void enqueueFailure(String key, RuntimeException failure) {
            failures.put(key, failure);
        }

        List<String> requestLog() {
            return requestLog;
        }

        @Override
        public SapAdtResponse send(SapAdtRequest request) {
            var key = request.method() + " " + request.uri();
            requestLog.add(key);
            var failure = failures.get(key);
            if (failure != null) {
                throw failure;
            }
            var response = responses.get(key);
            if (response == null) {
                throw new IllegalStateException("No fake response for " + key);
            }
            return response;
        }
    }
}
