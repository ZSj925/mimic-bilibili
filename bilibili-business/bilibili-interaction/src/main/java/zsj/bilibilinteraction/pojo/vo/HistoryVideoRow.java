package zsj.bilibilinteraction.pojo.vo;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 观看历史列表的联表查询行对象。
 *
 * <p>承载 {@code watch_history} 与 {@code video} 联表分页的结果，
 * 由 Service 补齐作者信息后转换为 {@link HistoryVideoVO}，不直接返回给前端。</p>
 */
@Data
public class HistoryVideoRow {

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

    /**
     * 观看进度（秒）
     */
    private Integer progressSeconds;

    /**
     * 最近观看时间
     */
    private LocalDateTime lastWatchTime;
}
