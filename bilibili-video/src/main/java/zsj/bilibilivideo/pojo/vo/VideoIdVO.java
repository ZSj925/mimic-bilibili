package zsj.bilibilivideo.pojo.vo;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import lombok.Data;

/**
 * 投稿结果。
 */
@Data
public class VideoIdVO {

    /**
     * 新视频 ID，雪花算法生成，序列化成字符串避免前端精度丢失
     */
    @JsonSerialize(using = ToStringSerializer.class)
    private Long id;
}
