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

package com.nicolesf.abapmcp.runtime;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SapMcpApplicationConfigTest {

    @Test
    void defaultsToAdtMode() {
        var config = SapMcpApplicationConfig.fromEnvironment(Map.of());

        assertEquals(SapMcpMode.ADT, config.mode());
        assertTrue(config.adt().verifySsl());
    }

    @Test
    void parsesAdtModeWhenRequested() {
        var config = SapMcpApplicationConfig.fromEnvironment(Map.of(
                "SAP_MCP_MODE", "adt"
        ));

        assertEquals(SapMcpMode.ADT, config.mode());
    }
}
