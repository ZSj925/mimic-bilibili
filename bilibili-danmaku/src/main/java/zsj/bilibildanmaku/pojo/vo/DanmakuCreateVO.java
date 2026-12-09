package zsj.bilibildanmaku.pojo.vo;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import lombok.Data;

/**
 * 发送弹幕结果。
 */
@Data
public class DanmakuCreateVO {

    /**
     * 新弹幕 ID，雪花 ID 序列化为字符串
     */
    @JsonSerialize(using = ToStringSerializer.class)
    private Long id;

    /**
     * 视频最新弹幕总数（发送成功后已 +1）
     */
    private Integer danmakuCount;
}
