package com.zlay.sw.notes.service;

import com.zlay.sw.notes.domain.FolderEntity;
import com.zlay.sw.notes.dto.FolderRequest;
import com.zlay.sw.notes.dto.FolderResponse;
import com.zlay.sw.notes.exception.ApiException;
import com.zlay.sw.notes.repository.FolderRepository;
import com.zlay.sw.notes.repository.NoteRepository;
import java.util.ArrayList;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 一级文件夹服务：新建、重命名、删除；同用户内不重名，删除时笔记移入未分类。 */
@Service
public class FolderService {

    private final FolderRepository folderRepository;
    private final NoteRepository noteRepository;

    /**
     * 构造文件夹服务。
     *
     * @param folderRepository 文件夹仓库
     * @param noteRepository 笔记仓库（统计笔记数与解绑）
     */
    public FolderService(FolderRepository folderRepository, NoteRepository noteRepository) {
        this.folderRepository = folderRepository;
        this.noteRepository = noteRepository;
    }

    /**
     * 列出当前用户的全部自定义文件夹及各自未删除笔记数。
     *
     * @param userId 当前用户 ID
     * @return 文件夹列表
     */
    @Transactional(readOnly = true)
    public List<FolderResponse> list(long userId) {
        List<FolderEntity> folders = folderRepository.findAllByUserIdOrderBySortAscCreatedAtAsc(userId);
        List<FolderResponse> result = new ArrayList<>();
        for (FolderEntity folder : folders) {
            long count = noteRepository.countByUserIdAndFolderIdAndDeletedAtIsNull(userId, folder.getId());
            result.add(new FolderResponse(folder.getId(), folder.getName(), folder.getSort(), count));
        }
        return result;
    }

    /**
     * 新建文件夹；同名返回 409。
     *
     * @param userId 当前用户 ID
     * @param request 文件夹名称
     * @return 新建文件夹信息
     */
    @Transactional
    public FolderResponse create(long userId, FolderRequest request) {
        String name = normalizeName(request.name());
        if (folderRepository.findByUserIdAndName(userId, name).isPresent()) {
            throw new ApiException(HttpStatus.CONFLICT, "FOLDER_EXISTS", "同名文件夹已存在");
        }
        FolderEntity folder = new FolderEntity();
        folder.setUserId(userId);
        folder.setName(name);
        folder.setSort(folderRepository.findAllByUserIdOrderBySortAscCreatedAtAsc(userId).size());
        folder = folderRepository.save(folder);
        return new FolderResponse(folder.getId(), folder.getName(), folder.getSort(), 0);
    }

    /**
     * 重命名文件夹；同名返回 409。
     *
     * @param userId 当前用户 ID
     * @param folderId 文件夹 ID
     * @param request 新名称
     * @return 更新后的文件夹信息
     */
    @Transactional
    public FolderResponse rename(long userId, Long folderId, FolderRequest request) {
        FolderEntity folder = requireFolder(userId, folderId);
        String name = normalizeName(request.name());
        folderRepository.findByUserIdAndName(userId, name).ifPresent(existing -> {
            if (!existing.getId().equals(folderId)) {
                throw new ApiException(HttpStatus.CONFLICT, "FOLDER_EXISTS", "同名文件夹已存在");
            }
        });
        folder.setName(name);
        folderRepository.save(folder);
        long count = noteRepository.countByUserIdAndFolderIdAndDeletedAtIsNull(userId, folderId);
        return new FolderResponse(folder.getId(), folder.getName(), folder.getSort(), count);
    }

    /**
     * 删除文件夹；事务内先把其中笔记 folder_id 置 NULL，再删文件夹行（规格书第 5 节）。
     * 笔记不连带删除。
     *
     * @param userId 当前用户 ID
     * @param folderId 文件夹 ID
     */
    @Transactional
    public void delete(long userId, Long folderId) {
        requireFolder(userId, folderId);
        noteRepository.detachFolder(userId, folderId);
        int deleted = folderRepository.deleteByUserIdAndId(userId, folderId);
        if (deleted == 0) {
            throw new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "文件夹不存在");
        }
    }

    /** 去除首尾空格并校验长度；空名称返回 400。 */
    private String normalizeName(String raw) {
        String name = raw == null ? "" : raw.trim();
        if (name.isEmpty() || name.length() > 64) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "BAD_REQUEST", "文件夹名称须为 1-64 个字符");
        }
        return name;
    }

    /** 按用户与 ID 查找文件夹，不存在返回 404。 */
    private FolderEntity requireFolder(long userId, Long folderId) {
        if (folderId == null) {
            throw new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "文件夹不存在");
        }
        return folderRepository.findByUserIdAndId(userId, folderId)
            .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "文件夹不存在"));
    }
}
