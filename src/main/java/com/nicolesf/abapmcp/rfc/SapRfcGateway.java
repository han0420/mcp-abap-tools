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

import java.util.List;
import java.util.Map;

public interface SapRfcGateway {

    boolean isConfigured();

    String initializationGuide();

    String systemInfo();

    String switchSystem(String systemId);

    Map<String, Object> callRfc(String functionName, Map<String, Object> params);

    List<Map<String, Object>> readTable(String tableName, List<String> fields, String whereClause, int maxRows);

    List<Map<String, Object>> getCostCenter(String controllingArea, String costCenter);

    List<Map<String, Object>> getProfitCenter(String controllingArea, String profitCenter);

    List<Map<String, Object>> getEmployee(String employeeNumber);

    List<Map<String, Object>> getOrgUnits(String orgUnit);
}
