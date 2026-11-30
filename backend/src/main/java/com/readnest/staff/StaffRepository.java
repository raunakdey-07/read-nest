package com.readnest.staff;

import com.readnest.common.Role;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

/** SQL repository. Spring writes the SQL for these methods from their names. */
public interface StaffRepository extends JpaRepository<StaffUser, Long> {
    Optional<StaffUser> findByEmail(String email);
    boolean existsByEmail(String email);
    long countByRole(Role role);
    List<StaffUser> findAllByOrderByCreatedAtDesc();
}
