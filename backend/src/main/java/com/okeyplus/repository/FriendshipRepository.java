package com.okeyplus.repository;

import com.okeyplus.model.Friendship;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface FriendshipRepository extends JpaRepository<Friendship, Long> {
    List<Friendship> findByUsernameIgnoreCaseOrderByCreatedAtDesc(String username);
    Optional<Friendship> findByUsernameIgnoreCaseAndFriendUsernameIgnoreCase(String username, String friendUsername);
}
