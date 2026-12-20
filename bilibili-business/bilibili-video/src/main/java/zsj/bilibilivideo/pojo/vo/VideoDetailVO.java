package zsj.bilibilivideo.pojo.vo;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import lombok.Data;
import zsj.bilibiliuser.pojo.vo.UserVO;

import java.time.LocalDateTime;

/**
 * 视频详情。
 */
@Data
public class VideoDetailVO {

    /**
     * 视频 ID，雪花 ID 超出 JS 安全整数范围，序列化为字符串
     */
    @JsonSerialize(using = ToStringSerializer.class)
    private Long id;

    private String title;

    private String coverUrl;

    /**
     * OSS 视频 URL，给 video 标签播放
     */
    private String videoUrl;

    private String description;

    private Integer duration;

    private Integer categoryId;

    /**
     * 分区名
     */
    private String categoryName;

    /**
     * 播放量（本次已 +1）
     */
    private Integer playCount;

    private Integer danmakuCount;

    private Integer commentCount;

    private Integer likeCount;

    private Integer coinCount;

    private Integer favoriteCount;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createTime;

    /**
     * 作者完整公开资料
     */
    private UserVO author;
}
