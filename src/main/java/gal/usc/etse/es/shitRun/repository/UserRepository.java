package gal.usc.etse.es.shitRun.repository;

import gal.usc.etse.es.shitRun.model.entity.User;
import org.jspecify.annotations.NullMarked;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.Query;
import jakarta.persistence.LockModeType;

import java.util.Optional;
import java.util.UUID;

@NullMarked
@Repository
public interface UserRepository extends JpaRepository<User, UUID> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT e FROM User e WHERE e.uuid = :id")
    Optional<User> findByUuidForUpdate(@Param("id") UUID id);

    Optional<User> findByUsername(String username);

    Page<User> findByUsername(String username, Pageable pageable);

    Optional<User> findByEmail(String email);

    Optional<User> findByGoogleSubject(String subject);

    boolean existsByEmailIgnoreCase(String email);

    boolean existsByEmailIgnoreCaseAndGoogleSubjectIsNotNull(String email);

}
