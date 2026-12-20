package zsj.bilibilcomment.service;

import zsj.bilibilicommon.result.PageVO;
import zsj.bilibilicommon.result.Result;
import zsj.bilibilcomment.pojo.dto.CommentCreateDTO;
import zsj.bilibilcomment.pojo.dto.CommentQueryDTO;
import zsj.bilibilcomment.pojo.vo.CommentCreateVO;
import zsj.bilibilcomment.pojo.vo.CommentVO;

/**
 * 评论服务：列表、发表、删除。
 */
public interface CommentService {

    /**
     * 评论列表（分页，一级评论内联前几条回复）。
     *
     * @param videoId 视频 ID
     * @param query   分页与排序参数
     * @return 分页结果
     */
    Result<PageVO<CommentVO>> list(Long videoId, CommentQueryDTO query);

    /**
     * 发表评论或回复。
     *
     * @param videoId 视频 ID
     * @param dto     评论内容
     * @return 新评论 ID 与视频最新评论数
     */
    Result<CommentCreateVO> create(Long videoId, CommentCreateDTO dto);

    /**
     * 删除自己的评论（逻辑删除）。
     *
     * @param videoId   视频 ID
     * @param commentId 评论 ID
     * @return 无数据
     */
    Result<Void> delete(Long videoId, Long commentId);
}
