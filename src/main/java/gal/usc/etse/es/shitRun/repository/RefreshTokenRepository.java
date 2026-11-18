package gal.usc.etse.es.shitRun.repository;

import gal.usc.etse.es.shitRun.model.entity.RefreshToken;
import org.jspecify.annotations.NullMarked;
import org.springframework.data.repository.CrudRepository;
import org.springframework.stereotype.Repository;

import java.util.Collection;

@SuppressWarnings("UnusedReturnValue")
@NullMarked
@Repository
public interface RefreshTokenRepository extends CrudRepository<RefreshToken, String> {
    Collection<RefreshToken> findByUser(String user);

    // Redis derived queries select records; deletion must use CrudRepository's delete operation.
    default Collection<RefreshToken> deleteAllByUser(String user) {
        Collection<RefreshToken> tokens = findByUser(user);
        deleteAll(tokens);
        return tokens;
    }

}
