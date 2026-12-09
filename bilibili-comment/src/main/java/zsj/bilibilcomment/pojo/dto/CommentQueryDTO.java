package zsj.bilibilcomment.pojo.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import lombok.Data;

/**
 * 评论列表的查询参数。
 */
@Data
public class CommentQueryDTO {

    /**
     * 页码
     */
    @Min(value = 1, message = "page 必须大于等于 1")
    private long page = 1;

    /**
     * 每页一级评论数
     */
    @Min(value = 1, message = "size 最小为 1")
    @Max(value = 50, message = "size 最大为 50")
    private long size = 10;

    /**
     * 排序：new 最新 / hot 最热
     */
    @Pattern(regexp = "new|hot", message = "sort 只支持 new 或 hot")
    private String sort = "new";

    /**
     * 每条一级评论内联返回的回复数
     */
    @Min(value = 0, message = "replyLimit 最小为 0")
    @Max(value = 10, message = "replyLimit 最大为 10")
    private int replyLimit = 3;
}
