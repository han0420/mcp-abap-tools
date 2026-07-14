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

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

public class RfcReadTableParser {

    public List<Map<String, Object>> parseRows(List<String> fieldNames, List<String> rawRows, String delimiter) {
        Objects.requireNonNull(rawRows, "rawRows");
        var normalizedDelimiter = delimiter == null || delimiter.isBlank() ? "|" : delimiter;
        if (fieldNames == null || fieldNames.isEmpty()) {
            return rawRows.stream()
                    .map(row -> Map.<String, Object>of("__raw", row == null ? "" : row))
                    .toList();
        }

        var results = new ArrayList<Map<String, Object>>();
        for (var rawRow : rawRows) {
            var row = new LinkedHashMap<String, Object>();
            var values = split(rawRow == null ? "" : rawRow, normalizedDelimiter);
            for (var i = 0; i < fieldNames.size(); i++) {
                var fieldName = fieldNames.get(i);
                if (i < values.size()) {
                    if (i == fieldNames.size() - 1 && values.size() > fieldNames.size()) {
                        row.put(fieldName, String.join(normalizedDelimiter, values.subList(i, values.size())));
                    } else {
                        row.put(fieldName, values.get(i));
                    }
                } else {
                    row.put(fieldName, "");
                }
            }
            results.add(row);
        }
        return results;
    }

    private List<String> split(String value, String delimiter) {
        if (value.isEmpty()) {
            return List.of("");
        }
        var parts = value.split(java.util.regex.Pattern.quote(delimiter), -1);
        var result = new ArrayList<String>(parts.length);
        for (var part : parts) {
            result.add(part);
        }
        return result;
    }
}
