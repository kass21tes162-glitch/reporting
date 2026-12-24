package com.bahrdar_university.incident_reporting_system.business.controller;

import com.bahrdar_university.incident_reporting_system.business.dto.IncidentDtos.Filter;
import com.bahrdar_university.incident_reporting_system.business.service.interfaces.IAdminExcelExportService;
import com.bahrdar_university.incident_reporting_system.security.UserPrincipal;
import lombok.AllArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

@AllArgsConstructor
@RestController
@PreAuthorize("hasRole('ADMIN')")
public class AdminExcelExportController {

    private static final MediaType XLSX_MEDIA_TYPE = MediaType.parseMediaType(
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");

    private final IAdminExcelExportService excelExportService;

    @GetMapping("/api/admin/export/excel")
    public ResponseEntity<byte[]> exportExcel(@AuthenticationPrincipal UserPrincipal principal, Filter filter) {
        byte[] bytes = excelExportService.exportSystemWorkbook(principal, filter);
        return ResponseEntity.ok()
                .contentType(XLSX_MEDIA_TYPE)
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"ucsirs-system-export-" + LocalDate.now() + ".xlsx\"")
                .cacheControl(CacheControl.noStore())
                .body(bytes);
    }
}
