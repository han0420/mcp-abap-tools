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

package com.nicolesf.abapmcp.service;

import com.nicolesf.abapmcp.adt.PackageObjectSummary;
import com.nicolesf.abapmcp.adt.SapAdtGateway;
import com.nicolesf.abapmcp.adt.SapObjectSummary;
import com.nicolesf.abapmcp.adt.UpdateResult;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SapLearningServiceTest {

    @TempDir
    Path tempDir;

    @Test
    void learnFromObjectCreatesLearningCardAndSnapshot() throws Exception {
        var stateDir = tempDir.resolve("state");
        var exportDir = tempDir.resolve("export");
        var gateway = new StubGateway();
        var snapshotService = new SapSnapshotService(stateDir, exportDir);
        var service = new SapLearningService(gateway, snapshotService, stateDir);

        var result = service.learnFromObject("CLASS", "ZCL_HELLO");

        var cardPath = stateDir.resolve("learned/class/ZCL_HELLO.md");
        assertTrue(Files.exists(cardPath));
        assertNotNull(result.snapshotId());
        assertFalse(result.snapshotId().isBlank());
        assertEquals(cardPath.toAbsolutePath().normalize(), result.cardPath().toAbsolutePath().normalize());

        var status = service.status();
        assertEquals(1L, status.learnedCount());
        assertEquals("ZCL_HELLO", status.recentDiscoveries().get(0).name());
    }

    @Test
    void learnInsightWritesMarkdownCardAndChangelog() throws Exception {
        var stateDir = tempDir.resolve("state");
        var exportDir = tempDir.resolve("export");
        var snapshotService = new SapSnapshotService(stateDir, exportDir);
        var service = new SapLearningService(new StubGateway(), snapshotService, stateDir);

        var result = service.learnInsight(
                "class",
                "ZCL_CALC",
                "manual analysis",
                "Demonstrate the local learning pipeline",
                "Read metadata first",
                "Prefer small, reusable patterns",
                "Do not hard-code package paths",
                "CLASS zcl_calc DEFINITION PUBLIC CREATE PUBLIC.",
                List.of("ZCL_HELLO", "ZIF_CALC")
        );

        assertTrue(Files.exists(result.cardPath()));
        assertTrue(Files.readString(result.cardPath()).contains("ZCL_CALC"));
        assertTrue(Files.exists(stateDir.resolve("CHANGELOG.md")));
        assertTrue(Files.readString(stateDir.resolve("CHANGELOG.md")).contains("ZCL_CALC"));
    }

    private static final class StubGateway implements SapAdtGateway {
        @Override
        public boolean isConfigured() {
            return true;
        }

        @Override
        public String initializationGuide() {
            return "";
        }

        @Override
        public String ping() {
            return "pong";
        }

        @Override
        public String connectionSummary() {
            return "connected";
        }

        @Override
        public String getSystemInfo() {
            return "{}";
        }

        @Override
        public List<SapObjectSummary> searchObjects(String query, int limit) {
            return List.of();
        }

        @Override
        public List<PackageObjectSummary> listPackageObjects(String packageName) {
            return List.of();
        }

        @Override
        public String getSource(String objectName) {
            return getSource("CLASS", objectName);
        }

        @Override
        public String getSource(String objectType, String objectName) {
            return getSource(objectType, objectName, null);
        }

        @Override
        public String getSource(String objectType, String objectName, String functionGroup) {
            return """
                    CLASS zcl_hello DEFINITION PUBLIC CREATE PUBLIC.
                    ENDCLASS.
                    """;
        }

        @Override
        public SapObjectSummary getMetadata(String objectName) {
            return getMetadata("CLASS", objectName);
        }

        @Override
        public SapObjectSummary getMetadata(String objectType, String objectName) {
            return getMetadata(objectType, objectName, null);
        }

        @Override
        public SapObjectSummary getMetadata(String objectType, String objectName, String functionGroup) {
            return new SapObjectSummary("Class", objectName.toUpperCase(), "Z_DEMO", "Demo class");
        }

        @Override
        public UpdatePreview previewUpdate(String objectName, String newSource) {
            throw new UnsupportedOperationException();
        }

        @Override
        public UpdateResult updateAndActivate(String objectName, String newSource) {
            throw new UnsupportedOperationException();
        }

        @Override
        public List<SapObjectSummary> whereUsed(String objectType, String objectName) {
            return List.of();
        }
    }
}
