package com.zlay.sw.notes.service;

import com.zlay.sw.notes.domain.UserEntity;
import com.zlay.sw.notes.repository.UserRepository;
import java.util.UUID;
import org.springframework.boot.test.context.TestComponent;

/** 集成测试辅助：快速创建隔离的测试用户，不依赖注册接口开关。 */
@TestComponent
public class UserServiceForTest {

    private final UserRepository userRepository;

    /**
     * 构造测试辅助类。
     *
     * @param userRepository 用户仓库
     */
    public UserServiceForTest(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    /**
     * 新建一个随机用户名的测试用户。
     *
     * @return 新建用户 ID
     */
    public long createTestUser() {
        UserEntity user = new UserEntity();
        user.setUsername("test-" + UUID.randomUUID());
        user.setPasswordHash("test-only-hash");
        return userRepository.save(user).getId();
    }
}
