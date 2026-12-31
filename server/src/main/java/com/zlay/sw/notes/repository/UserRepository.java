package com.zlay.sw.notes.repository;

import com.zlay.sw.notes.domain.UserEntity;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

/** 用户数据访问；所有查询按唯一键定位，禁止跨用户读取。 */
public interface UserRepository extends JpaRepository<UserEntity, Long> {

    /** 按用户名查找（用户名可为空的微信用户不会被此查询命中）。 */
    Optional<UserEntity> findByUsername(String username);

    /** 按微信 openid 查找。 */
    Optional<UserEntity> findByWechatOpenid(String openid);

    /** 判断用户名是否已被占用。 */
    boolean existsByUsername(String username);
}
