package zsj.bilibilinteraction.pojo.vo;

import lombok.Data;

/**
 * 收藏结果。
 */
@Data
public class FavoriteVO {

    /**
     * 当前用户是否已收藏
     */
    private Boolean favorited;

    /**
     * 视频最新收藏总数
     */
    private Integer favoriteCount;
}
