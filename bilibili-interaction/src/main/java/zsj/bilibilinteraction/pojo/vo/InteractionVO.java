package zsj.bilibilinteraction.pojo.vo;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import lombok.Data;

/**
 * 当前用户对某个视频的互动状态。
 */
@Data
public class InteractionVO {

    /**
     * 视频 ID，雪花 ID 超出 JS 安全整数范围，序列化为字符串
     */
    @JsonSerialize(using = ToStringSerializer.class)
    private Long videoId;

    /**
     * 当前用户是否已点赞
     */
    private Boolean liked;

    /**
     * 当前用户是否已投币
     */
    private Boolean coined;

    /**
     * 当前用户是否已收藏
     */
    private Boolean favorited;

    /**
     * 当前用户对该视频累计投币数，0-2
     */
    private Integer myCoinCount;

    /**
     * 视频点赞总数
     */
    private Integer likeCount;

    /**
     * 视频投币总数
     */
    private Integer coinCount;

    /**
     * 视频收藏总数
     */
    private Integer favoriteCount;
}
