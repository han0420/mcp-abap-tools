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

import com.nicolesf.abapmcp.adt.SapAdtGateway;
import com.nicolesf.abapmcp.adt.PackageObjectSummary;
import com.nicolesf.abapmcp.adt.SapObjectSummary;
import com.nicolesf.abapmcp.adt.UpdateResult;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SapSourceSyncServiceTest {

    @TempDir
    Path tempDir;

    @Test
    void syncScopeWritesClassSourceToPackageFolder() throws Exception {
        var gateway = new StubGateway(
                Map.of("CLASS:ZCL_HELLO", """
                        CLASS zcl_hello DEFINITION PUBLIC CREATE PUBLIC.
                        ENDCLASS.
                        """),
                Map.of("CLASS:ZCL_HELLO", new SapObjectSummary("Class", "ZCL_HELLO", "Z_DEMO", "Hello world class"))
        );
        var service = new SapSourceSyncService(gateway, tempDir);

        var result = service.syncScope("ZCL_HELLO");

        var expectedPath = tempDir.resolve("Z_DEMO/se24/ZCL_HELLO.abap");
        assertTrue(Files.exists(expectedPath));
        assertEquals(expectedPath.toAbsolutePath().normalize(), result.exportPath().toAbsolutePath().normalize());
        assertEquals("CLASS", result.objectType());
        assertEquals("ZCL_HELLO", result.objectName());
        assertEquals("Z_DEMO", result.packageName());
    }

    @Test
    void syncScopeWritesProgramSourceToSe80Folder() throws Exception {
        var gateway = new StubGateway(
                Map.of("PROGRAM:ZDEMO_REPORT", """
                        REPORT zdemo_report.
                        WRITE: / 'Hello'.
                        """),
                Map.of("PROGRAM:ZDEMO_REPORT", new SapObjectSummary("Program", "ZDEMO_REPORT", "Z_DEMO", "Demo report"))
        );
        var service = new SapSourceSyncService(gateway, tempDir);

        var result = service.syncScope("ZDEMO_REPORT");

        var expectedPath = tempDir.resolve("Z_DEMO/se80/programs/ZDEMO_REPORT.abap");
        assertTrue(Files.exists(expectedPath));
        assertEquals(expectedPath.toAbsolutePath().normalize(), result.exportPath().toAbsolutePath().normalize());
        assertEquals("PROGRAM", result.objectType());
        assertEquals("ZDEMO_REPORT", result.objectName());
    }

    @Test
    void syncScopeDownloadsFunctionGroupIncludesAndFunctionModules() throws Exception {
        var gateway = new StubGateway(
                Map.of(
                        "FUNCTION_GROUP:ZDTDHR_SHARE", "Function group metadata",
                        "FUNCTION_INCLUDE:LZDTDHR_SHARETOP", """
                                REPORT lzdthr_sharetop.
                                * top include
                                """,
                        "FUNCTION_INCLUDE:LZDTDHR_SHAREF01", """
                                FUNCTION zfm_share_hello.
                                  WRITE: / 'hello'.
                                ENDFUNCTION.
                                """,
                        "FUNCTION_INCLUDE:LZDTDHR_SHAREU01", """
                                FUNCTION zfm_share_calc.
                                  WRITE: / 'calc'.
                                ENDFUNCTION.
                                """
                ),
                Map.of(
                        "FUNCTION_GROUP:ZDTDHR_SHARE", new SapObjectSummary("Function Group", "ZDTDHR_SHARE", "ZDTDHR_SHARE", "Share group"),
                        "FUNCTION_INCLUDE:LZDTDHR_SHARETOP", new SapObjectSummary("Function Include", "LZDTDHR_SHARETOP", "ZDTDHR_SHARE", "Top include"),
                        "FUNCTION_INCLUDE:LZDTDHR_SHAREF01", new SapObjectSummary("Function Include", "LZDTDHR_SHAREF01", "ZDTDHR_SHARE", "F include"),
                        "FUNCTION_INCLUDE:LZDTDHR_SHAREU01", new SapObjectSummary("Function Include", "LZDTDHR_SHAREU01", "ZDTDHR_SHARE", "U include")
                )
        );
        var service = new SapSourceSyncService(gateway, tempDir);

        var result = service.syncScope("ZDTDHR_SHARE");

        assertTrue(Files.exists(tempDir.resolve("ZDTDHR_SHARE/se80/includes/LZDTDHR_SHARETOP.abap")));
        assertTrue(Files.exists(tempDir.resolve("ZDTDHR_SHARE/se80/includes/LZDTDHR_SHAREF01.abap")));
        assertTrue(Files.exists(tempDir.resolve("ZDTDHR_SHARE/se80/function_modules/ZFM_SHARE_CALC.abap")));
        assertTrue(Files.exists(tempDir.resolve("ZDTDHR_SHARE/se80/function_modules/ZFM_SHARE_HELLO.abap")));
        assertEquals("FUNCTION_GROUP", result.objectType());
        assertEquals("ZDTDHR_SHARE", result.objectName());
    }

    private static final class StubGateway implements SapAdtGateway {
        private final Map<String, String> sourceByKey;
        private final Map<String, SapObjectSummary> metadataByKey;

        private StubGateway(Map<String, String> sourceByKey, Map<String, SapObjectSummary> metadataByKey) {
            this.sourceByKey = sourceByKey;
            this.metadataByKey = metadataByKey;
        }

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
            return metadataByKey.values().stream().toList();
        }

        @Override
        public List<PackageObjectSummary> listPackageObjects(String packageName) {
            return metadataByKey.values().stream()
                    .map(summary -> new PackageObjectSummary(summary.name(), summary.type(), "", summary.description()))
                    .toList();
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
            var key = key(objectType, objectName);
            var source = sourceByKey.get(key);
            if (source == null) {
                throw new IllegalArgumentException("Missing source for " + key);
            }
            return source;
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
            var key = key(objectType, objectName);
            var summary = metadataByKey.get(key);
            if (summary == null) {
                throw new IllegalArgumentException("Missing metadata for " + key);
            }
            return summary;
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

        private String key(String objectType, String objectName) {
            return objectType.toUpperCase() + ":" + objectName.toUpperCase();
        }
    }
}
