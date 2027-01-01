package com.zlay.sw.notes.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.zlay.sw.notes.dto.FolderRequest;
import com.zlay.sw.notes.dto.FolderResponse;
import com.zlay.sw.notes.dto.NoteCreateRequest;
import com.zlay.sw.notes.dto.NoteDetailResponse;
import com.zlay.sw.notes.dto.NoteListItemResponse;
import com.zlay.sw.notes.dto.NoteSaveRequest;
import com.zlay.sw.notes.dto.PagedResponse;
import com.zlay.sw.notes.exception.ApiException;
import com.zlay.sw.notes.repository.UserRepository;
import com.zlay.sw.notes.domain.UserEntity;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;

/**
 * 核心 service 集成测试：覆盖笔记 CRUD、乐观锁冲突、回收站、搜索与文件夹删除移笔记。
 * 安全约束：测试密钥与数据库地址全部来自环境变量，代码内不含任何凭据；
 * 未配置 JWT_SECRET（至少 32 字符）时自动跳过，避免误连本地库。
 */
@SpringBootTest
@Transactional
@EnabledIfEnvironmentVariable(named = "JWT_SECRET", matches = ".{32,}")
class NoteServiceIntegrationTest {

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private FolderService folderService;

    @Autowired
    private NoteService noteService;

    private long userId;

    /** 每个测试创建一个独立用户，避免数据互相干扰。 */
    @BeforeEach
    void setUp() {
        UserEntity user = new UserEntity();
        user.setUsername("test-" + UUID.randomUUID());
        user.setPasswordHash("test-only-hash");
        userId = userRepository.save(user).getId();
    }

    @Test
    void createSaveConflictAndTrashFlow() {
        NoteDetailResponse created = noteService.create(userId, new NoteCreateRequest(null, "# 测试标题\n关键词甲 关键词乙"));
        assertThat(created.title()).isEqualTo("测试标题");
        assertThat(created.version()).isEqualTo(1);

        NoteDetailResponse saved = noteService.save(
            userId, created.id(), new NoteSaveRequest("# 新标题\n关键词甲 关键词丙", null, 1));
        assertThat(saved.version()).isEqualTo(2);
        assertThat(saved.title()).isEqualTo("新标题");

        // 用旧版本号保存必须返回 409 并带回最新笔记，不静默覆盖
        assertThatThrownBy(() -> noteService.save(
            userId, created.id(), new NoteSaveRequest("旧版本内容", null, 1)))
            .isInstanceOf(ApiException.class)
            .satisfies(ex -> {
                ApiException apiEx = (ApiException) ex;
                assertThat(apiEx.getStatus()).isEqualTo(HttpStatus.CONFLICT);
                assertThat(apiEx.getLatestNote()).isNotNull();
            });

        // 多关键词 AND 搜索
        PagedResponse<NoteListItemResponse> hit = noteService.list(userId, "all", null, "关键词甲 关键词丙", 1, 50);
        assertThat(hit.total()).isEqualTo(1);
        assertThat(hit.items().get(0).snippet()).contains("关键词");
        PagedResponse<NoteListItemResponse> miss = noteService.list(userId, "all", null, "关键词甲 不存在词", 1, 50);
        assertThat(miss.total()).isZero();

        // 置顶/收藏不改变 version 与修改时间
        noteService.setPinned(userId, created.id(), true);
        noteService.setFavorite(userId, created.id(), true);
        NoteDetailResponse afterFlags = noteService.get(userId, created.id());
        assertThat(afterFlags.version()).isEqualTo(2);
        assertThat(afterFlags.updatedAt()).isEqualTo(saved.updatedAt());
        assertThat(noteService.list(userId, "pinned", null, null, 1, 50).total()).isEqualTo(1);
        assertThat(noteService.list(userId, "favorite", null, null, 1, 50).total()).isEqualTo(1);

        // 删除进回收站：回收站可见，常规视图不可见
        noteService.softDelete(userId, created.id());
        assertThat(noteService.list(userId, "trash", null, null, 1, 50).total()).isEqualTo(1);
        assertThat(noteService.list(userId, "all", null, "关键词甲", 1, 50).total()).isZero();

        // 恢复
        NoteDetailResponse restored = noteService.restore(userId, created.id());
        assertThat(restored.deletedAt()).isNull();
    }

    @Test
    void deleteFolderMovesNotesToUncategorized() {
        FolderResponse folder = folderService.create(userId, new FolderRequest("工作"));
        NoteDetailResponse note = noteService.create(userId, new NoteCreateRequest(folder.id(), "文件夹内笔记"));

        folderService.delete(userId, folder.id());

        NoteDetailResponse afterDelete = noteService.get(userId, note.id());
        assertThat(afterDelete.folderId()).isNull();
        assertThat(noteService.list(userId, "uncategorized", null, null, 1, 50).total()).isEqualTo(1);
    }

    @Test
    void duplicateFolderNameIsRejected() {
        folderService.create(userId, new FolderRequest("  同名  "));
        assertThatThrownBy(() -> folderService.create(userId, new FolderRequest("同名")))
            .isInstanceOf(ApiException.class)
            .satisfies(ex -> assertThat(((ApiException) ex).getStatus()).isEqualTo(HttpStatus.CONFLICT));
    }
}
