package zsj.bilibilinteraction.pojo.vo;

import lombok.Data;

/**
 * 点赞结果。
 */
@Data
public class LikeVO {

    /**
     * 当前用户是否已点赞
     */
    private Boolean liked;

    /**
     * 视频最新点赞总数
     */
    private Integer likeCount;
}
