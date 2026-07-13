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

package com.nicolesf.abapmcp.service;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

public class ChangePreviewService {

    public ChangePreview preview(String before, String after) {
        var beforeLines = splitLines(before);
        var afterLines = splitLines(after);
        var diff = buildSimpleDiff(beforeLines, afterLines);
        return new ChangePreview(diff);
    }

    private List<String> splitLines(String value) {
        if (value == null || value.isBlank()) {
            return List.of();
        }
        return value.lines().toList();
    }

    private String buildSimpleDiff(List<String> before, List<String> after) {
        var diff = new ArrayList<String>();
        int max = Math.max(before.size(), after.size());
        for (int i = 0; i < max; i++) {
            String beforeLine = i < before.size() ? before.get(i) : null;
            String afterLine = i < after.size() ? after.get(i) : null;
            if (Objects.equals(beforeLine, afterLine)) {
                continue;
            }
            if (beforeLine != null) {
                diff.add("-" + beforeLine);
            }
            if (afterLine != null) {
                diff.add("+" + afterLine);
            }
        }
        return String.join(System.lineSeparator(), diff);
    }

    public record ChangePreview(String diff) {
    }
}
