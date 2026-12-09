package zsj.bilibilcomment.pojo.vo;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import lombok.Data;

/**
 * 发表评论结果。
 */
@Data
public class CommentCreateVO {

    /**
     * 新评论 / 回复 ID，雪花 ID 序列化为字符串
     */
    @JsonSerialize(using = ToStringSerializer.class)
    private Long id;

    /**
     * 视频最新评论总数（发表成功后已 +1）
     */
    private Integer commentCount;
}
