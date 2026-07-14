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

class RfcProxyConfigTest {

    @Test
    void readsRfcSystemsFromEnvironment() {
        var config = RfcProxyConfig.fromEnvironment(Map.of(
                "SAP_SYSTEM_ID", "HRD",
                "SAP_HOST", "10.249.22.11",
                "SAP_SYSNR", "00",
                "SAP_CLIENT", "200",
                "SAP_USER", "DTT_WANGG",
                "SAP_PASSWORD", "secret",
                "SAP_LANG", "ZH",
                "SAP_JCO_LIBRARY_DIR", "/Users/nicolesf/Desktop/han/文档处理/mcp-abap-tools/lib"
        ));

        assertEquals("HRD", config.defaultSystemId());
        assertTrue(config.systems().containsKey("HRD"));
        assertEquals("/Users/nicolesf/Desktop/han/文档处理/mcp-abap-tools/lib", config.jcoLibraryDir().toString());
        assertEquals("10.249.22.11", config.systems().get("HRD").ashost());
        assertEquals("200", config.systems().get("HRD").client());
    }
}
