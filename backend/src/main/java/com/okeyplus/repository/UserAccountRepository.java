package com.okeyplus.repository;

import com.okeyplus.model.UserAccount;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface UserAccountRepository extends JpaRepository<UserAccount, Long> {
    Optional<UserAccount> findByUsernameIgnoreCase(String username);
    List<UserAccount> findTop20ByOrderByChipsDescWinsDesc();
}
