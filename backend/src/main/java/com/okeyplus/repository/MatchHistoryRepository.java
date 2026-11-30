package com.okeyplus.repository;

import com.okeyplus.model.MatchHistory;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface MatchHistoryRepository extends JpaRepository<MatchHistory, Long> {
    List<MatchHistory> findTop20ByParticipantsContainingIgnoreCaseOrderByPlayedAtDesc(String username);
}
