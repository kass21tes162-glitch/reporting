package com.bahrdar_university.incident_reporting_system.business.service.interfaces;

import com.bahrdar_university.incident_reporting_system.business.dto.IncidentDtos.Filter;
import com.bahrdar_university.incident_reporting_system.security.UserPrincipal;

public interface IAdminExcelExportService {
    byte[] exportSystemWorkbook(UserPrincipal principal, Filter filter);
}
