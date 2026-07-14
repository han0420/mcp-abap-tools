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

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SapAdtRuntimeConfigDiscoveryTest {

    @Test
    void parsesMultipleCandidateBaseUrls() {
        var config = SapAdtRuntimeConfig.fromEnvironment(Map.of(
                "SAP_BASE_URLS", "http://10.249.22.11:8000, https://10.249.22.11:443"
        ));

        assertEquals(2, config.candidateBaseUrls().size());
        assertEquals("http://10.249.22.11:8000", config.candidateBaseUrls().get(0).toString());
        assertEquals("https://10.249.22.11:443", config.candidateBaseUrls().get(1).toString());
    }
}
