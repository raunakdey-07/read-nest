package com.readnest.library;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface LibraryClosureRepository extends JpaRepository<LibraryClosure, Long> {
    List<LibraryClosure> findByLibraryIdAndDateGreaterThanEqualOrderByDateAsc(Long libraryId, String from);
    List<LibraryClosure> findByLibraryIdAndDateBetween(Long libraryId, String from, String to);
    Optional<LibraryClosure> findByLibraryIdAndDate(Long libraryId, String date);
}
