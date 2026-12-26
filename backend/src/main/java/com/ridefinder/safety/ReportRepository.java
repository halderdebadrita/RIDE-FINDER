package com.ridefinder.safety;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface ReportRepository extends JpaRepository<Report, UUID> {
    @Query(value = "select r from Report r join fetch r.reporter join fetch r.reportedUser where (:status is null or r.status = :status) order by r.createdAt desc",
            countQuery = "select count(r) from Report r where (:status is null or r.status = :status)")
    Page<Report> adminList(@Param("status") Report.Status status, Pageable pageable);

    @Query("select r from Report r join fetch r.reportedUser where r.reporter.id = :userId order by r.createdAt desc")
    List<Report> byReporter(@Param("userId") UUID userId);

    long countByStatus(Report.Status status);

    @Query("select count(r) from Report r where r.reporter.id = :reporterId and r.createdAt > :since")
    long countRecent(@Param("reporterId") UUID reporterId, @Param("since") Instant since);
}
