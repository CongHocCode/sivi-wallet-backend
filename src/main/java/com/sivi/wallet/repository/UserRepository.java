package com.sivi.wallet.repository;

import com.sivi.wallet.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long> {
    Optional<User> findByUsername(String username);

    Boolean existsByUsername(String username);

    Boolean existsByEmail(String email);

    long countByIdIn(Collection<Long> userIds);

    @Query("SELECT u FROM User u WHERE " +
            "((u.isGuest = false AND u.id <> :currentUserId) OR (u.isGuest = true AND u.createdByUserId = :currentUserId)) " +
            "AND (LOWER(u.username) LIKE LOWER(CONCAT('%', :keyword, '%')) OR " +
            "LOWER(u.email) LIKE LOWER(CONCAT('%', :keyword, '%')) OR " +
            "LOWER(u.fullName) LIKE LOWER(CONCAT('%', :keyword, '%')))")
    List<User> searchUsers(@Param("keyword") String keyword, @Param("currentUserId") Long currentUserId);
}