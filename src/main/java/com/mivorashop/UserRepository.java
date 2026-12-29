
package com.mivorashop;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface UserRepository extends JpaRepository<AppUser, Long> {

    Optional<AppUser> findByEmail(String email);

    boolean existsByEmail(String email);

    List<AppUser> findByRole(String role);

    List<AppUser> findByRoleAndStatus(String role, String status);

    long countByRole(String role);

    long countByRoleAndStatus(String role, String status);
}
