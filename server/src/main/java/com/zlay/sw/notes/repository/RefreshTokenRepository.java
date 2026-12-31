package com.zlay.sw.notes.repository;

import com.zlay.sw.notes.domain.RefreshTokenEntity;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

/** refresh token 摘要数据访问。 */
public interface RefreshTokenRepository extends JpaRepository<RefreshTokenEntity, UUID> {

    /** 按令牌摘要查找记录。 */
    Optional<RefreshTokenEntity> findByTokenHash(String tokenHash);
}
