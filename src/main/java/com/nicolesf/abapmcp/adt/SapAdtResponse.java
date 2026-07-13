/*
 * Copyright 2026 吴德涵, 汪晓峰, 汪刚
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

import java.util.List;
import java.util.Locale;
import java.util.Map;

public record SapAdtResponse(
        int statusCode,
        String body,
        Map<String, List<String>> headers
) {

    public String firstHeader(String name) {
        var values = headers.get(normalize(name));
        if (values == null || values.isEmpty()) {
            return null;
        }
        return values.get(0);
    }

    public List<String> allHeaders(String name) {
        return headers.getOrDefault(normalize(name), List.of());
    }

    private static String normalize(String value) {
        return value == null ? "" : value.toLowerCase(Locale.ROOT);
    }
}
