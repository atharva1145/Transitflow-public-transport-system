package com.transitflow.repository;

import com.transitflow.domain.SegmentTravelRecord;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface SegmentTravelRecordRepository extends JpaRepository<SegmentTravelRecord, Long> {

    List<SegmentTravelRecord> findByRouteIdAndFromStopIdAndToStopIdAndHourOfDayAndWeekend(
            Long routeId, Long fromStopId, Long toStopId, int hourOfDay, boolean weekend);

    List<SegmentTravelRecord> findByRouteIdAndFromStopIdAndToStopIdAndHourOfDay(
            Long routeId, Long fromStopId, Long toStopId, int hourOfDay);

    List<SegmentTravelRecord> findByRouteIdAndFromStopIdAndToStopId(
            Long routeId, Long fromStopId, Long toStopId);

    List<SegmentTravelRecord> findByRouteId(Long routeId);

    @Query("SELECT r.hourOfDay, AVG(r.actualTravelSeconds - r.scheduledTravelSeconds), AVG(r.averageSpeedKmh), COUNT(r) " +
            "FROM SegmentTravelRecord r WHERE (:routeId IS NULL OR r.routeId = :routeId) GROUP BY r.hourOfDay ORDER BY r.hourOfDay")
    List<Object[]> aggregateHourlyPerformance(@Param("routeId") Long routeId);
}
