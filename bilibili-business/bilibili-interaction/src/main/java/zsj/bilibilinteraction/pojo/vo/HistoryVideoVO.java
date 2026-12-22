package zsj.bilibilinteraction.pojo.vo;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;
import zsj.bilibilivideo.pojo.vo.VideoCardVO;

import java.time.LocalDateTime;

/**
 * 观看历史列表项：视频卡片字段 + 观看进度与最近观看时间。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
public class HistoryVideoVO extends VideoCardVO {

    /**
     * 观看进度（秒）
     */
    private Integer progressSeconds;

    /**
     * 最近观看时间
     */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime lastWatchTime;
}
