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

import java.util.List;

public interface SapAdtGateway {

    boolean isConfigured();

    String initializationGuide();

    String ping();

    String connectionSummary();

    String getSystemInfo();

    List<SapObjectSummary> searchObjects(String query, int limit);

    List<PackageObjectSummary> listPackageObjects(String packageName);

    String getSource(String objectName);

    default String getSource(String objectType, String objectName) {
        return getSource(objectName);
    }

    default String getSource(String objectType, String objectName, String functionGroup) {
        return getSource(objectType, objectName);
    }

    SapObjectSummary getMetadata(String objectName);

    default SapObjectSummary getMetadata(String objectType, String objectName) {
        return getMetadata(objectName);
    }

    default SapObjectSummary getMetadata(String objectType, String objectName, String functionGroup) {
        return getMetadata(objectType, objectName);
    }

    List<SapObjectSummary> whereUsed(String objectType, String objectName);

    UpdatePreview previewUpdate(String objectName, String newSource);

    UpdateResult updateAndActivate(String objectName, String newSource);

    record UpdatePreview(String objectName, String diff) {
    }
}
