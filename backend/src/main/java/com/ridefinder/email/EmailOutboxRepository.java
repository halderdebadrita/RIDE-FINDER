package com.ridefinder.email;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface EmailOutboxRepository extends JpaRepository<EmailOutbox, UUID> {
    @Query("select e from EmailOutbox e where lower(e.toEmail) = lower(:to) order by e.createdAt desc limit 20")
    List<EmailOutbox> latestFor(@Param("to") String to);
}
