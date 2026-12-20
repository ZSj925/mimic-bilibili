package zsj.bilibilivideo.pojo.vo;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import lombok.Data;

import java.time.LocalDateTime;

@Data
public class VideoCardVO {

    /**
     * 视频 ID，雪花 ID 超出 JS 安全整数范围，序列化为字符串
     */
    @JsonSerialize(using = ToStringSerializer.class)
    private Long id;

    private String title;

    private String coverUrl;

    private int duration;

    private int playCount;

    private int danmakuCount;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createTime;

    private UserBriefVO author;
}
