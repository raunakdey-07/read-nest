package com.readnest.library;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface LibraryMediaRepository extends JpaRepository<LibraryMedia, Long> {
    List<LibraryMedia> findByLibraryIdOrderByIdAsc(Long libraryId);
    long countByLibraryIdAndKind(Long libraryId, MediaKind kind);
}
