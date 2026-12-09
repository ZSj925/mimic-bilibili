package zsj.bilibilcomment.pojo.vo;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import lombok.Data;
import zsj.bilibilivideo.pojo.vo.UserBriefVO;

import java.time.LocalDateTime;

/**
 * 评论回复。
 */
@Data
public class CommentReplyVO {

    /**
     * 回复 ID，雪花 ID 超出 JS 安全整数范围，序列化为字符串
     */
    @JsonSerialize(using = ToStringSerializer.class)
    private Long id;

    /**
     * 回复内容
     */
    private String content;

    /**
     * 回复时间
     */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createTime;

    /**
     * 回复者信息，用户被删时为 null
     */
    private UserBriefVO author;

    /**
     * 被回复者信息，可能为 null
     */
    private UserBriefVO replyToUser;
}
