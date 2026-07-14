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

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class InMemorySapAdtGatewayTest {

    @Test
    void searchFindsSeededObject() {
        var gateway = InMemorySapAdtGateway.withDemoData();

        var results = gateway.searchObjects("ZCL_HELLO", 10);

        assertEquals(1, results.size());
        assertEquals("ZCL_HELLO", results.get(0).name());
    }

    @Test
    void updateAndActivateReplacesSource() {
        var gateway = InMemorySapAdtGateway.withDemoData();

        var preview = gateway.previewUpdate("ZCL_HELLO", "CLASS zcl_hello DEFINITION. ENDCLASS.");
        assertTrue(preview.diff().contains("-CLASS zcl_hello DEFINITION PUBLIC CREATE PUBLIC."));

        var result = gateway.updateAndActivate("ZCL_HELLO", "CLASS zcl_hello DEFINITION. ENDCLASS.");

        assertTrue(result.activated());
        assertTrue(gateway.getSource("ZCL_HELLO").contains("ENDCLASS."));
    }
}
