package zsj.bilibilcomment.controller;

import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import zsj.bilibilicommon.result.PageVO;
import zsj.bilibilicommon.result.Result;
import zsj.bilibilcomment.pojo.dto.CommentCreateDTO;
import zsj.bilibilcomment.pojo.dto.CommentQueryDTO;
import zsj.bilibilcomment.pojo.vo.CommentCreateVO;
import zsj.bilibilcomment.pojo.vo.CommentVO;
import zsj.bilibilcomment.service.CommentService;

/**
 * 评论相关接口：列表、发表、删除。
 */
@RestController
public class CommentController {

    private final CommentService commentService;

    public CommentController(CommentService commentService) {
        this.commentService = commentService;
    }

    /**
     * 评论列表（分页，一级评论内联前几条回复）
     *
     * @param id    视频 ID
     * @param query 分页与排序参数
     * @return 分页结果
     */
    @GetMapping("/videos/{id}/comments")
    public Result<PageVO<CommentVO>> list(@PathVariable("id") Long id,
                                          @Valid CommentQueryDTO query) {
        return commentService.list(id, query);
    }

    /**
     * 发表评论或回复
     *
     * @param id  视频 ID
     * @param dto 评论内容
     * @return 新评论 ID 与视频最新评论数
     */
    @PostMapping("/videos/{id}/comments")
    public Result<CommentCreateVO> create(@PathVariable("id") Long id,
                                          @Valid @RequestBody CommentCreateDTO dto) {
        return commentService.create(id, dto);
    }

    /**
     * 删除自己的评论
     *
     * @param id        视频 ID
     * @param commentId 评论 ID
     * @return 无数据
     */
    @DeleteMapping("/videos/{id}/comments/{commentId}")
    public Result<Void> delete(@PathVariable("id") Long id,
                               @PathVariable("commentId") Long commentId) {
        return commentService.delete(id, commentId);
    }
}
