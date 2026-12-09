package zsj.bilibilcomment.pojo.vo;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import lombok.Data;
import zsj.bilibilivideo.pojo.vo.UserBriefVO;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * 一级评论。
 */
@Data
public class CommentVO {

    /**
     * 评论 ID，雪花 ID 超出 JS 安全整数范围，序列化为字符串
     */
    @JsonSerialize(using = ToStringSerializer.class)
    private Long id;

    /**
     * 评论内容
     */
    private String content;

    /**
     * 发表时间
     */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createTime;

    /**
     * 评论点赞数，当前恒为 0
     */
    private Integer likeCount;

    /**
     * 该一级评论的回复总数，不受 replyLimit 影响
     */
    private Integer replyCount;

    /**
     * 评论者信息，用户被删时为 null
     */
    private UserBriefVO author;

    /**
     * 内联回复列表，最多 replyLimit 条，按 createTime asc 排序
     */
    private List<CommentReplyVO> replies = new ArrayList<>();
}
