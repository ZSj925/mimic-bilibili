package zsj.bilibilcomment.pojo.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 发表评论接收的参数。
 *
 * <p>userId 从 token 取，不接受前端传；status 由后端置为 1。</p>
 */
@Data
public class CommentCreateDTO {

    /**
     * 评论内容
     */
    @NotBlank(message = "评论内容不能为空")
    @Size(max = 500, message = "评论内容最长 500 字")
    private String content;

    /**
     * 父评论 ID，不传或传 0 表示一级评论
     */
    private Long parentId;

    /**
     * 被回复用户 ID，仅 parentId 有值时生效
     */
    private Long replyToUserId;
}
