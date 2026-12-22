package zsj.bilibilinteraction.pojo.vo;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 收藏列表的联表查询行对象。
 *
 * <p>承载 {@code video_favorite} 与 {@code video} 联表分页的结果，
 * 由 Service 补齐作者信息后转换为视频卡片，不直接返回给前端。</p>
 */
@Data
public class FavoriteVideoRow {

    /**
     * 视频 ID
     */
    private Long videoId;

    /**
     * 作者 ID
     */
    private Long authorId;

    private String title;

    private String coverUrl;

    private Integer duration;

    private Integer playCount;

    private Integer danmakuCount;

    /**
     * 视频投稿时间
     */
    private LocalDateTime createTime;
}
