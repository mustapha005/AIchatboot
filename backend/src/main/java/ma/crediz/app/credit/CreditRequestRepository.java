package ma.crediz.app.credit;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CreditRequestRepository extends JpaRepository<CreditRequest, Long> {

    List<CreditRequest> findByClientIdOrderByCreatedAtDesc(Long clientId);

    List<CreditRequest> findAllByOrderByCreatedAtDesc();

    List<CreditRequest> findByStatusOrderByCreatedAtDesc(RequestStatus status);

    boolean existsByClientId(Long clientId);
}
