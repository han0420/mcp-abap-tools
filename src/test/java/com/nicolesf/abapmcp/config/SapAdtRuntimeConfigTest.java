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

package com.nicolesf.abapmcp.config;

import org.junit.jupiter.api.Test;

import java.net.URI;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SapAdtRuntimeConfigTest {

    @Test
    void missingConfigurationProducesInitializationGuide() {
        var config = SapAdtRuntimeConfig.fromEnvironment(Map.of());

        assertFalse(config.isConfigured());
        assertTrue(config.initializationGuide().contains("SAP_BASE_URL"));
        assertTrue(config.initializationGuide().contains("SAP_USER"));
    }

    @Test
    void basicAuthConfigurationIsReady() {
        var config = SapAdtRuntimeConfig.fromEnvironment(Map.of(
                "SAP_BASE_URL", "https://sap.example.com:443",
                "SAP_AUTH_MODE", "basic",
                "SAP_USER", "DEVELOPER",
                "SAP_PASSWORD", "secret"
        ));

        assertTrue(config.isConfigured());
        assertTrue(config.verifySsl());
    }

    @Test
    void sharedFieldsCanBuildAdtConfiguration() {
        var config = SapAdtRuntimeConfig.fromEnvironment(Map.of(
                "SAP_HOST", "sap.example.com",
                "SAP_PORT", "44300",
                "SAP_AUTH_MODE", "basic",
                "SAP_USER", "DEVELOPER",
                "SAP_PASSWORD", "secret",
                "SAP_CLIENT", "200",
                "SAP_VERIFY_SSL", "false"
        ));

        assertTrue(config.isConfigured());
        assertEquals(URI.create("https://sap.example.com:44300"), config.baseUrls().get(0));
        assertEquals("DEVELOPER", config.username());
        assertEquals("secret", config.password());
        assertEquals("200", config.client());
        assertEquals(false, config.verifySsl());
        assertEquals(URI.create("https://sap.example.com:44300/sap/bc/adt/discovery?sap-client=200"), config.csrfUri(config.baseUrls().get(0)));
    }
}
