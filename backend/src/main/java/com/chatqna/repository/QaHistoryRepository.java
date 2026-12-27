package com.chatqna.repository;

import com.chatqna.entity.QaHistory;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface QaHistoryRepository extends JpaRepository<QaHistory, Long> {
    List<QaHistory> findByUserIdOrderByCreatedAtDesc(Long userId);
    List<QaHistory> findByUserIdAndDocumentIdOrderByCreatedAtDesc(Long userId, Long documentId);
    Optional<QaHistory> findByIdAndUserId(Long id, Long userId);
    void deleteByDocumentIdAndUserId(Long documentId, Long userId);
}
