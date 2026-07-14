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

package com.nicolesf.abapmcp.rfc;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class RfcReadTableParserTest {

    @Test
    void parsesDelimitedRowsWithoutDependingOnFieldLengths() {
        var parser = new RfcReadTableParser();

        var rows = parser.parseRows(
                List.of("MANDT", "SPRAS", "SPTXT"),
                List.of("100|ZH|中文", "200|EN|English"),
                "|"
        );

        assertThat(rows).containsExactly(
                Map.of("MANDT", "100", "SPRAS", "ZH", "SPTXT", "中文"),
                Map.of("MANDT", "200", "SPRAS", "EN", "SPTXT", "English")
        );
    }

    @Test
    void keepsRawRowWhenFieldNamesAreMissing() {
        var parser = new RfcReadTableParser();

        var rows = parser.parseRows(List.of(), List.of("100|ZH|中文"), "|");

        assertThat(rows).containsExactly(Map.of("__raw", "100|ZH|中文"));
    }
}
