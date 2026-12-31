package com.zlay.sw.notes.controller;

import com.zlay.sw.notes.dto.FolderRequest;
import com.zlay.sw.notes.dto.FolderResponse;
import com.zlay.sw.notes.security.CurrentUser;
import com.zlay.sw.notes.service.FolderService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** 文件夹接口，对应规格书 6.2 的 /api/folders。 */
@RestController
@RequestMapping("/api/folders")
public class FolderController {

    private final FolderService folderService;

    /**
     * 构造控制器。
     *
     * @param folderService 文件夹服务
     */
    public FolderController(FolderService folderService) {
        this.folderService = folderService;
    }

    /** 列出当前用户的文件夹及笔记数。 */
    @GetMapping
    public List<FolderResponse> list() {
        return folderService.list(CurrentUser.id());
    }

    /** 新建文件夹；同名返回 409。 */
    @PostMapping
    public FolderResponse create(@Valid @RequestBody FolderRequest request) {
        return folderService.create(CurrentUser.id(), request);
    }

    /** 重命名文件夹；同名返回 409。 */
    @PutMapping("/{id}")
    public FolderResponse rename(@PathVariable Long id, @Valid @RequestBody FolderRequest request) {
        return folderService.rename(CurrentUser.id(), id, request);
    }

    /** 删除文件夹，其中笔记移入未分类。 */
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id) {
        folderService.delete(CurrentUser.id(), id);
    }
}
