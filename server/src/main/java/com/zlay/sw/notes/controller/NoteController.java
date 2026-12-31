package com.zlay.sw.notes.controller;

import com.zlay.sw.notes.dto.FavoriteRequest;
import com.zlay.sw.notes.dto.NoteCreateRequest;
import com.zlay.sw.notes.dto.NoteDetailResponse;
import com.zlay.sw.notes.dto.NoteListItemResponse;
import com.zlay.sw.notes.dto.NoteSaveRequest;
import com.zlay.sw.notes.dto.PagedResponse;
import com.zlay.sw.notes.dto.PinRequest;
import com.zlay.sw.notes.security.CurrentUser;
import com.zlay.sw.notes.service.NoteService;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** 笔记接口，对应规格书 6.2 的 /api/notes*。 */
@RestController
@RequestMapping("/api/notes")
public class NoteController {

    private final NoteService noteService;

    /**
     * 构造控制器。
     *
     * @param noteService 笔记服务
     */
    public NoteController(NoteService noteService) {
        this.noteService = noteService;
    }

    /** 按分类与关键词分页查询笔记。 */
    @GetMapping
    public PagedResponse<NoteListItemResponse> list(
        @RequestParam(defaultValue = "all") String scope,
        @RequestParam(required = false) Long folderId,
        @RequestParam(required = false) String q,
        @RequestParam(defaultValue = "1") int page,
        @RequestParam(defaultValue = "50") int size
    ) {
        return noteService.list(CurrentUser.id(), scope, folderId, q, page, size);
    }

    /** 新建笔记；空内容返回 400。 */
    @PostMapping
    public NoteDetailResponse create(@RequestBody NoteCreateRequest request) {
        return noteService.create(CurrentUser.id(), request);
    }

    /** 获取笔记详情（含 version）。 */
    @GetMapping("/{id}")
    public NoteDetailResponse get(@PathVariable UUID id) {
        return noteService.get(CurrentUser.id(), id);
    }

    /** 保存正文与所属文件夹；版本冲突返回 409 并带回最新笔记。 */
    @PutMapping("/{id}")
    public NoteDetailResponse save(@PathVariable UUID id, @Valid @RequestBody NoteSaveRequest request) {
        return noteService.save(CurrentUser.id(), id, request);
    }

    /** 切换置顶状态（不改修改时间与版本号）。 */
    @PatchMapping("/{id}/pin")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void pin(@PathVariable UUID id, @Valid @RequestBody PinRequest request) {
        noteService.setPinned(CurrentUser.id(), id, Boolean.TRUE.equals(request.pinned()));
    }

    /** 切换收藏状态（不改修改时间与版本号）。 */
    @PatchMapping("/{id}/favorite")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void favorite(@PathVariable UUID id, @Valid @RequestBody FavoriteRequest request) {
        noteService.setFavorite(CurrentUser.id(), id, Boolean.TRUE.equals(request.favorite()));
    }

    /** 把笔记移入回收站，图片保留。 */
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable UUID id) {
        noteService.softDelete(CurrentUser.id(), id);
    }

    /** 从回收站恢复笔记。 */
    @PostMapping("/{id}/restore")
    public NoteDetailResponse restore(@PathVariable UUID id) {
        return noteService.restore(CurrentUser.id(), id);
    }

    /** 彻底删除回收站内笔记并连带删图。 */
    @DeleteMapping("/{id}/permanent")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void permanentDelete(@PathVariable UUID id) {
        noteService.permanentDelete(CurrentUser.id(), id);
    }

    /** 清空回收站；字面路径优先于 /{id}。 */
    @DeleteMapping("/trash")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void emptyTrash() {
        noteService.emptyTrash(CurrentUser.id());
    }
}
