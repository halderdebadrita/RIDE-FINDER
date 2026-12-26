package com.ridefinder.safety;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface BlockedUserRepository extends JpaRepository<BlockedUser, BlockedUser.Key> {
    @Query("select count(b) > 0 from BlockedUser b where (b.blockerId = :a and b.blockedId = :b) or (b.blockerId = :b and b.blockedId = :a)")
    boolean eitherBlocked(@Param("a") UUID a, @Param("b") UUID b);

    List<BlockedUser> findByBlockerIdOrderByCreatedAtDesc(UUID blockerId);
}
