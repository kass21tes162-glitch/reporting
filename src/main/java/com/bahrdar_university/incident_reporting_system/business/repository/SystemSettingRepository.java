package com.bahrdar_university.incident_reporting_system.business.repository;

import com.bahrdar_university.incident_reporting_system.business.entity.SystemSetting;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;

public interface SystemSettingRepository extends JpaRepository<SystemSetting, String> {

    @Query("select s from SystemSetting s left join fetch s.updatedBy where s.settingKey in :keys")
    List<SystemSetting> findAllWithUpdaterByKeyIn(@Param("keys") Collection<String> keys);
}
