package ma.crediz.app.rag;

import org.springframework.data.jpa.repository.JpaRepository;

public interface KbChunkRepository extends JpaRepository<KbChunk, Long> {
}
