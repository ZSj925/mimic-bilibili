package zsj.bilibilinteraction.pojo.vo;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 观看进度上报结果。
 */
@Data
public class HistoryProgressVO {

    /**
     * 视频 ID，雪花 ID 序列化为字符串
     */
    @JsonSerialize(using = ToStringSerializer.class)
    private Long videoId;

    /**
     * 截断到视频时长后的观看进度（秒）
     */
    private Integer progressSeconds;

    /**
     * 本次上报对应的最近观看时间
     */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime lastWatchTime;
}
